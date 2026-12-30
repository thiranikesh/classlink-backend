package me.thirannikesh.classlink.entity.institute;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

/** The values here are the defaults given to a new institute. */
@Getter
@Setter
@Entity
@Table(name = "institute_setting")
public class InstituteSetting extends TenantEntity {

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private JoinFeeRule joinFeeRule = JoinFeeRule.FULL_MONTH;

	@Column(nullable = false)
	private int dueDay = 10;

	@Column(nullable = false)
	private int lateAfterMin = 15;

	@Column(nullable = false)
	private int absentAfterMin = 30;

	@Column(nullable = false)
	private boolean showRank = false;

	@Column(nullable = false)
	private int attendanceAlertRate = 75;

	/** Off until the owner decides that students may use the AI. */
	@Column(nullable = false)
	private boolean studentAiEnabled = false;

	/** Five, not the 20 in the spec, because all institutes share the free AI allowance. */
	@Column(nullable = false)
	private int studentAiDailyLimit = 5;

	@Column(nullable = false)
	private boolean paymentSmsEnabled = false;

	/** Tells parents when the student arrives, and whether this month's fee is paid. */
	@Column(nullable = false)
	private boolean arrivalSmsEnabled = true;

	@Column(nullable = false)
	private boolean departureSmsEnabled = true;

	@Column(nullable = false)
	private boolean absenceSmsEnabled = true;

	@Column(nullable = false)
	private boolean latePaymentSmsEnabled = true;

	/** Keeps students out when a fee is still not paid this many days after its due date. */
	@Column(nullable = false)
	private boolean feeLockEnabled = false;

	@Column(nullable = false)
	private int feeLockDays = 7;

	/** Keeps students out after this many absences in a row. */
	@Column(nullable = false)
	private boolean absenceLockEnabled = false;

	@Column(nullable = false)
	private int absenceLockCount = 3;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
