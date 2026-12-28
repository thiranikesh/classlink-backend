package me.thirannikesh.classlink.service.classes;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.classes.HallRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.HallResponse;

public interface HallService {

	PageResponse<HallResponse> findAll(Pageable pageable);

	HallResponse create(HallRequest request);

	HallResponse update(long id, HallRequest request);
}
