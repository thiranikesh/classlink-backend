package me.thirannikesh.classlink.repository.student;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentCard;

/** A card works while it is not revoked. */
public interface StudentCardRepository extends JpaRepository<StudentCard, Long> {

	Optional<StudentCard> findByTokenAndRevokedAtIsNull(String token);

	Optional<StudentCard> findByStudentAndRevokedAtIsNull(Student student);

	List<StudentCard> findByStudentIdInAndRevokedAtIsNull(Collection<Long> studentIds);
}
