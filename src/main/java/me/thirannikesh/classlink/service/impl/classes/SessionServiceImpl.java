package me.thirannikesh.classlink.service.impl.classes;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.classes.SessionCancelRequest;
import me.thirannikesh.classlink.dto.request.classes.SessionMoveRequest;
import me.thirannikesh.classlink.dto.response.classes.ChildResponse;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.Hall;
import me.thirannikesh.classlink.entity.classes.SessionStatus;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.ClassSessionRepository;
import me.thirannikesh.classlink.repository.classes.HallRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.classes.ClassNoticeService;
import me.thirannikesh.classlink.service.classes.ClassNoticeService.Notice;
import me.thirannikesh.classlink.service.classes.SessionService;
import me.thirannikesh.classlink.service.classes.TimetableService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Every change locks the institute first, so a hall or teacher cannot be booked twice at the same moment. */
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements SessionService {

	private final ClassSessionRepository sessions;
	private final HallRepository halls;
	private final StudentRepository students;
	private final InstituteRepository institutes;
	private final TimetableService timetable;
	private final ClassNoticeService notices;
	private final AuditService audit;
	private final Clock clock;

	/** A checked move, not yet saved. */
	private record Target(LocalDateTime startsAt, LocalDateTime endsAt, Hall hall) {
	}

	@Override
	@Transactional
	public SessionResponse cancel(CurrentUser user, long sessionId, SessionCancelRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		ClassSession session = findToCancel(user, sessionId, request.version());
		String reason = request.reason().trim();
		notices.send(session.getTuitionClass(), firstDay(session, null), lastDay(session, null),
				cancelNotice(session, reason), "session-cancelled:" + sessionId);
		session.setStatus(SessionStatus.CANCELLED);
		session.setChangeReason(reason);
		audit.record(AuditAction.SESSION_CANCELLED, "class_session", sessionId, null,
				auditValues(session, session.getStartsAt(), session.getEndsAt(), session.getHall()), reason);
		return SessionResponse.of(sessions.saveAndFlush(session));
	}

	@Override
	@Transactional
	public SessionResponse move(CurrentUser user, long sessionId, SessionMoveRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		ClassSession session = findToMove(user, sessionId, request.version());
		Target target = checkMove(session, request);
		String reason = request.reason().trim();
		// The version makes each move of the same class a new event, but not a repeated request.
		notices.send(session.getTuitionClass(), firstDay(session, target), lastDay(session, target),
				moveNotice(session, target, reason), "session-moved:" + sessionId + ":" + request.version());
		audit.record(AuditAction.SESSION_MOVED, "class_session", sessionId,
				auditValues(session, session.getStartsAt(), session.getEndsAt(), session.getHall()),
				auditValues(session, target.startsAt(), target.endsAt(), target.hall()), reason);
		if (session.getOriginalStartsAt() == null) {
			session.setOriginalStartsAt(session.getStartsAt());
			session.setOriginalEndsAt(session.getEndsAt());
			session.setOriginalHall(session.getHall());
		}
		session.setStartsAt(target.startsAt());
		session.setEndsAt(target.endsAt());
		session.setHall(target.hall());
		session.setStatus(SessionStatus.MOVED);
		session.setChangeReason(reason);
		if (isAsPlanned(session)) {
			// Moved back, so it follows the weekly time again.
			session.setStatus(SessionStatus.SCHEDULED);
			session.setChangeReason(null);
			session.setOriginalStartsAt(null);
			session.setOriginalEndsAt(null);
			session.setOriginalHall(null);
		}
		return SessionResponse.of(sessions.saveAndFlush(session));
	}

	@Override
	@Transactional(readOnly = true)
	public NoticeResponse previewCancel(CurrentUser user, long sessionId, SessionCancelRequest request,
			Language language) {
		ClassSession session = findToCancel(user, sessionId, request.version());
		return notices.preview(session.getTuitionClass(), firstDay(session, null), lastDay(session, null),
				cancelNotice(session, request.reason().trim()), language);
	}

	@Override
	@Transactional
	public NoticeResponse previewMove(CurrentUser user, long sessionId, SessionMoveRequest request,
			Language language) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		ClassSession session = findToMove(user, sessionId, request.version());
		Target target = checkMove(session, request);
		return notices.preview(session.getTuitionClass(), firstDay(session, target), lastDay(session, target),
				moveNotice(session, target, request.reason().trim()), language);
	}

	@Override
	@Transactional(readOnly = true)
	public List<SessionResponse> week(CurrentUser user, LocalDate from, Long studentId) {
		LocalDateTime start = from.atStartOfDay();
		LocalDateTime before = start.plusWeeks(1);
		List<ClassSession> found = user.role() == Role.TEACHER ? sessions.findForTeacher(user.id(), start, before)
				: sessions.findForStudent(findOwnStudent(user, studentId), start, before);
		return found.stream().map(SessionResponse::of).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<ChildResponse> children(CurrentUser user) {
		return students.findChildren(user.id()).stream().map(student -> new ChildResponse(student.getId(),
				student.getStudentNo(), student.getFullName(), student.getGrade())).toList();
	}

	private long findOwnStudent(CurrentUser user, Long studentId) {
		Stream<Student> own = switch (user.role()) {
			case STUDENT -> students.findByUserId(user.id()).stream();
			case PARENT -> students.findChildren(user.id()).stream()
					.filter(child -> Objects.equals(child.getId(), studentId));
			default -> Stream.empty();
		};
		return own.findFirst().map(Student::getId).orElseThrow(
				() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
	}

	private ClassSession findToCancel(CurrentUser user, long sessionId, long version) {
		ClassSession session = findUncancelled(user, sessionId, version);
		if (!session.getEndsAt().isAfter(LocalDates.now(clock))) {
			throw new ConflictException("SESSION_OVER", "This class is already over");
		}
		return session;
	}

	private ClassSession findToMove(CurrentUser user, long sessionId, long version) {
		ClassSession session = findUncancelled(user, sessionId, version);
		if (!session.getStartsAt().isAfter(LocalDates.now(clock))) {
			throw new ConflictException("SESSION_STARTED", "This class has already started");
		}
		return session;
	}

	/** Teachers reach only their own classes. */
	private ClassSession findUncancelled(CurrentUser user, long sessionId, long version) {
		ClassSession session = sessions.findById(sessionId)
				.filter(found -> user.role() != Role.TEACHER
						|| found.getTuitionClass().getTeacher().getId() == user.id())
				.orElseThrow(() -> new ResourceNotFoundException("SESSION_NOT_FOUND", "The class date was not found"));
		if (session.getStatus() == SessionStatus.CANCELLED) {
			throw new ConflictException("SESSION_CANCELLED", "This class is already cancelled");
		}
		if (session.getVersion() != version) {
			throw new ConflictException("RECORD_CHANGED", "Someone else changed this record. Reload it and try again");
		}
		return session;
	}

	private Target checkMove(ClassSession session, SessionMoveRequest request) {
		LocalTime start = request.startTime();
		LocalTime end = request.endTime();
		if (!end.isAfter(start)) {
			throw new BusinessRuleException("END_BEFORE_START", "The end time must be after the start time");
		}
		LocalDateTime now = LocalDates.now(clock);
		LocalDateTime startsAt = request.date().atTime(start);
		if (!startsAt.isAfter(now)) {
			throw new BusinessRuleException("TIME_IN_PAST", "Choose a time that is still ahead");
		}
		if (request.date().isAfter(LocalDates.lastSessionDay(clock))) {
			throw new BusinessRuleException("DATE_TOO_FAR", "Choose a date up to the end of next month");
		}
		Hall hall = halls.findById(request.hallId())
				.orElseThrow(() -> new ResourceNotFoundException("HALL_NOT_FOUND", "The hall was not found"));
		LocalDateTime endsAt = request.date().atTime(end);
		if (startsAt.equals(session.getStartsAt()) && endsAt.equals(session.getEndsAt())
				&& Objects.equals(hall.getId(), session.getHall().getId())) {
			throw new BusinessRuleException("NOTHING_CHANGED", "Choose a different date, time or hall");
		}
		// On the first of a month the daily job may not have created the new dates yet.
		timetable.createMissingForInstitute();
		SessionClashes.refuse(sessions.findBusy(EnumSet.of(SessionStatus.SCHEDULED, SessionStatus.MOVED), hall.getId(),
				session.getTuitionClass().getTeacher().getId(), request.date().atStartOfDay(),
				request.date().plusDays(1).atStartOfDay()), session, startsAt, endsAt, hall);
		return new Target(startsAt, endsAt, hall);
	}

	private static boolean isAsPlanned(ClassSession session) {
		TimetableSlot slot = session.getSlot();
		LocalDate day = session.getPlannedDate();
		return (slot.getValidTo() == null || !slot.getValidTo().isBefore(day))
				&& session.getStartsAt().equals(day.atTime(slot.getStartTime()))
				&& session.getEndsAt().equals(day.atTime(slot.getEndTime()))
				&& Objects.equals(session.getHall().getId(), slot.getHall().getId());
	}

	/** Students enrolled on the old or the new day are told. */
	private static LocalDate firstDay(ClassSession session, Target target) {
		return days(session, target).min(LocalDate::compareTo).orElseThrow();
	}

	private static LocalDate lastDay(ClassSession session, Target target) {
		return days(session, target).max(LocalDate::compareTo).orElseThrow();
	}

	private static Stream<LocalDate> days(ClassSession session, Target target) {
		LocalDate current = session.getStartsAt().toLocalDate();
		return Stream.of(session.getPlannedDate(), current,
				target == null ? current : target.startsAt().toLocalDate());
	}

	private static Notice cancelNotice(ClassSession session, String reason) {
		LocalDateTime startsAt = session.getStartsAt();
		return new Notice(SmsEventType.SESSION_CANCELLED, language -> Map.of("date",
				ClassTexts.date(startsAt.toLocalDate(), language), "time", ClassTexts.time(startsAt.toLocalTime()),
				"reason", reason));
	}

	private static Notice moveNotice(ClassSession session, Target target, String reason) {
		LocalDateTime before = session.getStartsAt();
		LocalDateTime after = target.startsAt();
		return new Notice(SmsEventType.SESSION_MOVED, language -> Map.of("oldDate",
				ClassTexts.date(before.toLocalDate(), language), "oldTime", ClassTexts.time(before.toLocalTime()),
				"date", ClassTexts.date(after.toLocalDate(), language), "time", ClassTexts.time(after.toLocalTime()),
				"hall", target.hall().getName(), "reason", reason));
	}

	private static Map<String, Object> auditValues(ClassSession session, LocalDateTime startsAt,
			LocalDateTime endsAt, Hall hall) {
		return Map.of("class", session.getTuitionClass().getName(), "startsAt", startsAt.toString(), "endsAt",
				endsAt.toString(), "hall", hall.getName());
	}
}
