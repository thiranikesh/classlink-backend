package me.thirannikesh.classlink.service.impl.classes;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.classes.EnrolmentRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.EnrolmentResponse;
import me.thirannikesh.classlink.dto.response.classes.SlotResponse;
import me.thirannikesh.classlink.dto.response.student.StudentClassResponse;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.Enrolment;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentStatus;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.classes.TimetableSlotRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.classes.EnrolmentService;
import me.thirannikesh.classlink.service.fee.FeeChargingService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Every change locks the institute first, so two people cannot take the last seat at the same moment. */
@Service
@RequiredArgsConstructor
public class EnrolmentServiceImpl implements EnrolmentService {

	private final EnrolmentRepository enrolments;
	private final TuitionClassRepository classes;
	private final TimetableSlotRepository slots;
	private final StudentRepository students;
	private final InstituteRepository institutes;
	private final FeeChargingService charging;
	private final AuditService audit;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<EnrolmentResponse> findByClass(long classId, boolean ended, Pageable pageable) {
		findClass(classId);
		return PageResponse.of(enrolments.findByClass(classId, ended, LocalDates.today(clock), pageable),
				EnrolmentServiceImpl::toResponse);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, List<StudentClassResponse>> findByStudents(Collection<Long> studentIds) {
		LocalDate today = LocalDates.today(clock);
		List<Enrolment> open = studentIds.isEmpty() ? List.of() : enrolments.findOpen(studentIds, today);
		if (open.isEmpty()) {
			return Map.of();
		}
		List<Long> classIds = open.stream().map(enrolment -> enrolment.getTuitionClass().getId()).distinct().toList();
		Map<Long, List<SlotResponse>> times = slots.findCurrent(classIds, today).stream()
				.collect(Collectors.groupingBy(slot -> slot.getTuitionClass().getId(),
						Collectors.mapping(SlotResponse::of, Collectors.toList())));
		return open.stream().collect(Collectors.groupingBy(enrolment -> enrolment.getStudent().getId(),
				Collectors.mapping(enrolment -> {
					TuitionClass tuitionClass = enrolment.getTuitionClass();
					return new StudentClassResponse(enrolment.getId(), tuitionClass.getId(), tuitionClass.getName(),
							enrolment.getStartDate(), enrolment.getEndDate(),
							times.getOrDefault(tuitionClass.getId(), List.of()));
				}, Collectors.toList())));
	}

	@Override
	@Transactional
	public EnrolmentResponse enrol(long classId, EnrolmentRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		TuitionClass tuitionClass = findClass(classId);
		Student student = students.findById(request.studentId()).orElseThrow(
				() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
		LocalDate today = LocalDates.today(clock);
		LocalDate start = request.startDate() == null ? today : request.startDate();
		if (start.isBefore(today)) {
			throw dateInPast();
		}
		return toResponse(start(student, tuitionClass, start, Boolean.TRUE.equals(request.allowOverlap())));
	}

	@Override
	@Transactional
	public EnrolmentResponse end(long classId, long enrolmentId, LocalDate endDate) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		Enrolment enrolment = enrolments.findById(enrolmentId)
				.filter(found -> found.getTuitionClass().getId() == classId).orElseThrow(
						() -> new ResourceNotFoundException("ENROLMENT_NOT_FOUND", "The enrolment was not found"));
		if (endDate.isBefore(LocalDates.today(clock)) || endDate.isBefore(enrolment.getStartDate())) {
			throw dateInPast();
		}
		if (enrolment.getEndDate() != null && enrolment.getEndDate().isBefore(endDate)) {
			// The seat may already be promised to someone else from the earlier date.
			throw new ConflictException("ENROLMENT_ENDED", "This enrolment already ends before that date");
		}
		finish(enrolment, endDate);
		return toResponse(enrolment);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void enrolNew(Student student, Collection<Long> classIds, boolean allowOverlap) {
		classIds.stream().distinct()
				.forEach(id -> start(student, findClass(id), LocalDates.today(clock), allowOverlap));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void endAll(Student student) {
		endToday(enrolments.findOpen(student, LocalDates.today(clock)));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void endAll(TuitionClass tuitionClass) {
		endToday(enrolments.findOpen(tuitionClass, LocalDates.today(clock)));
	}

	private void endToday(List<Enrolment> open) {
		LocalDate today = LocalDates.today(clock);
		// One that has not started yet ends on its own first day, so it never counts.
		open.forEach(enrolment -> finish(enrolment,
				enrolment.getStartDate().isAfter(today) ? enrolment.getStartDate() : today));
	}

	private Enrolment start(Student student, TuitionClass tuitionClass, LocalDate requestedStart,
			boolean allowOverlap) {
		if (tuitionClass.getStatus() != ClassStatus.ACTIVE) {
			throw new ConflictException("CLASS_CLOSED", "This class is closed");
		}
		if (student.getStatus() != StudentStatus.ACTIVE) {
			throw new ConflictException("STUDENT_INACTIVE", "This student is not active");
		}
		LocalDate start = requestedStart.isBefore(tuitionClass.getStartDate()) ? tuitionClass.getStartDate()
				: requestedStart;
		Map<String, Object> details = Map.of("className", tuitionClass.getName());
		if (enrolments.isEnrolled(student, tuitionClass, start)) {
			throw new ConflictException("ALREADY_ENROLLED", "The student is already in this class", details);
		}
		if (seatsTaken(tuitionClass, start) >= tuitionClass.getCapacity()) {
			throw new ConflictException("CLASS_FULL", "This class is full", details);
		}
		if (!allowOverlap) {
			slots.findStudentClashes(student, tuitionClass, start, Limit.of(1)).stream().findFirst()
					.ifPresent(clash -> {
						throw new ConflictException("TIMETABLE_OVERLAP",
								"This overlaps another class of the student", SessionClashes.describe(clash));
					});
		}
		Enrolment enrolment = new Enrolment();
		enrolment.setStudent(student);
		enrolment.setTuitionClass(tuitionClass);
		enrolment.setStartDate(start);
		enrolments.saveAndFlush(enrolment);
		charging.chargeJoining(enrolment);
		audit.record(AuditAction.ENROLMENT_STARTED, "enrolment", enrolment.getId(), null,
				Map.of("student", nameOf(student), "class", tuitionClass.getName(), "startDate", start.toString()), null);
		return enrolment;
	}

	private void finish(Enrolment enrolment, LocalDate endDate) {
		LocalDate before = enrolment.getEndDate();
		if (endDate.equals(before)) {
			return;
		}
		enrolment.setEndDate(endDate);
		charging.removeAfterEnd(enrolment);
		audit.record(AuditAction.ENROLMENT_ENDED, "enrolment", enrolment.getId(),
				before == null ? null : endValues(enrolment, before), endValues(enrolment, endDate), null);
	}

	private static Map<String, Object> endValues(Enrolment enrolment, LocalDate endDate) {
		return Map.of("student", nameOf(enrolment.getStudent()), "class", enrolment.getTuitionClass().getName(),
				"endDate", endDate.toString());
	}

	private long seatsTaken(TuitionClass tuitionClass, LocalDate day) {
		return enrolments.countSeats(List.of(tuitionClass.getId()), day).stream()
				.mapToLong(EnrolmentRepository.SeatCount::getSeats).sum();
	}

	private TuitionClass findClass(long classId) {
		return classes.findById(classId)
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	private static BusinessRuleException dateInPast() {
		return new BusinessRuleException("DATE_IN_PAST", "Choose today or a later date");
	}

	private static String nameOf(Student student) {
		return student.getStudentNo() + " " + student.getFullName();
	}

	private static EnrolmentResponse toResponse(Enrolment enrolment) {
		Student student = enrolment.getStudent();
		return new EnrolmentResponse(enrolment.getId(), student.getId(), student.getStudentNo(),
				student.getFullName(), student.getGrade(), enrolment.getStartDate(), enrolment.getEndDate());
	}
}
