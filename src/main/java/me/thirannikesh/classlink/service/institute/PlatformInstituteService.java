package me.thirannikesh.classlink.service.institute;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.institute.LimitsRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.institute.InstituteResponse;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;

/** What platform admins can do. It never returns students, fees or marks. */
public interface PlatformInstituteService {

	PageResponse<InstituteResponse> search(InstituteStatus status, String search, Pageable pageable);

	InstituteResponse get(long instituteId);

	InstituteResponse approve(long instituteId);

	InstituteResponse reject(long instituteId, String reason);

	InstituteResponse suspend(long instituteId, String reason);

	InstituteResponse reactivate(long instituteId);

	InstituteResponse changeLimits(long instituteId, LimitsRequest request);
}
