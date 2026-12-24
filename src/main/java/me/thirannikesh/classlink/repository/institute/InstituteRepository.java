package me.thirannikesh.classlink.repository.institute;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;

public interface InstituteRepository extends JpaRepository<Institute, Long> {

	Optional<Institute> findByCode(String code);

	boolean existsByCode(String code);

	@Query("""
			select i from Institute i
			where (:status is null or i.status = :status)
			and (:search is null or i.name like concat('%', :search, '%') or i.code like concat('%', :search, '%'))""")
	Page<Institute> search(InstituteStatus status, String search, Pageable pageable);
}
