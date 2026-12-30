package me.thirannikesh.classlink.service.impl.student;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.dto.request.student.CardRequest;
import me.thirannikesh.classlink.dto.request.student.StudentParentRequest;
import me.thirannikesh.classlink.dto.request.student.StudentRequest;
import me.thirannikesh.classlink.dto.request.student.StudentUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.student.ParentResponse;
import me.thirannikesh.classlink.dto.response.student.StudentClassResponse;
import me.thirannikesh.classlink.dto.response.student.StudentParentResponse;
import me.thirannikesh.classlink.dto.response.student.StudentResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.entity.student.StudentStatus;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.student.ParentRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.service.classes.EnrolmentService;
import me.thirannikesh.classlink.service.student.StudentLoginService;
import me.thirannikesh.classlink.service.student.StudentService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class StudentServiceImpl implements StudentService {

	private static final int ADULT_AGE = 18;

	private final StudentRepository students;
	private final ParentRepository parents;
	private final InstituteRepository institutes;
	private final StudentLoginService logins;
	private final EnrolmentService enrolments;
	private final StudentCards cards;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<StudentResponse> search(StudentStatus status, Integer grade, Long classId, String search,
			Pageable pageable) {
		String text = blankToNull(search);
		Page<Student> page = students.search(status, grade, classId, LocalDates.today(clock), text, mobilePart(text),
				pageable);
		List<Long> ids = page.stream().map(Student::getId).toList();
		Map<Long, List<StudentClassResponse>> classes = enrolments.findByStudents(ids);
		Map<Long, String> numbers = cards.findNumbers(ids);
		return PageResponse.of(page,
				student -> toResponse(student, classes.getOrDefault(student.getId(), List.of()),
						numbers.get(student.getId())));
	}

	@Override
	@Transactional(readOnly = true)
	public StudentResponse get(long id) {
		return toResponse(find(id));
	}

	@Override
	@Transactional
	public StudentResponse create(StudentRequest request) {
		waitForOtherChanges();
		requireParent(request.dateOfBirth(), request.parents());
		String fullName = request.fullName().trim();
		if (!request.allowDuplicate()
				&& students.existsByFullNameAndDateOfBirth(fullName, request.dateOfBirth())) {
			throw new ConflictException("POSSIBLE_DUPLICATE",
					"A student with this name and date of birth is already registered");
		}
		Student student = new Student();
		student.setFullName(fullName);
		student.setDateOfBirth(request.dateOfBirth());
		student.setGender(request.gender());
		student.setSchool(request.school().trim());
		student.setGrade(request.grade());
		student.setAddress(request.address().trim());
		student.setMobile(optionalMobile(request.mobile()));
		Map<Parent, Language> linked = linkParents(student, request.parents());
		student.setConsentBy(student.getParents().stream().filter(StudentParent::isPrimary)
				.map(link -> link.getParent().getFullName()).findFirst().orElse(fullName));
		student.setConsentAt(clock.instant());
		student.setStudentNo(nextStudentNo());
		logins.saveStudentLogin(student, request.language());
		students.saveAndFlush(student);
		linked.forEach(logins::saveParentLogin);
		if (request.cardNumber() != null) {
			cards.give(student, request.cardNumber());
		}
		if (request.classIds() != null) {
			enrolments.enrolNew(student, request.classIds(), Boolean.TRUE.equals(request.allowOverlap()));
		}
		return toResponse(student);
	}

	@Override
	@Transactional
	public StudentResponse update(long id, StudentUpdateRequest request) {
		waitForOtherChanges();
		Student student = find(id);
		if (student.getVersion() != request.version()) {
			throw new ConflictException("RECORD_CHANGED",
					"Someone else changed this record. Reload it and try again");
		}
		requireParent(request.dateOfBirth(), request.parents());
		// The version covers the whole form, so it must rise even when only a parent changed.
		student.setUpdatedAt(clock.instant());
		student.setFullName(request.fullName().trim());
		student.setDateOfBirth(request.dateOfBirth());
		student.setGender(request.gender());
		student.setSchool(request.school().trim());
		student.setGrade(request.grade());
		student.setAddress(request.address().trim());
		student.setMobile(optionalMobile(request.mobile()));
		boolean leaving = student.getStatus() == StudentStatus.ACTIVE && request.status() == StudentStatus.INACTIVE;
		student.setStatus(request.status());
		List<Parent> before = student.getParents().stream().map(StudentParent::getParent).toList();
		Map<Parent, Language> affected = linkParents(student, request.parents());
		// A parent who is no longer linked may have no children left here.
		before.forEach(parent -> affected.putIfAbsent(parent, null));
		logins.saveStudentLogin(student, null);
		students.saveAndFlush(student);
		affected.forEach(logins::saveParentLogin);
		if (leaving) {
			enrolments.endAll(student);
		}
		return toResponse(student);
	}

	@Override
	@Transactional
	public StudentResponse giveCard(long id, CardRequest request) {
		waitForOtherChanges();
		Student student = find(id);
		cards.give(student, request.number());
		return toResponse(student);
	}

	@Override
	@Transactional
	public StudentResponse removeCard(long id) {
		waitForOtherChanges();
		Student student = find(id);
		cards.remove(student);
		return toResponse(student);
	}

	@Override
	@Transactional(readOnly = true)
	public ParentResponse findParent(String mobile) {
		return parents.findByMobile(PhoneNumbers.mobile(mobile))
				.map(parent -> new ParentResponse(parent.getId(), parent.getFullName(), parent.getMobile()))
				.orElseThrow(() -> new ResourceNotFoundException("PARENT_NOT_FOUND", "The parent was not found"));
	}

	/** A parent's login depends on all their children, and seats in a class are limited. */
	private void waitForOtherChanges() {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
	}

	private Student find(long id) {
		return students.findById(id).orElseThrow(
				() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
	}

	private String nextStudentNo() {
		long instituteId = TenantContext.require();
		Institute institute = institutes.findById(instituteId).orElseThrow();
		institutes.takeNextStudentNo(instituteId);
		return "%s-%05d".formatted(institute.getCode().toUpperCase(Locale.ROOT),
				institutes.lastStudentNo(instituteId));
	}

	private void requireParent(LocalDate dateOfBirth, List<StudentParentRequest> requested) {
		boolean adult = !dateOfBirth.plusYears(ADULT_AGE).isAfter(LocalDates.today(clock));
		if (requested.isEmpty()) {
			if (!adult) {
				throw new BusinessRuleException("PARENT_REQUIRED", "A student under 18 needs a parent or guardian");
			}
			return;
		}
		if (requested.stream().filter(StudentParentRequest::primary).count() != 1) {
			throw new BusinessRuleException("ONE_PRIMARY_PARENT", "Choose one primary parent");
		}
	}

	/** Gives the linked parents, with the language chosen for each new login. */
	private Map<Parent, Language> linkParents(Student student, List<StudentParentRequest> requested) {
		Map<Parent, Language> kept = new LinkedHashMap<>();
		for (StudentParentRequest item : requested) {
			StudentParent link = item.id() == null ? newLink(student, item) : existingLink(student, item);
			if (kept.containsKey(link.getParent())) {
				throw new BusinessRuleException("DUPLICATE_PARENT", "The same parent was entered twice");
			}
			kept.put(link.getParent(), item.language());
			link.setRelationship(item.relationship());
			link.setPrimary(item.primary());
		}
		student.getParents().removeIf(link -> !kept.containsKey(link.getParent()));
		return kept;
	}

	private StudentParent existingLink(Student student, StudentParentRequest item) {
		StudentParent link = student.getParents().stream()
				.filter(found -> found.getParent().getId().equals(item.id())).findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("PARENT_NOT_FOUND", "The parent was not found"));
		Parent parent = link.getParent();
		String mobile = PhoneNumbers.mobile(item.mobile());
		if (!parent.getMobile().equals(mobile) && !parent.getFullName().equalsIgnoreCase(item.fullName().trim())) {
			// A new name and number mean a different person, who must not get the old one's login or messages.
			return newLink(student, item);
		}
		if (!parent.getMobile().equals(mobile) && parents.findByMobile(mobile).isPresent()) {
			throw parentExists();
		}
		parent.setFullName(item.fullName().trim());
		parent.setMobile(mobile);
		return link;
	}

	private StudentParent newLink(Student student, StudentParentRequest item) {
		String mobile = PhoneNumbers.mobile(item.mobile());
		String fullName = item.fullName().trim();
		Parent parent = parents.findByMobile(mobile).orElseGet(() -> {
			Parent created = new Parent();
			created.setFullName(fullName);
			created.setMobile(mobile);
			return parents.save(created);
		});
		if (!parent.getFullName().equalsIgnoreCase(fullName)) {
			// The number belongs to someone else, so linking them silently could reveal this child to them.
			throw parentExists();
		}
		return student.getParents().stream().filter(link -> link.getParent() == parent).findFirst()
				.orElseGet(() -> {
					StudentParent link = new StudentParent(student, parent);
					student.getParents().add(link);
					return link;
				});
	}

	private static ConflictException parentExists() {
		return new ConflictException("PARENT_EXISTS", "Another parent already uses this mobile number");
	}

	private static String optionalMobile(String input) {
		String text = blankToNull(input);
		return text == null ? null : PhoneNumbers.mobile(text);
	}

	private static String blankToNull(String input) {
		return input == null || input.isBlank() ? null : input.trim();
	}

	/** Turns 077 123 or +94 77 123 into 77123, or null when the text is not part of a phone number. */
	private static String mobilePart(String text) {
		if (text == null || !text.matches("\\+?[\\d\\s()-]+")) {
			return null;
		}
		String digits = text.replaceAll("\\D", "").replaceFirst("^(0|94)", "");
		return digits.length() < 3 ? null : digits;
	}

	private StudentResponse toResponse(Student student) {
		return toResponse(student,
				enrolments.findByStudents(List.of(student.getId())).getOrDefault(student.getId(), List.of()),
				cards.findNumbers(List.of(student.getId())).get(student.getId()));
	}

	private static StudentResponse toResponse(Student student, List<StudentClassResponse> classes, String cardNumber) {
		List<StudentParentResponse> links = student.getParents().stream()
				.map(link -> new StudentParentResponse(link.getParent().getId(), link.getParent().getFullName(),
						link.getParent().getMobile(), link.getRelationship(), link.isPrimary(),
						hasPassword(link.getParent().getUser())))
				.toList();
		return new StudentResponse(student.getId(), student.getVersion(), student.getStudentNo(),
				student.getFullName(), student.getDateOfBirth(), student.getGender(), student.getSchool(),
				student.getGrade(), student.getAddress(), student.getMobile(), student.getStatus(),
				hasPassword(student.getUser()), cardNumber, links, classes);
	}

	private static boolean hasPassword(UserAccount user) {
		return user != null && user.getPasswordHash() != null;
	}
}
