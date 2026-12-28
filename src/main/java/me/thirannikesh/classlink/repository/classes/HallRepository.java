package me.thirannikesh.classlink.repository.classes;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.classes.Hall;

public interface HallRepository extends JpaRepository<Hall, Long> {

	boolean existsByName(String name);

	boolean existsByNameAndIdNot(String name, Long id);
}
