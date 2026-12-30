package me.thirannikesh.classlink.service.classes;

import java.util.List;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.classes.MaterialCreateRequest;
import me.thirannikesh.classlink.dto.request.classes.MaterialUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.MaterialResponse;
import me.thirannikesh.classlink.dto.response.classes.MyClassResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** Teachers reach only their own classes, and students only classes they are enrolled in today. */
public interface MaterialService {

	/** An uploaded file, with the name it had on the user's device. */
	record Upload(String name, byte[] content) {
	}

	record Download(String name, String contentType, byte[] content) {
	}

	/** The classes a teacher teaches, or a student attends today. */
	List<MyClassResponse> findMyClasses(CurrentUser user);

	PageResponse<MaterialResponse> findByClass(CurrentUser user, long classId, Pageable pageable);

	/** The file is null when the material is a link. */
	MaterialResponse create(CurrentUser user, long classId, MaterialCreateRequest request, Upload file);

	MaterialResponse update(CurrentUser user, long id, MaterialUpdateRequest request);

	void delete(CurrentUser user, long id);

	Download download(CurrentUser user, long id);
}
