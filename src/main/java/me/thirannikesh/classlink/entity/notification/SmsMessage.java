package me.thirannikesh.classlink.entity.notification;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.account.Language;

@Getter
@Setter
@Entity
@Table(name = "sms_message")
public class SmsMessage extends TenantEntity {

	/** Identifies the event, so the same person is never told twice (SMS-5). */
	@Column(nullable = false)
	private String eventKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(40)")
	private SmsEventType eventType;

	@Column(nullable = false)
	private String recipient;

	private Long userId;

	/** Erased after sending when it holds a one-time code (SMS-8). */
	private String text;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(5)")
	private Language language;

	@Column(nullable = false)
	private int parts;

	@Column(nullable = false)
	private int priority;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private SmsStatus status = SmsStatus.QUEUED;

	@Column(nullable = false)
	private int attempts;

	@Column(nullable = false)
	private Instant nextAttemptAt;

	private String providerRef;

	private String failureReason;

	private Instant sentAt;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;
}
