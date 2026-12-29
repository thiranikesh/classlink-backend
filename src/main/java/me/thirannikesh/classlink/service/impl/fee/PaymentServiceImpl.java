package me.thirannikesh.classlink.service.impl.fee;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.Money;
import me.thirannikesh.classlink.dto.request.fee.PaymentRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.fee.PaymentResponse;
import me.thirannikesh.classlink.dto.response.fee.ReceiptResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.fee.FeeRecord;
import me.thirannikesh.classlink.entity.fee.Payment;
import me.thirannikesh.classlink.entity.fee.PaymentMethod;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository.FeeRow;
import me.thirannikesh.classlink.repository.fee.PaymentRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.fee.PaymentService;
import me.thirannikesh.classlink.service.impl.student.OwnStudents;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Every change locks the institute first, so two people cannot take the same balance or receipt number. */
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

	private final PaymentRepository payments;
	private final FeeRecordRepository fees;
	private final StudentRepository students;
	private final UserAccountRepository users;
	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final OwnStudents ownStudents;
	private final AuditService audit;
	private final SmsService sms;
	private final Clock clock;

	@Override
	@Transactional
	public ReceiptResponse record(CurrentUser user, PaymentRequest request) {
		Institute institute = institutes.lockForChange(TenantContext.require()).orElseThrow();
		String reference = request.reference() == null || request.method() == PaymentMethod.CASH ? ""
				: request.reference().trim();
		Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
		request.items().forEach(item -> amounts.merge(item.feeRecordId(), item.amount(), BigDecimal::add));
		Optional<Payment> repeated = payments.findByIdempotencyKey(request.key());
		if (repeated.isPresent()) {
			if (!isSame(repeated.get(), request, reference, amounts)) {
				throw new ConflictException("PAYMENT_KEY_REUSED", "This form already recorded a different payment");
			}
			return toReceipt(repeated.get(), true);
		}
		Student student = students.findById(request.studentId()).orElseThrow(
				() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
		if (request.method() == PaymentMethod.BANK_TRANSFER && reference.isEmpty()) {
			throw new BusinessRuleException("REFERENCE_REQUIRED", "A bank transfer needs its reference number");
		}
		List<FeeRow> rows = fees.findRows(amounts.keySet(), LocalDates.today(clock));
		if (rows.size() != amounts.size() || rows.stream()
				.anyMatch(row -> !row.getFee().getEnrolment().getStudent().getId().equals(student.getId()))) {
			throw FeeServiceImpl.notFound();
		}
		if (rows.stream().anyMatch(
				row -> amounts.get(row.getFee().getId()).compareTo(FeeServiceImpl.balance(row)) > 0)) {
			throw new BusinessRuleException("PAYMENT_EXCEEDS_BALANCE", "This is more than the unpaid balance");
		}
		institutes.takeNextReceiptNo(institute.getId());
		Payment payment = new Payment(student, institutes.lastReceiptNo(institute.getId()), request.method(),
				request.method() == PaymentMethod.CASH ? null : reference, users.getReferenceById(user.id()),
				request.key());
		rows.forEach(row -> payment.add(row.getFee(), amounts.get(row.getFee().getId())));
		payments.saveAndFlush(payment);
		if (settings.findCurrent().map(InstituteSetting::isPaymentSmsEnabled).orElse(false)) {
			tellParents(payment, institute);
		}
		return toReceipt(payment, true);
	}

	/** Otherwise a payment changed after a lost answer would seem recorded, although it is not. */
	private static boolean isSame(Payment payment, PaymentRequest request, String reference,
			Map<Long, BigDecimal> amounts) {
		return payment.getStudent().getId().equals(request.studentId()) && payment.getMethod() == request.method()
				&& reference.equals(payment.getReference() == null ? "" : payment.getReference())
				&& payment.getItems().size() == amounts.size() && payment.getItems().stream().allMatch(item -> {
					BigDecimal amount = amounts.get(item.getFeeRecord().getId());
					return amount != null && amount.compareTo(item.getAmount()) == 0;
				});
	}

	/** Two parents who share a number get one message (SMS-4). */
	private void tellParents(Payment payment, Institute institute) {
		Student student = payment.getStudent();
		Set<String> numbers = new LinkedHashSet<>();
		for (StudentParent link : student.getParents()) {
			Parent parent = link.getParent();
			if (numbers.add(parent.getMobile())) {
				sms.queue(SmsEventType.PAYMENT_RECEIVED, "payment:" + payment.getId(), parent.getMobile(),
						parent.getUser() == null ? null : parent.getUser().getId(),
						parent.getUser() == null ? Language.EN : parent.getUser().getLanguage(),
						Map.of("institute", institute.getName(), "amount", Money.format(payment.getAmount()), "student",
								student.getFullName(), "receipt", receiptNo(payment)));
			}
		}
	}

	@Override
	@Transactional
	public ReceiptResponse voidPayment(CurrentUser user, long id, String reason) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		Payment payment = find(id);
		if (payment.getVoidedAt() != null) {
			throw new ConflictException("PAYMENT_ALREADY_VOID", "This payment is already void");
		}
		payment.markVoid(users.getReferenceById(user.id()), reason.trim(), clock.instant());
		Student student = payment.getStudent();
		audit.record(AuditAction.PAYMENT_VOIDED, "payment", id, null,
				Map.of("receipt", receiptNo(payment), "student", student.getStudentNo() + " " + student.getFullName(),
						"amount", Money.format(payment.getAmount())),
				reason.trim());
		return toReceipt(payment, true);
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<PaymentResponse> search(Long studentId, String search, Pageable pageable) {
		String text = search == null || search.isBlank() ? null : search.trim();
		Integer receiptNo = text != null && text.matches("\\d{1,9}") ? Integer.valueOf(text) : null;
		return PageResponse.of(payments.search(studentId, text, receiptNo, FeeServiceImpl.unsorted(pageable)),
				PaymentServiceImpl::toResponse);
	}

	@Override
	@Transactional(readOnly = true)
	public ReceiptResponse getReceipt(long id) {
		return toReceipt(find(id), true);
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<PaymentResponse> findOwn(CurrentUser user, Long studentId, Pageable pageable) {
		return search(ownStudents.find(user, studentId).getId(), null, pageable);
	}

	@Override
	@Transactional(readOnly = true)
	public ReceiptResponse getOwnReceipt(CurrentUser user, long id) {
		Payment payment = find(id);
		if (!ownStudents.findIds(user).contains(payment.getStudent().getId())) {
			throw notFound();
		}
		return toReceipt(payment, false);
	}

	private Payment find(long id) {
		return payments.findById(id).orElseThrow(PaymentServiceImpl::notFound);
	}

	private static ResourceNotFoundException notFound() {
		return new ResourceNotFoundException("PAYMENT_NOT_FOUND", "The payment was not found");
	}

	/** Written as on the receipt, for example 000042. */
	private static String receiptNo(Payment payment) {
		return "%06d".formatted(payment.getReceiptNo());
	}

	private static PaymentResponse toResponse(Payment payment) {
		return new PaymentResponse(payment.getId(), payment.getReceiptNo(), payment.getStudent().getStudentNo(),
				payment.getStudent().getFullName(), payment.getAmount(), payment.getMethod(),
				payment.getReceivedBy().getFullName(), payment.getCreatedAt(), payment.getVoidedAt() != null);
	}

	private ReceiptResponse toReceipt(Payment payment, boolean forStaff) {
		Institute institute = institutes.findById(TenantContext.require()).orElseThrow();
		List<ReceiptResponse.Item> items = payment.getItems().stream().map(item -> {
			FeeRecord fee = item.getFeeRecord();
			return new ReceiptResponse.Item(fee.getEnrolment().getTuitionClass().getName(),
					YearMonth.from(fee.getFeeMonth()), item.getAmount());
		}).toList();
		return new ReceiptResponse(toResponse(payment), payment.getReference(),
				forStaff ? payment.getVoidReason() : null, items, institute.getName(), institute.getAddress(),
				institute.getContactPhone(), institute.getReceiptFooter(), institute.getLogoPath() != null);
	}
}
