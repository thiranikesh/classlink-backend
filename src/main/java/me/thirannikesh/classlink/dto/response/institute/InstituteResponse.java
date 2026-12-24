package me.thirannikesh.classlink.dto.response.institute;

import java.time.Instant;

import me.thirannikesh.classlink.entity.institute.InstituteStatus;

/** What a platform admin may see. The owner's details are filled in only when one institute is opened. */
public record InstituteResponse(long id, String code, String name, String address, String contactPhone,
		InstituteStatus status, String rejectionReason, int smsLimit, int aiLimit, Instant appliedAt,
		String ownerName, String ownerMobile, String ownerEmail) {
}
