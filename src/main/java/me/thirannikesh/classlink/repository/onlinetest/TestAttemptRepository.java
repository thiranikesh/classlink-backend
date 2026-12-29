package me.thirannikesh.classlink.repository.onlinetest;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.onlinetest.TestAttempt;
import me.thirannikesh.classlink.entity.student.Student;

public interface TestAttemptRepository extends JpaRepository<TestAttempt, Long> {

	interface AttemptCount {

		Long getTestId();

		Long getStarted();

		Long getSubmitted();
	}

	@Query("""
			select a.test.id as testId, count(a) as started, count(a.submittedAt) as submitted from TestAttempt a
			where a.test.id in :testIds group by a.test.id""")
	List<AttemptCount> countByTests(Collection<Long> testIds);

	boolean existsByTest(OnlineTest test);

	List<TestAttempt> findByStudentAndTestIdIn(Student student, Collection<Long> testIds);

	Optional<TestAttempt> findByStudentAndTestId(Student student, Long testId);

	/** The attempt of a student, found by their login. Locked, so that no answer arrives in the middle of submitting. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from TestAttempt a where a.student.user.id = :userId and a.test.id = :testId")
	Optional<TestAttempt> findLocked(Long userId, Long testId);

	@Query("select distinct a from TestAttempt a join fetch a.student left join fetch a.answers where a.test = :test")
	List<TestAttempt> findWithAnswers(OnlineTest test);
}
