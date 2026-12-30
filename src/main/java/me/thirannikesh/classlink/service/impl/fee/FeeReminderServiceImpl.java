package me.thirannikesh.classlink.service.impl.fee;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.Money;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository.FeeRow;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.service.fee.FeeReminderService;
import me.thirannikesh.classlink.service.impl.notification.ParentMessages;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class FeeReminderServiceImpl implements FeeReminderService {

	private static final Logger log = LoggerFactory.getLogger(FeeReminderServiceImpl.class);
	/** Students in one transaction, so the office never waits long for the lock. */
	private static final int AT_ONCE = 50;
	private static final int DAYS_BETWEEN = 7;
	private static final int MOST = 3;

	private final FeeRecordRepository fees;
	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final ParentMessages parents;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	public void remindParents() {
		for (Long instituteId : institutes.findIdsByStatus(InstituteStatus.ACTIVE)) {
			try {
				TenantContext.runAs(instituteId, () -> {
					boolean more = true;
					while (more) {
						more = Boolean.TRUE.equals(transaction.execute(
								status -> remindSome(institutes.lockForChange(instituteId).orElseThrow())));
					}
				});
			} catch (RuntimeException ex) {
				log.error("Telling parents about late fees failed for institute {}", instituteId, ex);
			}
		}
	}

	/** Returns whether there may be more students. */
	private boolean remindSome(Institute institute) {
		if (!settings.findCurrent().orElseGet(InstituteSetting::new).isLatePaymentSmsEnabled()) {
			return false;
		}
		LocalDate today = LocalDates.today(clock);
		List<Student> late = fees.findToRemind(today, today.minusDays(DAYS_BETWEEN), MOST, Limit.of(AT_ONCE));
		late.forEach(student -> remind(student, institute, today));
		return late.size() == AT_ONCE;
	}

	private void remind(Student student, Institute institute, LocalDate today) {
		List<FeeRow> overdue = fees.findOverdue(student.getId(), today);
		BigDecimal total = overdue.stream().map(FeeServiceImpl::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
		String classes = overdue.stream().map(row -> row.getFee().getEnrolment().getTuitionClass().getName()).distinct()
				.collect(Collectors.joining(", "));
		parents.queue(SmsEventType.PAYMENT_LATE, "PAYMENT_LATE:" + student.getId() + ":" + today, student,
				language -> Map.of("institute", institute.getName(), "student", student.getFullName(), "amount",
						Money.format(total), "classes", classes, "phone", PhoneNumbers.local(institute.getContactPhone())));
		overdue.forEach(row -> row.getFee().remind(today));
	}
}
