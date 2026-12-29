package me.thirannikesh.classlink.repository.classes;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.classes.Material;

public interface MaterialRepository extends JpaRepository<Material, Long> {

	Page<Material> findByTuitionClassIdOrderByCreatedAtDescIdDesc(Long classId, Pageable pageable);
}
