package me.thirannikesh.classlink.service.institute;

import me.thirannikesh.classlink.dto.response.institute.InstituteProfileResponse;

public interface LogoService {

	record Logo(String contentType, byte[] content) {
	}

	Logo get();

	/** For the login page. Only an active institute is found. */
	InstituteProfileResponse getProfile(String code);

	/** The same logo without a login. Only an active institute is found. */
	Logo getPublic(String code);

	void replace(byte[] image);

	void remove();
}
