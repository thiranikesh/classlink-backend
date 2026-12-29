package me.thirannikesh.classlink.service.impl.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.entity.classes.Enrolment;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.fee.FeeRecord;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.institute.JoinFeeRule;
import me.thirannikesh.classlink.repository.classes.TimetableSlotRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.service.fee.FeeChargingService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class FeeChargingServiceImpl implements FeeChargingService {

	private static final Logger log = LoggerFactory.getLogger(FeeChargingServiceImpl.class);
	/** Small enough that the office never waits long for the lock. */
	private static final int AT_ONCE = 200;
	private static final int DAYS_AFTER_JOINING = 7;

	private final FeeRecordRepository fees;
	private final TimetableSlotRepository slots;
	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	public void chargeMissing() {
		for (Long instituteId : institutes.findIdsByStatus(InstituteStatus.ACTIVE)) {
			try {
				TenantContext.runAs(instituteId, () -> {
					boolean more = true;
					while (more) {
						more = Boolean.TRUE.equals(transaction.execute(status -> {
							institutes.lockForChange(instituteId).orElseThrow();
							return chargeSomeMissing();
						}));
					}
				});
			} catch (RuntimeException ex) {
				log.error("Creating monthly fees failed for institute {}", instituteId, ex);
			}
		}
	}

	/** Returns whether there may be more to charge. */
	private boolean chargeSomeMissing() {
		YearMonth month = YearMonth.from(LocalDates.today(clock));
		record Place(long studentId, long classId) {
		}
		List<Enrolment> missing = fees.findNotCharged(month.atDay(1), month.atEndOfMonth(), Limit.of(AT_ONCE));
		if (missing.isEmpty()) {
			return false;
		}
		InstituteSetting setting = currentSetting();
		Set<Place> charged = new HashSet<>();
		for (Enrolment enrolment : missing) {
			if (charged.add(new Place(enrolment.getStudent().getId(), enrolment.getTuitionClass().getId()))) {
				charge(enrolment, month, setting);
			}
		}
		return missing.size() == AT_ONCE;
	}

	private InstituteSetting currentSetting() {
		return settings.findCurrent().orElseGet(InstituteSetting::new);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void chargeJoining(Enrolment enrolment) {
		YearMonth month = YearMonth.from(LocalDates.today(clock));
		if (YearMonth.from(enrolment.getStartDate()).equals(month)
				&& !fees.isCharged(enrolment.getStudent(), enrolment.getTuitionClass(), month.atDay(1))) {
			charge(enrolment, month, currentSetting());
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void removeAfterEnd(Enrolment enrolment) {
		LocalDate end = enrolment.getEndDate();
		boolean neverAttended = end.equals(enrolment.getStartDate());
		// The student is gone on the end date itself, so a month that begins on that day is not charged either.
		LocalDate first = neverAttended || end.getDayOfMonth() == 1 ? end.withDayOfMonth(1)
				: end.withDayOfMonth(1).plusMonths(1);
		fees.deleteUnused(enrolment, first);
	}

	private void charge(Enrolment enrolment, YearMonth month, InstituteSetting setting) {
		LocalDate start = enrolment.getStartDate();
		// Someone who joins on the 1st is there for the whole month.
		boolean joinedDuringMonth = start.isAfter(month.atDay(1));
		BigDecimal amount = enrolment.getTuitionClass().getMonthlyFee();
		LocalDate due = month.atDay(setting.getDueDay());
		if (joinedDuringMonth) {
			amount = joiningFee(setting.getJoinFeeRule(), enrolment.getTuitionClass(), start);
			LocalDate earliest = start.plusDays(DAYS_AFTER_JOINING);
			due = due.isBefore(earliest) ? earliest : due;
		}
		// Saved even when it is 0, so that a later change of the rule does not charge this month after all.
		fees.save(new FeeRecord(enrolment, month.atDay(1), amount, due));
	}

	private BigDecimal joiningFee(JoinFeeRule rule, TuitionClass tuitionClass, LocalDate start) {
		return switch (rule) {
			case FULL_MONTH -> tuitionClass.getMonthlyFee();
			case FREE_JOIN_MONTH -> BigDecimal.ZERO;
			case PRO_RATA -> proRata(tuitionClass, start);
		};
	}

	/** Uses the timetable, so cancelled and moved classes change nothing (FEE-3, FEE-15). */
	private BigDecimal proRata(TuitionClass tuitionClass, LocalDate start) {
		YearMonth month = YearMonth.from(start);
		List<TimetableSlot> times = slots.findCurrent(List.of(tuitionClass.getId()), month.atDay(1));
		long all = countClasses(times, month.atDay(1), month.atEndOfMonth());
		if (all == 0) {
			// Without a timetable there is nothing to divide by.
			return tuitionClass.getMonthlyFee();
		}
		long left = countClasses(times, start, month.atEndOfMonth());
		return tuitionClass.getMonthlyFee().multiply(BigDecimal.valueOf(left)).divide(BigDecimal.valueOf(all), 0,
				RoundingMode.HALF_UP);
	}

	private static long countClasses(List<TimetableSlot> times, LocalDate from, LocalDate to) {
		return from.datesUntil(to.plusDays(1)).mapToLong(day -> times.stream()
				.filter(slot -> slot.getDayOfWeek() == day.getDayOfWeek().getValue() && !slot.getValidFrom().isAfter(day)
						&& (slot.getValidTo() == null || !slot.getValidTo().isBefore(day)))
				.count()).sum();
	}
}
