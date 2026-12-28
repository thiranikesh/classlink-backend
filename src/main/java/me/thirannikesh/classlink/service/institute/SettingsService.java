package me.thirannikesh.classlink.service.institute;

import me.thirannikesh.classlink.dto.request.institute.SettingsRequest;
import me.thirannikesh.classlink.dto.response.institute.SettingsResponse;

public interface SettingsService {

	SettingsResponse get();

	SettingsResponse update(SettingsRequest request);
}
