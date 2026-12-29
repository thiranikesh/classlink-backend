package me.thirannikesh.classlink.service.fee;

import java.time.YearMonth;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.fee.WaiverRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeResponse;
import me.thirannikesh.classlink.dto.response.fee.FeeSummaryResponse;
import me.thirannikesh.classlink.entity.fee.FeeStatus;
import me.thirannikesh.classlink.security.CurrentUser;

public interface FeeService {

	/** Every filter may be null. With toPay, only fees with a balance are found. */
	PageResponse<FeeResponse> search(YearMonth month, Long classId, Long studentId, String search, boolean toPay,
			FeeStatus status, Pageable pageable);

	FeeSummaryResponse summary(YearMonth month, Long classId);

	FeeResponse waive(CurrentUser user, long id, WaiverRequest request);

	/** The student's own fees. A parent also gives the child. */
	PageResponse<FeeResponse> findOwn(CurrentUser user, Long studentId, Pageable pageable);
}
