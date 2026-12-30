package me.thirannikesh.classlink.repository.chat;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.chat.Conversation;
import me.thirannikesh.classlink.entity.classes.Enrolment;
import me.thirannikesh.classlink.entity.student.StudentParent;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

	/** A parent and a class that one of their children attends. */
	interface Contact {

		StudentParent getLink();

		Enrolment getEnrolment();
	}

	/**
	 * Who may write to whom on this day. This is the only place with that rule. Null means any, so the caller must
	 * always give the login of the parent or the teacher.
	 */
	@Query("""
			select l as link, e as enrolment from StudentParent l join Enrolment e on e.student = l.student
			where l.student.status = me.thirannikesh.classlink.entity.student.StudentStatus.ACTIVE
			and l.parent.user.status = me.thirannikesh.classlink.entity.account.AccountStatus.ACTIVE
			and e.tuitionClass.teacher.status = me.thirannikesh.classlink.entity.account.AccountStatus.ACTIVE
			and e.tuitionClass.teacher.role = me.thirannikesh.classlink.entity.account.Role.TEACHER
			and e.startDate <= :day and (e.endDate is null or e.endDate > :day)
			and (:parentUserId is null or l.parent.user.id = :parentUserId)
			and (:teacherId is null or e.tuitionClass.teacher.id = :teacherId)
			and (:parentId is null or l.parent.id = :parentId)
			and (:studentId is null or l.student.id = :studentId)
			and (:classId is null or e.tuitionClass.id = :classId)
			order by l.student.fullName, l.student.id, e.tuitionClass.name, e.id, l.parent.fullName, l.id""")
	List<Contact> findContacts(Long parentUserId, Long teacherId, Long parentId, Long studentId, Long classId,
			LocalDate day);

	List<Conversation> findByStudentIdIn(Collection<Long> studentIds);

	Optional<Conversation> findByParentIdAndStudentIdAndTuitionClassIdAndTeacherId(Long parentId, Long studentId,
			Long classId, Long teacherId);

	/** Newest first. Null for both people means all, which only the owner may see. */
	@Query(value = """
			select c from Conversation c join fetch c.tuitionClass join fetch c.student join fetch c.parent p
			join fetch c.teacher
			where (:parentUserId is null or p.user.id = :parentUserId) and (:teacherId is null or c.teacher.id = :teacherId)
			and (:search is null or p.fullName like concat('%', :search, '%')
				or c.student.fullName like concat('%', :search, '%') or c.student.studentNo like concat('%', :search, '%')
				or c.teacher.fullName like concat('%', :search, '%') or c.tuitionClass.name like concat('%', :search, '%'))
			order by c.lastMessageAt desc, c.id desc""", countQuery = """
			select count(c) from Conversation c
			where (:parentUserId is null or c.parent.user.id = :parentUserId)
			and (:teacherId is null or c.teacher.id = :teacherId)
			and (:search is null or c.parent.fullName like concat('%', :search, '%')
				or c.student.fullName like concat('%', :search, '%') or c.student.studentNo like concat('%', :search, '%')
				or c.teacher.fullName like concat('%', :search, '%') or c.tuitionClass.name like concat('%', :search, '%'))""")
	Page<Conversation> search(Long parentUserId, Long teacherId, String search, Pageable pageable);

	/** Used for sending, so the messages of a conversation get their IDs in the order in which they appear. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Conversation c where c.id = :id")
	Optional<Conversation> findLocked(Long id);

	@Modifying
	@Query("update Conversation c set c.parentReadId = :messageId where c.id = :id and c.parentReadId < :messageId")
	void markReadByParent(Long id, long messageId);

	@Modifying
	@Query("update Conversation c set c.teacherReadId = :messageId where c.id = :id and c.teacherReadId < :messageId")
	void markReadByTeacher(Long id, long messageId);
}
