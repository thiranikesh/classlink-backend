package me.thirannikesh.classlink.repository.fee;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.fee.FeeWaiver;

public interface FeeWaiverRepository extends JpaRepository<FeeWaiver, Long> {
}
