package me.thirannikesh.classlink.service.impl.classes;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.classes.ClassRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.ClassResponse;
import me.thirannikesh.classlink.dto.response.classes.SlotResponse;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.classes.TimetableSlotRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.classes.ClassService;
import me.thirannikesh.classlink.service.classes.EnrolmentService;
import me.thirannikesh.classlink.service.classes.TimetableService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class ClassServiceImpl implements ClassService {

	private final TuitionClassRepository classes;
	private final TimetableSlotRepository slots;
	private final EnrolmentRepository enrolments;
	private final UserAccountRepository users;
	private final InstituteRepository institutes;
	private final TimetableService timetable;
	private final EnrolmentService enrolmentService;
	private final AuditService audit;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<ClassResponse> search(ClassStatus status, Integer grade, String search, Pageable pageable) {
		String text = search == null || search.isBlank() ? null : search.trim();
		Page<TuitionClass> page = classes.search(status, grade, text, pageable);
		Map<Long, ClassResponse> responses = toResponses(page.getContent()).stream()
				.collect(Collectors.toMap(ClassResponse::id, response -> response));
		return PageResponse.of(page, found -> responses.get(found.getId()));
	}

	@Override
	@Transactional(readOnly = true)
	public ClassResponse get(long id) {
		return toResponse(find(id));
	}

	@Override
	@Transactional
	public ClassResponse create(ClassRequest request) {
		TuitionClass tuitionClass = new TuitionClass();
		tuitionClass.setTeacher(findTeacher(request.teacherId()));
		tuitionClass.setStartDate(request.startDate());
		copy(request, tuitionClass);
		return toResponse(classes.saveAndFlush(tuitionClass));
	}

	@Override
	@Transactional
	public ClassResponse update(long id, ClassRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		TuitionClass tuitionClass = find(id);
		if (!Objects.equals(tuitionClass.getVersion(), request.version())) {
			throw new ConflictException("RECORD_CHANGED", "Someone else changed this record. Reload it and try again");
		}
		if (!tuitionClass.getStartDate().equals(request.startDate())) {
			if (slots.existsByTuitionClass(tuitionClass) || enrolments.existsByTuitionClass(tuitionClass)) {
				throw new ConflictException("START_DATE_FIXED",
						"The start date cannot change after times or students are added");
			}
			tuitionClass.setStartDate(request.startDate());
		}
		if (tuitionClass.getTeacher().getId() != request.teacherId().longValue()) {
			UserAccount teacher = findTeacher(request.teacherId());
			timetable.requireFree(teacher, tuitionClass);
			tuitionClass.setTeacher(teacher);
		}
		boolean closing = tuitionClass.getStatus() == ClassStatus.ACTIVE && request.status() == ClassStatus.INACTIVE;
		if (!closing && request.capacity() < enrolled(tuitionClass)) {
			throw new ConflictException("CAPACITY_TOO_LOW", "More students than this are already enrolled");
		}
		if (tuitionClass.getMonthlyFee().compareTo(request.monthlyFee()) != 0) {
			audit.record(AuditAction.CLASS_FEE_CHANGED, "class", id,
					Map.of("class", tuitionClass.getName(), "monthlyFee", tuitionClass.getMonthlyFee()),
					Map.of("class", request.name().trim(), "monthlyFee", request.monthlyFee()), null);
		}
		copy(request, tuitionClass);
		if (request.status() != null) {
			tuitionClass.setStatus(request.status());
		}
		if (closing) {
			timetable.endAll(tuitionClass);
			enrolmentService.endAll(tuitionClass);
		}
		return toResponse(classes.saveAndFlush(tuitionClass));
	}

	private static void copy(ClassRequest request, TuitionClass tuitionClass) {
		tuitionClass.setName(request.name().trim());
		tuitionClass.setSubject(request.subject().trim());
		tuitionClass.setGrade(request.grade());
		tuitionClass.setMedium(request.medium());
		tuitionClass.setMonthlyFee(request.monthlyFee());
		tuitionClass.setCapacity(request.capacity());
	}

	private TuitionClass find(long id) {
		return classes.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	private UserAccount findTeacher(long id) {
		return users.findById(id)
				.filter(user -> user.getRole() == Role.TEACHER && user.getStatus() == AccountStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("TEACHER_NOT_FOUND", "The teacher was not found"));
	}

	private long enrolled(TuitionClass tuitionClass) {
		return enrolments.countSeats(List.of(tuitionClass.getId()), LocalDates.today(clock)).stream()
				.mapToLong(EnrolmentRepository.SeatCount::getSeats).sum();
	}

	private ClassResponse toResponse(TuitionClass tuitionClass) {
		return toResponses(List.of(tuitionClass)).get(0);
	}

	/** Reads the times and seats of all classes at once, to avoid a query for each one. */
	private List<ClassResponse> toResponses(List<TuitionClass> found) {
		if (found.isEmpty()) {
			return List.of();
		}
		LocalDate today = LocalDates.today(clock);
		List<Long> ids = found.stream().map(TuitionClass::getId).toList();
		Map<Long, List<SlotResponse>> times = slots.findCurrent(ids, today).stream()
				.collect(Collectors.groupingBy(slot -> slot.getTuitionClass().getId(),
						Collectors.mapping(ClassServiceImpl::toResponse, Collectors.toList())));
		Map<Long, Long> seats = enrolments.countSeats(ids, today).stream().collect(
				Collectors.toMap(EnrolmentRepository.SeatCount::getClassId, EnrolmentRepository.SeatCount::getSeats));
		return found.stream()
				.map(item -> new ClassResponse(item.getId(), item.getVersion(), item.getName(), item.getSubject(),
						item.getGrade(), item.getMedium(), item.getTeacher().getId(), item.getTeacher().getFullName(),
						item.getMonthlyFee(), item.getCapacity(), seats.getOrDefault(item.getId(), 0L),
						item.getStartDate(), item.getStatus(), times.getOrDefault(item.getId(), List.of())))
				.toList();
	}

	private static SlotResponse toResponse(TimetableSlot slot) {
		return new SlotResponse(slot.getId(), slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime(),
				slot.getHall().getId(), slot.getHall().getName(), slot.getHall().getCapacity(), slot.getValidFrom(),
				slot.getValidTo());
	}
}
