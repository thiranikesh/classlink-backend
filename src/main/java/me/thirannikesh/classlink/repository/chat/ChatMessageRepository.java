package me.thirannikesh.classlink.repository.chat;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.chat.ChatMessage;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

	interface UnreadCount {

		Long getConversationId();

		Long getUnread();
	}

	/** Newest first. Give a message to see only older ones. */
	@Query("""
			select m from ChatMessage m where m.conversation.id = :conversationId and (:before is null or m.id < :before)
			order by m.id desc""")
	List<ChatMessage> findOlder(Long conversationId, Long before, Limit limit);

	@Query("select coalesce(max(m.id), 0) from ChatMessage m where m.conversation.id = :conversationId and m.id <= :messageId")
	long findLastUpTo(Long conversationId, long messageId);

	@Query("""
			select c.id as conversationId, count(m) as unread from ChatMessage m join m.conversation c
			where c.id in :conversationIds and m.senderId <> :userId
			and (c.teacher.id = :userId and m.id > c.teacherReadId
				or c.parent.user.id = :userId and m.id > c.parentReadId)
			group by c.id""")
	List<UnreadCount> countUnread(Collection<Long> conversationIds, long userId);

	/** Runs often for everyone, so each role has its own query that can use an index. */
	@Query("""
			select count(m) from ChatMessage m join m.conversation c
			where c.teacher.id = :userId and c.lastMessageId > c.teacherReadId and m.id > c.teacherReadId
			and m.senderId <> :userId""")
	long countUnreadByTeacher(long userId);

	@Query("""
			select count(m) from ChatMessage m join m.conversation c
			where c.parent.user.id = :userId and c.lastMessageId > c.parentReadId and m.id > c.parentReadId
			and m.senderId <> :userId""")
	long countUnreadByParent(long userId);
}
