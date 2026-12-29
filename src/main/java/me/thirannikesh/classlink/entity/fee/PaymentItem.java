package me.thirannikesh.classlink.entity.fee;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import me.thirannikesh.classlink.entity.TenantEntity;

/** The part of a payment that covers one month of one class. */
@Getter
@Entity
@Table(name = "payment_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentItem extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "payment_id", nullable = false, updatable = false)
	private Payment payment;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "fee_record_id", nullable = false, updatable = false)
	private FeeRecord feeRecord;

	@Column(nullable = false, updatable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	PaymentItem(Payment payment, FeeRecord feeRecord, BigDecimal amount) {
		this.payment = payment;
		this.feeRecord = feeRecord;
		this.amount = amount;
	}
}
