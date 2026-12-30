package me.thirannikesh.classlink.entity.fee;

import java.math.BigDecimal;
import java.time.LocalDate;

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
import me.thirannikesh.classlink.entity.classes.Enrolment;

/** What one enrolment costs for one month. The amount never changes afterwards, even when the class fee does (FEE-4). */
@Getter
@Entity
@Table(name = "fee_record")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeeRecord extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "enrolment_id", nullable = false, updatable = false)
	private Enrolment enrolment;

	/** The first day of the month. */
	@Column(nullable = false, updatable = false)
	private LocalDate feeMonth;

	@Column(nullable = false, updatable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, updatable = false)
	private LocalDate dueDate;

	/** How often parents were told that this fee is late. */
	@Column(nullable = false)
	private int reminders;

	private LocalDate remindedOn;

	public FeeRecord(Enrolment enrolment, LocalDate feeMonth, BigDecimal amount, LocalDate dueDate) {
		this.enrolment = enrolment;
		this.feeMonth = feeMonth;
		this.amount = amount;
		this.dueDate = dueDate;
	}

	public void remind(LocalDate day) {
		reminders++;
		remindedOn = day;
	}
}
