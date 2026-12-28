package me.thirannikesh.classlink.service.impl.classes;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.Hall;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.ClassSessionRepository;
import me.thirannikesh.classlink.repository.classes.HallRepository;
import me.thirannikesh.classlink.repository.classes.TimetableSlotRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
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
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	@Transactional
	public void addSlot(long classId, SlotRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		add(findOpenClass(classId), request, request.from(), null);
	}

	@Override
	@Transactional
	public void changeSlot(long classId, long slotId, SlotRequest request) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		TuitionClass tuitionClass = findOpenClass(classId);
		TimetableSlot slot = findSlot(classId, slotId);
		// A time that was already due to end still ends on that day after the change.
		LocalDate lastDay = slot.getValidTo();
		add(tuitionClass, request, stop(slot, request.from()), lastDay);
	}

	@Override
	@Transactional
	public void endSlot(long classId, long slotId, LocalDate from) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		stop(findSlot(classId, slotId), from);
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<SessionResponse> upcoming(long classId, Pageable pageable) {
		findClass(classId);
		return PageResponse.of(sessions.findUpcoming(classId, LocalDates.now(clock), pageable),
				session -> new SessionResponse(session.getId(), session.getStartsAt(), session.getEndsAt(),
						session.getHall().getName(), session.getStatus()));
	}

	@Override
	public void createMissingSessions() {
		for (Long instituteId : institutes.findIdsByStatus(InstituteStatus.ACTIVE)) {
			try {
				TenantContext.runAs(instituteId, () -> transaction.executeWithoutResult(status -> {
					institutes.lockForChange(instituteId).orElseThrow();
					slots.findAllCurrent(LocalDates.today(clock)).forEach(this::createSessions);
				}));
			} catch (RuntimeException ex) {
				log.error("Creating class dates failed for institute {}", instituteId, ex);
			}
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void endAll(TuitionClass tuitionClass) {
		LocalDate today = LocalDates.today(clock);
		for (TimetableSlot slot : slots.findCurrent(List.of(tuitionClass.getId()), today)) {
			// Nothing is left to stop when its last class was today and has already started.
			if (slot.getValidTo() == null || !slot.getValidTo().isBefore(firstDayToStop(slot, today))) {
				stop(slot, today);
			}
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void requireFree(UserAccount teacher, TuitionClass tuitionClass) {
		LocalDate today = LocalDates.today(clock);
		for (TimetableSlot slot : slots.findCurrent(List.of(tuitionClass.getId()), today)) {
			requireTeacherFree(teacher, slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime(),
					later(slot.getValidFrom(), today), slot.getValidTo() == null ? NO_END : slot.getValidTo());
		}
	}

	/** The last day is null when no end is planned. */
	private void add(TuitionClass tuitionClass, SlotRequest request, LocalDate firstDay, LocalDate lastDay) {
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
					throw new ConflictException("HALL_BUSY", "Another class uses this hall at this time",
							describe(clash));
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
		createSessions(slots.saveAndFlush(slot));
	}

	private void requireTeacherFree(UserAccount teacher, int day, LocalTime start, LocalTime end, LocalDate from,
			LocalDate to) {
		slots.findByTeacherAndDay(teacher.getId(), day, from, to).stream()
				.filter(slot -> slot.overlaps(start, end)).findFirst().ifPresent(clash -> {
					throw new ConflictException("TEACHER_BUSY", "The teacher has another class at this time",
							describe(clash));
				});
	}

	/**
	 * Removes the slot when it has not been used yet, or ends it the day before. Gives the first day without it,
	 * which is tomorrow when today's class has already started.
	 */
	private LocalDate stop(TimetableSlot slot, LocalDate requested) {
		requireNotPast(requested);
		LocalDate from = firstDayToStop(slot, requested);
		if (slot.getValidTo() != null && slot.getValidTo().isBefore(from)) {
			throw new ConflictException("SLOT_ENDED", "This weekly time has already ended");
		}
		sessions.deletePlannedFrom(slot.getId(), from);
		if (slot.getValidFrom().isBefore(from)) {
			slot.setValidTo(from.minusDays(1));
		} else {
			slots.delete(slot);
		}
		slots.flush();
		return from;
	}

	/** A class that has started belongs to the history, so it is never removed (CLS-10). */
	private LocalDate firstDayToStop(TimetableSlot slot, LocalDate requested) {
		LocalDateTime now = LocalDates.now(clock);
		boolean startedToday = requested.equals(now.toLocalDate()) && !slot.getValidFrom().isAfter(requested)
				&& slot.getDayOfWeek() == requested.getDayOfWeek().getValue()
				&& !slot.getStartTime().isAfter(now.toLocalTime());
		return startedToday ? requested.plusDays(1) : requested;
	}

	private void createSessions(TimetableSlot slot) {
		LocalDate today = LocalDates.today(clock);
		LocalDate first = later(slot.getValidFrom(), today);
		if (first.equals(today) && slot.getEndTime().isBefore(LocalDates.now(clock).toLocalTime())) {
			// Today's class would already be over, so nobody attended it.
			first = today.plusDays(1);
		}
		LocalDate last = YearMonth.from(today).plusMonths(1).atEndOfMonth();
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

	/** Lets the frontend name the clash in the user's language. */
	static Map<String, Object> describe(TimetableSlot slot) {
		return Map.of("className", slot.getTuitionClass().getName(), "hall", slot.getHall().getName(), "day",
				slot.getDayOfWeek(), "start", slot.getStartTime().toString(), "end", slot.getEndTime().toString());
	}
}
