package me.thirannikesh.classlink.repository.institute;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.institute.InstituteSetting;

public interface InstituteSettingRepository extends JpaRepository<InstituteSetting, Long> {

	/** Each institute has one row, and Hibernate limits the query to the current institute. */
	@Query("select s from InstituteSetting s")
	Optional<InstituteSetting> findCurrent();
}
