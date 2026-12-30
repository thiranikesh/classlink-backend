package me.thirannikesh.classlink.service.impl.notification;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.service.notification.SmsService;

/** Sends an SMS about a student to all linked parents. Two parents who share a number get one message (SMS-4). */
@Component
@RequiredArgsConstructor
public class ParentMessages {

	private final SmsService sms;

	/** Returns whether there was anyone to tell. */
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean queue(SmsEventType type, String eventKey, Student student,
			Function<Language, Map<String, String>> values) {
		Set<String> numbers = new LinkedHashSet<>();
		for (StudentParent link : student.getParents()) {
			Parent parent = link.getParent();
			if (numbers.add(parent.getMobile())) {
				Language language = parent.getUser() == null ? Language.EN : parent.getUser().getLanguage();
				sms.queue(type, eventKey, parent.getMobile(), parent.getUser() == null ? null : parent.getUser().getId(),
						language, values.apply(language));
			}
		}
		return !numbers.isEmpty();
	}
}
