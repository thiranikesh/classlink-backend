package me.thirannikesh.classlink.service.impl.student;

import java.time.Clock;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentCard;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.repository.student.StudentCardRepository;
import me.thirannikesh.classlink.service.audit.AuditService;

/** Links cards to students. The caller has locked the institute. */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class StudentCards {

	private final StudentCardRepository cards;
	private final AuditService audit;
	private final Clock clock;

	/** Readers write the same card in different ways, such as 04:a3:2b:19 and 04A32B19. */
	public static String normalise(String number) {
		return number.replaceAll("[\\s:]", "").toUpperCase(Locale.ROOT);
	}

	/** The number of the working card of each student who has one. */
	public Map<Long, String> findNumbers(Collection<Long> studentIds) {
		return cards.findByStudentIdInAndRevokedAtIsNull(studentIds).stream()
				.collect(Collectors.toMap(card -> card.getStudent().getId(), StudentCard::getToken));
	}

	public Optional<Student> findStudent(String number) {
		return cards.findByTokenAndRevokedAtIsNull(normalise(number)).map(StudentCard::getStudent);
	}

	/** An earlier card of the student stops working at once. */
	public void give(Student student, String number) {
		String token = normalise(number);
		Optional<StudentCard> holder = cards.findByTokenAndRevokedAtIsNull(token);
		if (holder.isPresent()) {
			if (holder.get().getStudent().getId().equals(student.getId())) {
				return;
			}
			throw new ConflictException("CARD_IN_USE", "Another student already uses this card");
		}
		revoke(student).ifPresent(old -> record(AuditAction.CARD_REPLACED, student, old, token));
		cards.saveAndFlush(new StudentCard(student, token));
	}

	public void remove(Student student) {
		revoke(student).ifPresent(old -> record(AuditAction.CARD_REMOVED, student, old, ""));
	}

	/** Gives the number that no longer works. */
	private Optional<String> revoke(Student student) {
		Optional<StudentCard> current = cards.findByStudentAndRevokedAtIsNull(student);
		current.ifPresent(card -> {
			card.setRevokedAt(clock.instant());
			cards.flush();
		});
		return current.map(StudentCard::getToken);
	}

	private void record(AuditAction action, Student student, String before, String after) {
		String name = student.getStudentNo() + " " + student.getFullName();
		audit.record(action, "student", student.getId(), Map.of("student", name, "card", ending(before)),
				Map.of("student", name, "card", ending(after)), null);
	}

	/** The full number would open the door for anyone who reads the change history. */
	private static String ending(String number) {
		return number.isEmpty() ? "" : "…" + number.substring(Math.max(0, number.length() - 4));
	}
}
