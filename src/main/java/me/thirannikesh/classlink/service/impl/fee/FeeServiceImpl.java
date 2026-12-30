package me.thirannikesh.classlink.service.impl.fee;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.Money;
import me.thirannikesh.classlink.dto.request.fee.WaiverRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeSummaryResponse;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.fee.FeeRecord;
import me.thirannikesh.classlink.entity.fee.FeeStatus;
import me.thirannikesh.classlink.entity.fee.FeeWaiver;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository.FeeRow;
import me.thirannikesh.classlink.repository.fee.FeeWaiverRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.fee.FeeService;
import me.thirannikesh.classlink.service.impl.student.OwnStudents;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class FeeServiceImpl implements FeeService {

	private final FeeRecordRepository fees;
	private final FeeWaiverRepository waivers;
	private final UserAccountRepository users;
	private final InstituteRepository institutes;
	private final OwnStudents ownStudents;
	private final AuditService audit;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<FeeResponse> search(YearMonth month, Long classId, Long studentId, String search, boolean toPay,
			FeeStatus status, Pageable pageable) {
		return PageResponse.of(fees.search(month == null ? null : month.atDay(1), classId, studentId,
				search == null || search.isBlank() ? null : search.trim(), toPay, status == null ? null : status.name(),
				LocalDates.today(clock), unsorted(pageable)), FeeServiceImpl::toResponse);
	}

	@Override
	@Transactional(readOnly = true)
	public FeeSummaryResponse summary(YearMonth month, Long classId) {
		LocalDate first = month.atDay(1);
		BigDecimal billed = fees.sumBilled(first, classId);
		BigDecimal paid = fees.sumPaid(first, classId);
		BigDecimal waived = fees.sumWaived(first, classId);
		return new FeeSummaryResponse(billed, paid, waived, billed.subtract(paid).subtract(waived));
	}

	@Override
	@Transactional
	public FeeResponse waive(CurrentUser user, long id, WaiverRequest request) {
		// Payments wait too, so the same balance is never both paid and waived.
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		FeeRow row = findRow(id);
		if (request.balance().compareTo(balance(row)) != 0) {
			throw new ConflictException("FEE_BALANCE_CHANGED", "The unpaid balance has changed");
		}
		if (request.amount().compareTo(balance(row)) > 0) {
			throw new BusinessRuleException("WAIVER_EXCEEDS_BALANCE", "This is more than the unpaid balance");
		}
		FeeRecord fee = row.getFee();
		String reason = request.reason().trim();
		waivers.saveAndFlush(new FeeWaiver(fee, request.amount(), reason, users.getReferenceById(user.id())));
		Student student = fee.getEnrolment().getStudent();
		audit.record(AuditAction.FEE_WAIVED, "fee_record", id, null,
				Map.of("student", student.getStudentNo() + " " + student.getFullName(), "class",
						fee.getEnrolment().getTuitionClass().getName(), "month", YearMonth.from(fee.getFeeMonth()).toString(),
						"amount", Money.format(request.amount())),
				reason);
		return toResponse(findRow(id));
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<FeeResponse> findOwn(CurrentUser user, Long studentId, Pageable pageable) {
		return search(null, null, ownStudents.find(user, studentId).getId(), null, false, null, pageable);
	}

	private FeeRow findRow(long id) {
		return fees.findRows(List.of(id), LocalDates.today(clock)).stream().findFirst()
				.orElseThrow(FeeServiceImpl::notFound);
	}

	static ResourceNotFoundException notFound() {
		return new ResourceNotFoundException("FEE_NOT_FOUND", "The fee was not found");
	}

	public static BigDecimal balance(FeeRow row) {
		return row.getFee().getAmount().subtract(row.getPaid()).subtract(row.getWaived());
	}

	/** The order is part of the query, so a sort from the browser is ignored. */
	static Pageable unsorted(Pageable pageable) {
		return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
	}

	private static FeeResponse toResponse(FeeRow row) {
		FeeRecord fee = row.getFee();
		Student student = fee.getEnrolment().getStudent();
		TuitionClass tuitionClass = fee.getEnrolment().getTuitionClass();
		return new FeeResponse(fee.getId(), student.getId(), student.getStudentNo(), student.getFullName(),
				tuitionClass.getId(), tuitionClass.getName(), YearMonth.from(fee.getFeeMonth()), fee.getAmount(),
				row.getPaid(), row.getWaived(), balance(row), fee.getDueDate(), row.getStatus());
	}
}
