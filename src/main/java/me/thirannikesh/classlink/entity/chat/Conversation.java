package me.thirannikesh.classlink.entity.chat;

import java.time.Instant;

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
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;

/** One parent and one teacher, about one student in one class. A new teacher of the class starts a new one. */
@Getter
@Entity
@Table(name = "conversation")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Conversation extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "parent_id", nullable = false, updatable = false)
	private Parent parent;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "teacher_id", nullable = false, updatable = false)
	private UserAccount teacher;

	@Column(nullable = false)
	private Instant lastMessageAt;

	/** Not a relation, because the message already points here. */
	@Column(nullable = false)
	private long lastMessageId;

	/** The last message the parent has seen, or 0. Changed only by a query, so sending cannot put an old value back. */
	@Column(nullable = false, insertable = false, updatable = false)
	private long parentReadId;

	@Column(nullable = false, insertable = false, updatable = false)
	private long teacherReadId;

	public Conversation(TuitionClass tuitionClass, Student student, Parent parent, Instant startedAt) {
		this.tuitionClass = tuitionClass;
		this.student = student;
		this.parent = parent;
		this.teacher = tuitionClass.getTeacher();
		this.lastMessageAt = startedAt;
	}

	public void setLastMessage(long id, Instant sentAt) {
		this.lastMessageId = id;
		this.lastMessageAt = sentAt;
	}
}
