package me.thirannikesh.classlink.repository.institute;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.institute.GradeBoundary;

public interface GradeBoundaryRepository extends JpaRepository<GradeBoundary, Long> {

	List<GradeBoundary> findAllByOrderByMinPercentageDesc();
}
