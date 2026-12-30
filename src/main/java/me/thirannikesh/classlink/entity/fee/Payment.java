package me.thirannikesh.classlink.entity.fee;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.student.Student;

/** Never edited or deleted, only voided. A voided payment keeps its receipt number (FEE-11). */
@Getter
@Entity
@Table(name = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@Column(nullable = false, updatable = false)
	private int receiptNo;

	@Column(nullable = false, updatable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, columnDefinition = "varchar(20)")
	private PaymentMethod method;

	/** Of a bank transfer. */
	@Column(updatable = false)
	private String reference;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "received_by", nullable = false, updatable = false)
	private UserAccount receivedBy;

	/** Made by the browser for each payment form, so a repeated request does not pay twice. */
	@Column(nullable = false, updatable = false)
	private String idempotencyKey;

	private Instant voidedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "voided_by")
	private UserAccount voidedBy;

	private String voidReason;

	@OneToMany(mappedBy = "payment", cascade = CascadeType.PERSIST)
	@OrderBy("id")
	private List<PaymentItem> items = new ArrayList<>();

	public Payment(Student student, int receiptNo, PaymentMethod method, String reference, UserAccount receivedBy,
			String idempotencyKey) {
		this.student = student;
		this.receiptNo = receiptNo;
		this.method = method;
		this.reference = reference;
		this.receivedBy = receivedBy;
		this.idempotencyKey = idempotencyKey;
		this.amount = BigDecimal.ZERO;
	}

	/** Only before the payment is saved. */
	public void add(FeeRecord feeRecord, BigDecimal paid) {
		items.add(new PaymentItem(this, feeRecord, paid));
		amount = amount.add(paid);
	}

	public void markVoid(UserAccount user, String reason, Instant now) {
		this.voidedBy = user;
		this.voidReason = reason;
		this.voidedAt = now;
	}
}
