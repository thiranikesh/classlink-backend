package me.thirannikesh.classlink.service.impl.classes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.classes.ClassNoticeService;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.service.notification.SmsText;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ClassNoticeServiceImpl implements ClassNoticeService {

	private final EnrolmentRepository enrolments;
	private final InstituteRepository institutes;
	private final SmsService sms;

	private record Message(Student student, String mobile, UserAccount user) {

		Language language() {
			return user == null ? Language.EN : user.getLanguage();
		}
	}

	@Override
	public void send(TuitionClass tuitionClass, LocalDate first, LocalDate last, Notice notice, String eventKey) {
		List<Message> messages = findMessages(tuitionClass, first, last);
		if (messages.isEmpty()) {
			return;
		}
		String institute = instituteName();
		for (Message message : messages) {
			sms.queue(notice.type(), eventKey + ":" + message.student().getId(), message.mobile(),
					message.user() == null ? null : message.user().getId(), message.language(),
					values(notice, institute, tuitionClass, message.student(), message.language()));
		}
	}

	@Override
	public NoticeResponse preview(TuitionClass tuitionClass, LocalDate first, LocalDate last, Notice notice,
			Language language) {
		List<Message> messages = findMessages(tuitionClass, first, last);
		if (messages.isEmpty()) {
			return new NoticeResponse(0, 0, null);
		}
		String institute = instituteName();
		int parts = messages.stream().mapToInt(message -> SmsText.parts(
				text(notice, institute, tuitionClass, message.student(), message.language()))).sum();
		return new NoticeResponse(messages.size(), parts,
				text(notice, institute, tuitionClass, messages.get(0).student(), language));
	}

	/** A number shared by a student and a parent appears once for that student (SMS-4). */
	private List<Message> findMessages(TuitionClass tuitionClass, LocalDate first, LocalDate last) {
		List<Message> messages = new ArrayList<>();
		for (Student student : enrolments.findStudents(tuitionClass, first, last)) {
			Map<String, Message> byNumber = new LinkedHashMap<>();
			for (StudentParent link : student.getParents()) {
				String mobile = link.getParent().getMobile();
				byNumber.putIfAbsent(mobile, new Message(student, mobile, link.getParent().getUser()));
			}
			if (student.getMobile() != null) {
				byNumber.putIfAbsent(student.getMobile(), new Message(student, student.getMobile(), student.getUser()));
			}
			messages.addAll(byNumber.values());
		}
		return messages;
	}

	private static String text(Notice notice, String institute, TuitionClass tuitionClass, Student student,
			Language language) {
		return SmsText.fill(notice.type().defaultText(language),
				values(notice, institute, tuitionClass, student, language));
	}

	private static Map<String, String> values(Notice notice, String institute, TuitionClass tuitionClass,
			Student student, Language language) {
		Map<String, String> values = new HashMap<>(notice.values().apply(language));
		values.put("institute", institute);
		values.put("class", tuitionClass.getName());
		values.put("student", student.getFullName());
		return values;
	}

	private String instituteName() {
		return institutes.findById(TenantContext.require()).orElseThrow().getName();
	}
}
