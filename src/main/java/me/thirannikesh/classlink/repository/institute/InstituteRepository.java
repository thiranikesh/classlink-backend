package me.thirannikesh.classlink.repository.institute;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.institute.Institute;

public interface InstituteRepository extends JpaRepository<Institute, Long> {

	Optional<Institute> findByCode(String code);

	boolean existsByCode(String code);
}
