package me.thirannikesh.classlink.entity.chat;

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

/** Never changed or deleted, so there is always a true record. */
@Getter
@Entity
@Table(name = "chat_message")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "conversation_id", nullable = false, updatable = false)
	private Conversation conversation;

	/** The login of the parent or the teacher. */
	@Column(nullable = false, updatable = false)
	private long senderId;

	@Column(nullable = false, updatable = false)
	private String text;

	public ChatMessage(Conversation conversation, long senderId, String text) {
		this.conversation = conversation;
		this.senderId = senderId;
		this.text = text;
	}
}
