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
import me.thirannikesh.classlink.entity.account.UserAccount;

/** A part of a fee that the student does not have to pay (FEE-12). */
@Getter
@Entity
@Table(name = "fee_waiver")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeeWaiver extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "fee_record_id", nullable = false, updatable = false)
	private FeeRecord feeRecord;

	@Column(nullable = false, updatable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, updatable = false)
	private String reason;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "waived_by", nullable = false, updatable = false)
	private UserAccount waivedBy;

	public FeeWaiver(FeeRecord feeRecord, BigDecimal amount, String reason, UserAccount waivedBy) {
		this.feeRecord = feeRecord;
		this.amount = amount;
		this.reason = reason;
		this.waivedBy = waivedBy;
	}
}
