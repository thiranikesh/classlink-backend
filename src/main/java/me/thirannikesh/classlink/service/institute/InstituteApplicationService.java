package me.thirannikesh.classlink.service.institute;

import me.thirannikesh.classlink.dto.request.institute.InstituteApplicationRequest;

public interface InstituteApplicationService {

	void sendVerificationCode(String mobile);

	/** Creates a pending institute with its owner and default settings. */
	void apply(InstituteApplicationRequest request);
}
