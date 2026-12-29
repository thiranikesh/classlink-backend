package me.thirannikesh.classlink.service.impl.chat;

import java.time.Clock;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.chat.ConversationRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.chat.ContactResponse;
import me.thirannikesh.classlink.dto.response.chat.ConversationResponse;
import me.thirannikesh.classlink.dto.response.chat.MessagesResponse;
import me.thirannikesh.classlink.dto.response.chat.MessagesResponse.Message;
import me.thirannikesh.classlink.dto.response.chat.SentResponse;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.chat.ChatMessage;
import me.thirannikesh.classlink.entity.chat.Conversation;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.chat.ChatMessageRepository;
import me.thirannikesh.classlink.repository.chat.ConversationRepository;
import me.thirannikesh.classlink.repository.chat.ConversationRepository.Contact;
import me.thirannikesh.classlink.repository.student.ParentRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.chat.ConversationService;

@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

	private static final int SHOWN = 50;

	private final ConversationRepository conversations;
	private final ChatMessageRepository messages;
	private final ParentRepository parents;
	private final StudentRepository students;
	private final MessageLimiter limiter;
	private final AuditService audit;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<ContactResponse> findContacts(CurrentUser user, Long classId, Long studentId) {
		if (user.role() == Role.TEACHER && (classId == null || studentId == null)) {
			return List.of();
		}
		List<Contact> found = contacts(user, null, studentId, classId);
		List<Conversation> started = found.isEmpty() ? List.of() : conversations.findByStudentIdIn(
				found.stream().map(contact -> contact.getLink().getStudent().getId()).collect(Collectors.toSet()));
		return found.stream().map(contact -> toContact(contact, started)).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<ConversationResponse> find(CurrentUser user, String search, Pageable pageable) {
		boolean isOwner = user.role() == Role.OWNER;
		Page<Conversation> found = conversations.search(user.role() == Role.PARENT ? user.id() : null,
				user.role() == Role.TEACHER ? user.id() : null, search == null || search.isBlank() ? null : search.trim(),
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
		List<Long> ids = found.stream().map(Conversation::getId).toList();
		Map<Long, ChatMessage> last = isOwner || ids.isEmpty() ? Map.of() : messages.findAllById(found.stream().map(Conversation::getLastMessageId).toList()).stream()
				.collect(Collectors.toMap(message -> message.getConversation().getId(), Function.identity()));
		Map<Long, Long> unread = isOwner || ids.isEmpty() ? Map.of() : messages.countUnread(ids, user.id()).stream()
				.collect(Collectors.toMap(ChatMessageRepository.UnreadCount::getConversationId,
						ChatMessageRepository.UnreadCount::getUnread));
		return PageResponse.of(found, conversation -> toResponse(conversation, last.get(conversation.getId()),
				unread.getOrDefault(conversation.getId(), 0L)));
	}

	@Override
	@Transactional(readOnly = true)
	public long countUnread(CurrentUser user) {
		return user.role() == Role.TEACHER ? messages.countUnreadByTeacher(user.id())
				: messages.countUnreadByParent(user.id());
	}

	@Override
	@Transactional
	public SentResponse start(CurrentUser user, ConversationRequest request) {
		limiter.count(user.id());
		// The lock comes first, so that two first messages at the same moment do not both start a conversation. The
		// student is locked before the parent is used, in the same order as when the office edits a student.
		students.findLocked(request.studentId()).orElseThrow(ConversationServiceImpl::contactNotFound);
		Parent parent = (user.role() == Role.PARENT ? parents.findByUserId(user.id())
				: Optional.ofNullable(request.parentId()).flatMap(parents::findById))
				.orElseThrow(ConversationServiceImpl::contactNotFound);
		Contact contact = contacts(user, parent.getId(), request.studentId(), request.classId()).stream().findFirst()
				.orElseThrow(ConversationServiceImpl::contactNotFound);
		TuitionClass tuitionClass = contact.getEnrolment().getTuitionClass();
		Conversation conversation = conversations
				.findByParentIdAndStudentIdAndTuitionClassIdAndTeacherId(parent.getId(), request.studentId(),
						request.classId(), tuitionClass.getTeacher().getId())
				.orElseGet(() -> conversations.saveAndFlush(
						new Conversation(tuitionClass, contact.getLink().getStudent(), parent, clock.instant())));
		return add(user, conversations.findLocked(conversation.getId()).orElseThrow(), request.text());
	}

	@Override
	@Transactional
	public SentResponse send(CurrentUser user, long id, String text) {
		limiter.count(user.id());
		Conversation conversation = own(user, conversations.findLocked(id));
		if (!canWrite(user, conversation)) {
			throw new ConflictException("CONVERSATION_CLOSED", "The student is no longer in a class of this teacher");
		}
		return add(user, conversation, text);
	}

	@Override
	@Transactional
	public MessagesResponse read(CurrentUser user, long id, Long before) {
		Conversation conversation;
		if (user.role() == Role.OWNER) {
			conversation = conversations.findById(id).orElseThrow(ConversationServiceImpl::notFound);
			audit.record(AuditAction.CONVERSATION_READ, "conversation", id, null, auditValues(conversation), null);
		} else {
			conversation = own(user, conversations.findById(id));
		}
		List<ChatMessage> found = messages.findOlder(id, before, Limit.of(SHOWN + 1));
		long teacherId = conversation.getTeacher().getId();
		List<Message> shown = found.stream().limit(SHOWN).map(message -> new Message(message.getId(),
				message.getSenderId() == teacherId, message.getText(), message.getCreatedAt()))
				.sorted(Comparator.comparing(Message::id)).toList();
		Student student = conversation.getStudent();
		return new MessagesResponse(id, conversation.getTuitionClass().getId(), conversation.getTuitionClass().getName(),
				student.getId(), student.getFullName(), conversation.getParent().getFullName(),
				conversation.getTeacher().getFullName(), user.role() != Role.OWNER && canWrite(user, conversation),
				conversation.getParentReadId(), conversation.getTeacherReadId(), found.size() > SHOWN, shown);
	}

	@Override
	@Transactional
	public void markRead(CurrentUser user, long id, long messageId) {
		own(user, conversations.findById(id));
		// A message of another conversation, or one that does not exist yet, must not be used.
		long last = messages.findLastUpTo(id, messageId);
		if (user.role() == Role.TEACHER) {
			conversations.markReadByTeacher(id, last);
		} else {
			conversations.markReadByParent(id, last);
		}
	}

	private SentResponse add(CurrentUser user, Conversation conversation, String text) {
		ChatMessage message = messages.saveAndFlush(new ChatMessage(conversation, user.id(), text.trim()));
		conversation.setLastMessage(message.getId(), clock.instant());
		return new SentResponse(conversation.getId(), message.getId());
	}

	/** Always limited to the user, who is a parent or a teacher. */
	private List<Contact> contacts(CurrentUser user, Long parentId, Long studentId, Long classId) {
		boolean isTeacher = user.role() == Role.TEACHER;
		return conversations.findContacts(isTeacher ? null : user.id(), isTeacher ? user.id() : null, parentId, studentId,
				classId, LocalDates.today(clock));
	}

	/** False when the student left the class, or the class has another teacher now. */
	private boolean canWrite(CurrentUser user, Conversation conversation) {
		return contacts(user, conversation.getParent().getId(), conversation.getStudent().getId(),
				conversation.getTuitionClass().getId()).stream()
				.anyMatch(contact -> Objects.equals(contact.getEnrolment().getTuitionClass().getTeacher().getId(),
						conversation.getTeacher().getId()));
	}

	private static Conversation own(CurrentUser user, Optional<Conversation> found) {
		return found.filter(conversation -> switch (user.role()) {
			case TEACHER -> conversation.getTeacher().getId() == user.id();
			case PARENT -> conversation.getParent().getUser().getId() == user.id();
			default -> false;
		}).orElseThrow(ConversationServiceImpl::notFound);
	}

	private static ContactResponse toContact(Contact contact, List<Conversation> started) {
		Parent parent = contact.getLink().getParent();
		Student student = contact.getLink().getStudent();
		TuitionClass tuitionClass = contact.getEnrolment().getTuitionClass();
		Long conversationId = started.stream()
				.filter(conversation -> Objects.equals(conversation.getParent().getId(), parent.getId())
						&& Objects.equals(conversation.getStudent().getId(), student.getId())
						&& Objects.equals(conversation.getTuitionClass().getId(), tuitionClass.getId())
						&& Objects.equals(conversation.getTeacher().getId(), tuitionClass.getTeacher().getId()))
				.map(Conversation::getId).findFirst().orElse(null);
		return new ContactResponse(tuitionClass.getId(), tuitionClass.getName(), student.getId(), student.getFullName(),
				parent.getId(), parent.getFullName(), contact.getLink().getRelationship(),
				parent.getUser().getPasswordHash() != null, tuitionClass.getTeacher().getFullName(), conversationId);
	}

	private static ConversationResponse toResponse(Conversation conversation, ChatMessage last, long unread) {
		return new ConversationResponse(conversation.getId(), conversation.getTuitionClass().getName(),
				conversation.getStudent().getFullName(), conversation.getParent().getFullName(),
				conversation.getTeacher().getFullName(), last == null ? null : last.getText(),
				last != null && last.getSenderId() == conversation.getTeacher().getId(), conversation.getLastMessageAt(),
				unread);
	}

	private static Map<String, Object> auditValues(Conversation conversation) {
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("parent", conversation.getParent().getFullName());
		values.put("teacher", conversation.getTeacher().getFullName());
		values.put("student", conversation.getStudent().getStudentNo() + " " + conversation.getStudent().getFullName());
		values.put("class", conversation.getTuitionClass().getName());
		return values;
	}

	private static ResourceNotFoundException notFound() {
		return new ResourceNotFoundException("CONVERSATION_NOT_FOUND", "The conversation was not found");
	}

	private static ResourceNotFoundException contactNotFound() {
		return new ResourceNotFoundException("CONTACT_NOT_FOUND", "You cannot write to this person");
	}
}
