package me.thirannikesh.classlink.service.impl.student;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.dto.request.student.StudentParentRequest;
import me.thirannikesh.classlink.dto.request.student.StudentRequest;
import me.thirannikesh.classlink.dto.request.student.StudentUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.student.ParentResponse;
import me.thirannikesh.classlink.dto.response.student.StudentParentResponse;
import me.thirannikesh.classlink.dto.response.student.StudentResponse;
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
import me.thirannikesh.classlink.service.student.StudentService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class StudentServiceImpl implements StudentService {

	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");
	private static final int ADULT_AGE = 18;

	private final StudentRepository students;
	private final ParentRepository parents;
	private final InstituteRepository institutes;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<StudentResponse> search(StudentStatus status, Integer grade, String search,
			Pageable pageable) {
		String text = blankToNull(search);
		return PageResponse.of(students.search(status, grade, text, mobilePart(text), pageable),
				StudentServiceImpl::toResponse);
	}

	@Override
	@Transactional(readOnly = true)
	public StudentResponse get(long id) {
		return toResponse(find(id));
	}

	@Override
	@Transactional
	public StudentResponse create(StudentRequest request) {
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
		linkParents(student, request.parents());
		student.setConsentBy(student.getParents().stream().filter(StudentParent::isPrimary)
				.map(link -> link.getParent().getFullName()).findFirst().orElse(fullName));
		student.setConsentAt(clock.instant());
		student.setStudentNo(nextStudentNo());
		return toResponse(students.saveAndFlush(student));
	}

	@Override
	@Transactional
	public StudentResponse update(long id, StudentUpdateRequest request) {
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
		student.setStatus(request.status());
		linkParents(student, request.parents());
		return toResponse(students.saveAndFlush(student));
	}

	@Override
	@Transactional(readOnly = true)
	public ParentResponse findParent(String mobile) {
		return parents.findByMobile(PhoneNumbers.mobile(mobile))
				.map(parent -> new ParentResponse(parent.getId(), parent.getFullName(), parent.getMobile()))
				.orElseThrow(() -> new ResourceNotFoundException("PARENT_NOT_FOUND", "The parent was not found"));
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
		boolean adult = !dateOfBirth.plusYears(ADULT_AGE).isAfter(LocalDate.now(clock.withZone(ZONE)));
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

	private void linkParents(Student student, List<StudentParentRequest> requested) {
		Set<Parent> kept = new HashSet<>();
		for (StudentParentRequest item : requested) {
			StudentParent link = item.id() == null ? newLink(student, item) : existingLink(student, item);
			if (!kept.add(link.getParent())) {
				throw new BusinessRuleException("DUPLICATE_PARENT", "The same parent was entered twice");
			}
			link.setRelationship(item.relationship());
			link.setPrimary(item.primary());
		}
		student.getParents().removeIf(link -> !kept.contains(link.getParent()));
	}

	private StudentParent existingLink(Student student, StudentParentRequest item) {
		StudentParent link = student.getParents().stream()
				.filter(found -> found.getParent().getId().equals(item.id())).findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("PARENT_NOT_FOUND", "The parent was not found"));
		Parent parent = link.getParent();
		String mobile = PhoneNumbers.mobile(item.mobile());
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

	private static StudentResponse toResponse(Student student) {
		List<StudentParentResponse> links = student.getParents().stream()
				.map(link -> new StudentParentResponse(link.getParent().getId(), link.getParent().getFullName(),
						link.getParent().getMobile(), link.getRelationship(), link.isPrimary()))
				.toList();
		return new StudentResponse(student.getId(), student.getVersion(), student.getStudentNo(),
				student.getFullName(), student.getDateOfBirth(), student.getGender(), student.getSchool(),
				student.getGrade(), student.getAddress(), student.getMobile(), student.getStatus(), links);
	}
}
