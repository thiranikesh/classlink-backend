package me.thirannikesh.classlink.repository.attendance;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.attendance.DoorPass;
import me.thirannikesh.classlink.entity.student.Student;

public interface DoorPassRepository extends JpaRepository<DoorPass, Long> {

	Optional<DoorPass> findFirstByStudentOrderByGivenAtDescIdDesc(Student student);
}
