package me.thirannikesh.classlink.service.account;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.account.StaffRequest;
import me.thirannikesh.classlink.dto.request.account.StaffUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.account.StaffResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;

/** Office staff and teachers. */
public interface StaffService {

	PageResponse<StaffResponse> search(Role role, String search, Pageable pageable);

	StaffResponse create(StaffRequest request);

	StaffResponse update(long id, StaffUpdateRequest request);

	/** Any user may choose their own language. */
	void changeLanguage(long userId, Language language);
}
