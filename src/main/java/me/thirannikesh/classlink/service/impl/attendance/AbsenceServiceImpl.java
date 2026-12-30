package me.thirannikesh.classlink.service.impl.attendance;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.dto.response.attendance.UnmarkedClassResponse;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.attendance.Attendance;
import me.thirannikesh.classlink.entity.attendance.AttendanceStatus;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.classes.AbsenceCheck;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.SessionStatus;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.attendance.AttendanceRepository;
import me.thirannikesh.classlink.repository.classes.ClassSessionRepository;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.attendance.AbsenceService;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.impl.classes.ClassTexts;
import me.thirannikesh.classlink.service.impl.notification.ParentMessages;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class AbsenceServiceImpl implements AbsenceService {

	private static final Logger log = LoggerFactory.getLogger(AbsenceServiceImpl.class);
	/** After the server was off, older classes are left alone. */
	private static final int CATCH_UP_DAYS = 7;
	/** A message about a class that ended long ago would only confuse. */
	private static final int TELL_UNTIL_HOURS = 3;
	private static final int UNMARKED_SHOWN_HOURS = 24;

	private final AttendanceRepository attendances;
	private final ClassSessionRepository sessions;
	private final EnrolmentRepository enrolments;
	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final UserAccountRepository users;
	private final ParentMessages parents;
	private final AuditService audit;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	public void markAbsences() {
		for (Long instituteId : institutes.findIdsByStatus(InstituteStatus.ACTIVE)) {
			try {
				TenantContext.runAs(instituteId, () -> {
					List<Long> waiting = transaction.execute(status -> {
						LocalDateTime now = LocalDates.now(clock);
						return sessions.findToCheck(now.minusDays(CATCH_UP_DAYS),
								now.minusMinutes(currentSetting().getAbsentAfterMin()));
					});
					// One class at a time, so the door never waits long for the lock.
					waiting.forEach(sessionId -> transaction.executeWithoutResult(status -> check(
							institutes.lockForChange(instituteId).orElseThrow(), sessionId)));
				});
			} catch (RuntimeException ex) {
				log.error("Marking absences failed for institute {}", instituteId, ex);
			}
		}
	}

	private void check(Institute institute, long sessionId) {
		// Read again after the lock, because the class may just have been cancelled.
		ClassSession session = sessions.findById(sessionId).orElse(null);
		if (session == null || session.getStatus() == SessionStatus.CANCELLED || session.getAbsenceCheck() != null) {
			return;
		}
		Map<Long, Attendance> marked = attendances.findBySession(session).stream()
				.collect(Collectors.toMap(each -> each.getStudent().getId(), Function.identity()));
		List<Student> missing = enrolments.findExpected(session.getTuitionClass(), session.getStartsAt().toLocalDate(),
				LocalDates.instant(session.getStartsAt())).stream()
				.filter(student -> !marked.containsKey(student.getId()) || !marked.get(student.getId()).counts())
				.toList();
		boolean nobodyCame = marked.values().stream()
				.noneMatch(each -> each.hasArrived() || each.getStatus() == AttendanceStatus.NOT_LET_IN);
		if (!missing.isEmpty() && nobodyCame) {
			sessions.saveAbsenceCheck(sessionId, AbsenceCheck.NOBODY_CAME);
			return;
		}
		missing.forEach(student -> markAbsent(
				marked.getOrDefault(student.getId(), new Attendance(session, student)), institute));
		sessions.saveAbsenceCheck(sessionId, AbsenceCheck.DONE);
	}

	private void markAbsent(Attendance attendance, Institute institute) {
		attendance.miss(AttendanceStatus.ABSENT, null, null);
		attendances.save(attendance);
		ClassSession session = attendance.getSession();
		if (!currentSetting().isAbsenceSmsEnabled()
				|| session.getEndsAt().plusHours(TELL_UNTIL_HOURS).isBefore(LocalDates.now(clock))) {
			return;
		}
		Student student = attendance.getStudent();
		parents.queue(SmsEventType.STUDENT_ABSENT, "STUDENT_ABSENT:" + session.getId() + ":" + student.getId(), student,
				language -> Map.of("institute", institute.getName(), "student", student.getFullName(), "class",
						session.getTuitionClass().getName(), "date",
						ClassTexts.date(session.getStartsAt().toLocalDate(), language), "time",
						ClassTexts.time(session.getStartsAt().toLocalTime()), "phone",
						PhoneNumbers.local(institute.getContactPhone())));
	}

	@Override
	@Transactional
	public void excuse(CurrentUser user, long sessionId, long studentId, String reason) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		ClassSession session = findSession(user, sessionId);
		LocalDate day = session.getStartsAt().toLocalDate();
		Student student = enrolments.findStudents(session.getTuitionClass(), day, day).stream()
				.filter(each -> each.getId() == studentId).findFirst()
				.orElseThrow(AbsenceServiceImpl::studentNotFound);
		Attendance attendance = attendances.findBySessionAndStudentId(session, studentId)
				.orElseGet(() -> new Attendance(session, student));
		// A student who was not let in did come, and has no absence to excuse.
		if (attendance.hasArrived() || attendance.getStatus() == AttendanceStatus.NOT_LET_IN) {
			throw new ConflictException("STUDENT_ARRIVED", "This student has already come to the class");
		}
		AttendanceStatus before = attendance.getStatus();
		attendance.miss(AttendanceStatus.EXCUSED, users.getReferenceById(user.id()), reason);
		attendances.saveAndFlush(attendance);
		record(attendance, before, AttendanceStatus.EXCUSED, reason);
	}

	@Override
	@Transactional
	public void removeExcuse(CurrentUser user, long sessionId, long studentId, String reason) {
		Institute institute = institutes.lockForChange(TenantContext.require()).orElseThrow();
		ClassSession session = findSession(user, sessionId);
		Optional<Attendance> excused = attendances.findBySessionAndStudentId(session, studentId)
				.filter(each -> each.getStatus() == AttendanceStatus.EXCUSED);
		Attendance attendance = excused.orElseThrow(AbsenceServiceImpl::studentNotFound);
		if (session.getAbsenceCheck() == AbsenceCheck.DONE) {
			// The others were already checked, so nothing else would mark this student.
			record(attendance, AttendanceStatus.EXCUSED, AttendanceStatus.ABSENT, reason);
			markAbsent(attendance, institute);
		} else {
			record(attendance, AttendanceStatus.EXCUSED, null, reason);
			attendances.delete(attendance);
		}
	}

	private void record(Attendance attendance, AttendanceStatus before, AttendanceStatus after, String reason) {
		audit.record(AuditAction.ATTENDANCE_CHANGED, "attendance", attendance.getId(), values(attendance, before),
				values(attendance, after), reason);
	}

	private static Map<String, Object> values(Attendance attendance, AttendanceStatus status) {
		Student student = attendance.getStudent();
		ClassSession session = attendance.getSession();
		return Map.of("student", student.getStudentNo() + " " + student.getFullName(), "class",
				session.getTuitionClass().getName(), "startsAt", session.getStartsAt().toString(), "attendance",
				status == null ? "" : status.name());
	}

	@Override
	@Transactional(readOnly = true)
	public List<UnmarkedClassResponse> findUnmarked() {
		return sessions.findUnmarked(LocalDates.now(clock).minusHours(UNMARKED_SHOWN_HOURS)).stream()
				.map(session -> new UnmarkedClassResponse(session.getId(), session.getTuitionClass().getName(),
						session.getStartsAt()))
				.toList();
	}

	/** Teachers reach only their own classes. */
	private ClassSession findSession(CurrentUser user, long sessionId) {
		ClassSession session = sessions.findById(sessionId)
				.filter(found -> user.role() != Role.TEACHER
						|| found.getTuitionClass().getTeacher().getId() == user.id())
				.orElseThrow(() -> new ResourceNotFoundException("SESSION_NOT_FOUND", "The class date was not found"));
		if (session.getStatus() == SessionStatus.CANCELLED) {
			throw new ConflictException("SESSION_CANCELLED", "This class is already cancelled");
		}
		return session;
	}

	private static ResourceNotFoundException studentNotFound() {
		return new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found");
	}

	private InstituteSetting currentSetting() {
		return settings.findCurrent().orElseGet(InstituteSetting::new);
	}
}
