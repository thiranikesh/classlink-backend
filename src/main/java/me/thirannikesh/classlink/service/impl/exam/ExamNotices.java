package me.thirannikesh.classlink.service.impl.exam;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.service.notification.SmsText;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Tells parents their own child's marks by SMS. Two parents who share a number get one message (SMS-4). */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ExamNotices {

	private final InstituteRepository institutes;
	private final GradeBoundaryRepository grades;
	private final SmsService sms;
	private final InstituteAddresses addresses;

	private record Message(ExamMark mark, Parent parent) {

		Language language() {
			return parent.getUser() == null ? Language.EN : parent.getUser().getLanguage();
		}
	}

	public void sendPublished(List<ExamMark> marks) {
		Institute institute = institute();
		List<GradeBoundary> boundaries = grades.findAllByOrderByMinPercentageDesc();
		for (Message message : findMessages(marks)) {
			queue(SmsEventType.MARKS_PUBLISHED, "published", message, institute, boundaries);
		}
	}

	/**
	 * A message that is still waiting, for example until the morning, is changed to the new marks, so
	 * that nobody is told marks that are already known to be wrong. Others are told only when asked.
	 */
	public void sendCorrected(ExamMark mark, long version, boolean tellOthers) {
		Institute institute = institute();
		List<GradeBoundary> boundaries = grades.findAllByOrderByMinPercentageDesc();
		for (Message message : findMessages(List.of(mark))) {
			boolean waiting = sms.changeWaiting(eventKey(mark), message.parent().getMobile(),
					language -> values(message, institute, boundaries, language));
			if (tellOthers && !waiting) {
				queue(SmsEventType.MARKS_CORRECTED, "corrected:" + version, message, institute, boundaries);
			}
		}
	}

	private void queue(SmsEventType type, String event, Message message, Institute institute,
			List<GradeBoundary> boundaries) {
		Parent parent = message.parent();
		sms.queue(type, eventKey(message.mark()) + event, parent.getMobile(),
				parent.getUser() == null ? null : parent.getUser().getId(), message.language(),
				values(message, institute, boundaries, message.language()));
	}

	/** Every message about one student's marks in one exam starts with this. */
	private static String eventKey(ExamMark mark) {
		return "marks:" + mark.getExam().getId() + ":" + mark.getStudent().getId() + ":";
	}

	/** The example is in the given language. */
	public NoticeResponse previewPublished(List<ExamMark> marks, Language language) {
		SmsEventType type = SmsEventType.MARKS_PUBLISHED;
		List<Message> messages = findMessages(marks);
		if (messages.isEmpty()) {
			return new NoticeResponse(0, 0, null);
		}
		Institute institute = institute();
		List<GradeBoundary> boundaries = grades.findAllByOrderByMinPercentageDesc();
		int parts = messages.stream().mapToInt(message -> SmsText.parts(SmsText.fill(
				type.defaultText(message.language()),
				values(message, institute, boundaries, message.language())))).sum();
		return new NoticeResponse(messages.size(), parts, SmsText.fill(type.defaultText(language),
				values(messages.get(0), institute, boundaries, language)));
	}

	private static List<Message> findMessages(List<ExamMark> marks) {
		List<Message> messages = new ArrayList<>();
		for (ExamMark mark : marks) {
			Map<String, Message> byNumber = new LinkedHashMap<>();
			for (StudentParent link : mark.getStudent().getParents()) {
				byNumber.putIfAbsent(link.getParent().getMobile(), new Message(mark, link.getParent()));
			}
			messages.addAll(byNumber.values());
		}
		return messages;
	}

	private Map<String, String> values(Message message, Institute institute, List<GradeBoundary> boundaries,
			Language language) {
		ExamMark mark = message.mark();
		Exam exam = mark.getExam();
		String result;
		if (mark.isAbsent()) {
			result = language == Language.SI ? "පැමිණ නැත" : "Absent";
		} else {
			String grade = ExamFigures.grade(mark.getMarks(), exam.getTotalMarks(), boundaries);
			result = mark.getMarks().stripTrailingZeros().toPlainString() + "/" + exam.getTotalMarks()
					+ (grade == null ? "" : " (" + grade + ")");
		}
		// A parent without a login could not use the link.
		String login = message.parent().getUser() == null ? ""
				: (language == Language.SI ? " පිවිසෙන්න: " : " Log in: ") + addresses.of(institute.getCode(), "/login");
		return Map.of("institute", institute.getName(), "student", mark.getStudent().getFullName(), "exam", exam.getTitle(),
				"class", exam.getTuitionClass().getName(), "result", result, "login", login);
	}

	private Institute institute() {
		return institutes.findById(TenantContext.require()).orElseThrow();
	}
}
