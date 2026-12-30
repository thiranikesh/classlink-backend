package me.thirannikesh.classlink.service.impl.classes;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.classes.SlotRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.Hall;
import me.thirannikesh.classlink.entity.classes.SessionStatus;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.ClassSessionRepository;
import me.thirannikesh.classlink.repository.classes.HallRepository;
import me.thirannikesh.classlink.repository.classes.TimetableSlotRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.classes.ClassNoticeService;
import me.thirannikesh.classlink.service.classes.ClassNoticeService.Notice;
import me.thirannikesh.classlink.service.classes.TimetableService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Every change locks the institute first, so two people cannot book the same hall at the same moment. */
@Service
@RequiredArgsConstructor
public class TimetableServiceImpl implements TimetableService {

	private static final Logger log = LoggerFactory.getLogger(TimetableServiceImpl.class);
	/** Stands for "no end planned" when dates are compared. */
	private static final LocalDate NO_END = LocalDate.of(9999, 12, 31);

	private final TimetableSlotRepository slots;
	private final ClassSessionRepository sessions;
	private final TuitionClassRepository classes;
	private final HallRepository halls;
	private final InstituteRepository institutes;
	private final ClassNoticeService notices;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	@Transactional
	public void addSlot(long classId, SlotRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		TuitionClass tuitionClass = findOpenClass(classId);
		TimetableSlot slot = add(tuitionClass, request, request.from(), null, null);
		notices.send(tuitionClass, slot.getValidFrom(), NO_END,
				new Notice(SmsEventType.TIMETABLE_ADDED, language -> describe(slot, slot.getValidFrom(), language)),
				"timetable-added:" + slot.getId());
	}

	@Override
	@Transactional
	public void changeSlot(long classId, long slotId, SlotRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		TuitionClass tuitionClass = findOpenClass(classId);
		TimetableSlot slot = findSlot(classId, slotId);
		// A time that was already due to end still ends on that day after the change.
		LocalDate lastDay = slot.getValidTo();
		if (slot.getDayOfWeek() == request.dayOfWeek() && slot.getStartTime().equals(request.startTime())
				&& slot.getEndTime().equals(request.endTime())
				&& Objects.equals(slot.getHall().getId(), request.hallId())) {
			throw new BusinessRuleException("NOTHING_CHANGED", "Choose a different day, time or hall");
		}
		// Another slot may still apply until this one begins.
		LocalDate begins = slot.getValidFrom();
		LocalDate from = later(stop(slot, firstDayOfChange(request)), begins);
		TimetableSlot changed = add(tuitionClass, request, from, lastDay, slot);
		notices.send(tuitionClass, changed.getValidFrom(), lastDay == null ? NO_END : lastDay,
				new Notice(SmsEventType.TIMETABLE_CHANGED, language -> {
					Map<String, String> values = describe(changed, changed.getValidFrom(), language);
					values.put("oldDay", ClassTexts.day(slot.getDayOfWeek(), language));
					values.put("oldTime", ClassTexts.time(slot.getStartTime()));
					return values;
				}), "timetable-changed:" + changed.getId());
		removeIfUnused(slot);
	}

	@Override
	@Transactional
	public void endSlot(long classId, long slotId, LocalDate from) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		TimetableSlot slot = findSlot(classId, slotId);
		LocalDate lastDay = slot.getValidTo() == null ? NO_END : slot.getValidTo();
		LocalDate firstDay = later(stop(slot, from), slot.getValidFrom());
		notices.send(slot.getTuitionClass(), firstDay, lastDay,
				new Notice(SmsEventType.TIMETABLE_ENDED, language -> describe(slot, firstDay, language)),
				"timetable-ended:" + slotId + ":" + firstDay);
		removeIfUnused(slot);
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<SessionResponse> upcoming(long classId, Pageable pageable) {
		findClass(classId);
		return PageResponse.of(sessions.findUpcoming(classId, LocalDates.now(clock), pageable),
				SessionResponse::of);
	}

	@Override
	public void createMissingSessions() {
		for (Long instituteId : institutes.findIdsByStatus(InstituteStatus.ACTIVE)) {
			try {
				TenantContext.runAs(instituteId, () -> transaction.executeWithoutResult(status -> {
					institutes.lockForChange(instituteId).orElseThrow();
					createMissingForInstitute();
				}));
			} catch (RuntimeException ex) {
				log.error("Creating class dates failed for institute {}", instituteId, ex);
			}
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void createMissingForInstitute() {
		slots.findAllCurrent(LocalDates.today(clock)).forEach(this::createSessions);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void endAll(TuitionClass tuitionClass) {
		LocalDate today = LocalDates.today(clock);
		List<TimetableSlot> current = slots.findCurrent(List.of(tuitionClass.getId()), today);
		for (TimetableSlot slot : current) {
			// Nothing is left to stop when its last class was today and has already started.
			if (slot.getValidTo() == null || !slot.getValidTo().isBefore(firstDayToStop(slot, today))) {
				stop(slot, today);
			}
		}
		sessions.deleteUpcoming(tuitionClass.getId(), LocalDates.now(clock));
		current.forEach(this::removeIfUnused);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void requireFree(UserAccount teacher, TuitionClass tuitionClass) {
		LocalDate today = LocalDates.today(clock);
		for (TimetableSlot slot : slots.findCurrent(List.of(tuitionClass.getId()), today)) {
			requireTeacherFree(teacher, slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime(),
					later(slot.getValidFrom(), today), slot.getValidTo() == null ? NO_END : slot.getValidTo());
			refuseMovedClashes(slot, teacher);
		}
		for (ClassSession moved : sessions.findMoved(tuitionClass.getId(), LocalDates.now(clock))) {
			LocalDate day = moved.getStartsAt().toLocalDate();
			SessionClashes.refuse(sessions.findBusy(EnumSet.of(SessionStatus.SCHEDULED, SessionStatus.MOVED),
					moved.getHall().getId(), teacher.getId(), day.atStartOfDay(), day.plusDays(1).atStartOfDay()),
					moved, moved.getStartsAt(), moved.getEndsAt(), moved.getHall());
		}
	}

	/** When the new time has already passed today, today's class keeps the old time. Otherwise it would disappear. */
	private LocalDate firstDayOfChange(SlotRequest request) {
		LocalDateTime now = LocalDates.now(clock);
		boolean passedToday = request.from().equals(now.toLocalDate())
				&& request.dayOfWeek() == now.getDayOfWeek().getValue()
				&& !request.startTime().isAfter(now.toLocalTime());
		return passedToday ? request.from().plusDays(1) : request.from();
	}

	/** The last day is null when no end is planned, and the replaced slot when the time is new. */
	private TimetableSlot add(TuitionClass tuitionClass, SlotRequest request, LocalDate firstDay, LocalDate lastDay,
			TimetableSlot replaced) {
		requireNotPast(request.from());
		LocalTime start = request.startTime();
		LocalTime end = request.endTime();
		if (!end.isAfter(start)) {
			throw new BusinessRuleException("END_BEFORE_START", "The end time must be after the start time");
		}
		Hall hall = halls.findById(request.hallId())
				.orElseThrow(() -> new ResourceNotFoundException("HALL_NOT_FOUND", "The hall was not found"));
		LocalDate from = later(firstDay, tuitionClass.getStartDate());
		LocalDate to = lastDay == null ? NO_END : lastDay;

		slots.findByHallAndDay(hall.getId(), request.dayOfWeek(), from, to).stream()
				.filter(slot -> slot.overlaps(start, end)).findFirst().ifPresent(clash -> {
					throw SessionClashes.hallBusy(SessionClashes.describe(clash));
				});
		requireTeacherFree(tuitionClass.getTeacher(), request.dayOfWeek(), start, end, from, to);

		TimetableSlot slot = new TimetableSlot();
		slot.setTuitionClass(tuitionClass);
		slot.setHall(hall);
		slot.setDayOfWeek(request.dayOfWeek());
		slot.setStartTime(start);
		slot.setEndTime(end);
		slot.setValidFrom(from);
		slot.setValidTo(lastDay);
		slots.saveAndFlush(slot);
		if (replaced != null) {
			keepChangedSessions(replaced, slot);
		}
		createSessions(slot);
		refuseMovedClashes(slot, tuitionClass.getTeacher());
		return slot;
	}

	/**
	 * A week whose class was cancelled or moved stays that way after the weekly time changes. The new slot takes that
	 * class over, so no other class is created for the same week.
	 */
	private void keepChangedSessions(TimetableSlot replaced, TimetableSlot slot) {
		LocalDate monday = slot.getValidFrom().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		for (ClassSession session : sessions.findBySlotAndPlannedDateGreaterThanEqual(replaced, monday)) {
			LocalDate date = session.getPlannedDate()
					.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(slot.getDayOfWeek() - 1L);
			boolean isInNewSlot = !date.isBefore(slot.getValidFrom())
					&& (slot.getValidTo() == null || !date.isAfter(slot.getValidTo()));
			if (session.getStatus() != SessionStatus.SCHEDULED && isInNewSlot) {
				if (!session.getPlannedDate().isAfter(replaced.getValidTo())) {
					// Otherwise the daily job would create the old date again.
					endBefore(replaced, session.getPlannedDate());
				}
				session.setSlot(slot);
				session.setPlannedDate(date);
			}
		}
		sessions.flush();
	}

	/** The weekly times were compared before. This finds single classes that were moved to one of the slot's dates. */
	private void refuseMovedClashes(TimetableSlot slot, UserAccount teacher) {
		LocalDate today = LocalDates.today(clock);
		List<ClassSession> moved = sessions.findBusy(EnumSet.of(SessionStatus.MOVED), slot.getHall().getId(),
				teacher.getId(), today.atStartOfDay(), LocalDates.lastSessionDay(clock).plusDays(1).atStartOfDay());
		if (moved.isEmpty()) {
			return;
		}
		sessions.findBySlotAndPlannedDateGreaterThanEqual(slot, today).stream()
				.filter(session -> session.getStatus() == SessionStatus.SCHEDULED)
				.forEach(session -> SessionClashes.refuse(moved, session, session.getStartsAt(), session.getEndsAt(),
						session.getHall()));
	}

	private void requireTeacherFree(UserAccount teacher, int day, LocalTime start, LocalTime end, LocalDate from,
			LocalDate to) {
		slots.findByTeacherAndDay(teacher.getId(), day, from, to).stream()
				.filter(slot -> slot.overlaps(start, end)).findFirst().ifPresent(clash -> {
					throw SessionClashes.teacherBusy(SessionClashes.describe(clash));
				});
	}

	/**
	 * Ends the slot the day before, and gives the first day without it. That is tomorrow when today's class has
	 * already started or students have come to it. The caller then calls removeIfUnused.
	 */
	private LocalDate stop(TimetableSlot slot, LocalDate requested) {
		requireNotPast(requested);
		LocalDate from = firstDayToStop(slot, requested);
		if (slot.getValidTo() != null && slot.getValidTo().isBefore(from)) {
			throw new ConflictException("SLOT_ENDED", "This weekly time has already ended");
		}
		sessions.deletePlannedFrom(slot.getId(), from);
		endBefore(slot, from);
		slots.flush();
		return from;
	}

	/** A slot that has not begun by then gets a last day in the past, so it no longer counts anywhere. */
	private void endBefore(TimetableSlot slot, LocalDate day) {
		slot.setValidTo(slot.getValidFrom().isBefore(day) ? day.minusDays(1) : LocalDates.today(clock).minusDays(1));
	}

	/** A slot that never applied is deleted, unless a cancelled or moved class still refers to it. */
	private void removeIfUnused(TimetableSlot slot) {
		if (slot.getValidTo() != null && slot.getValidTo().isBefore(slot.getValidFrom())
				&& !sessions.existsBySlot(slot)) {
			slots.delete(slot);
			slots.flush();
		}
	}

	/** A class that has started, or to which students have come, is never removed (CLS-10). */
	private LocalDate firstDayToStop(TimetableSlot slot, LocalDate requested) {
		LocalDateTime now = LocalDates.now(clock);
		boolean kept = sessions.hasArrivals(slot.getId(), requested);
		boolean startedToday = requested.equals(now.toLocalDate()) && !slot.getValidFrom().isAfter(requested)
				&& slot.getDayOfWeek() == requested.getDayOfWeek().getValue()
				&& !slot.getStartTime().isAfter(now.toLocalTime());
		return startedToday || kept ? requested.plusDays(1) : requested;
	}

	private void createSessions(TimetableSlot slot) {
		LocalDate today = LocalDates.today(clock);
		LocalDate first = later(slot.getValidFrom(), today);
		if (first.equals(today) && slot.getEndTime().isBefore(LocalDates.now(clock).toLocalTime())) {
			// Today's class would already be over, so nobody attended it.
			first = today.plusDays(1);
		}
		LocalDate last = LocalDates.lastSessionDay(clock);
		if (slot.getValidTo() != null && slot.getValidTo().isBefore(last)) {
			last = slot.getValidTo();
		}
		Set<LocalDate> existing = sessions.findPlannedDates(slot.getId(), first);
		List<ClassSession> missing = new ArrayList<>();
		LocalDate date = first.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(slot.getDayOfWeek())));
		for (; !date.isAfter(last); date = date.plusWeeks(1)) {
			if (existing.contains(date)) {
				continue;
			}
			ClassSession session = new ClassSession();
			session.setTuitionClass(slot.getTuitionClass());
			session.setSlot(slot);
			session.setHall(slot.getHall());
			session.setPlannedDate(date);
			session.setStartsAt(date.atTime(slot.getStartTime()));
			session.setEndsAt(date.atTime(slot.getEndTime()));
			missing.add(session);
		}
		sessions.saveAll(missing);
	}

	private TuitionClass findClass(long classId) {
		return classes.findById(classId)
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	private TuitionClass findOpenClass(long classId) {
		TuitionClass tuitionClass = findClass(classId);
		if (tuitionClass.getStatus() != ClassStatus.ACTIVE) {
			throw new ConflictException("CLASS_CLOSED", "This class is closed");
		}
		return tuitionClass;
	}

	private TimetableSlot findSlot(long classId, long slotId) {
		return slots.findById(slotId).filter(slot -> slot.getTuitionClass().getId() == classId)
				.orElseThrow(() -> new ResourceNotFoundException("SLOT_NOT_FOUND", "The weekly time was not found"));
	}

	private void requireNotPast(LocalDate date) {
		if (date.isBefore(LocalDates.today(clock))) {
			throw new BusinessRuleException("DATE_IN_PAST", "Choose today or a later date");
		}
	}

	private static LocalDate later(LocalDate a, LocalDate b) {
		return a.isAfter(b) ? a : b;
	}

	private static Map<String, String> describe(TimetableSlot slot, LocalDate from, Language language) {
		return new HashMap<>(Map.of("date", ClassTexts.date(from, language), "day",
				ClassTexts.day(slot.getDayOfWeek(), language), "time", ClassTexts.time(slot.getStartTime()), "hall",
				slot.getHall().getName()));
	}
}
