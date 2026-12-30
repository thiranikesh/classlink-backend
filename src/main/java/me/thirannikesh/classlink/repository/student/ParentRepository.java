package me.thirannikesh.classlink.repository.student;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.student.Parent;

public interface ParentRepository extends JpaRepository<Parent, Long> {

	Optional<Parent> findByMobile(String mobile);

	Optional<Parent> findByUserId(Long userId);
}
