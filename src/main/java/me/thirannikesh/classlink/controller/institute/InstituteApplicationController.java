package me.thirannikesh.classlink.controller.institute;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.institute.ApplicationCodeRequest;
import me.thirannikesh.classlink.dto.request.institute.InstituteApplicationRequest;
import me.thirannikesh.classlink.service.institute.InstituteApplicationService;

@RestController
@RequestMapping("/api/v1/institute-applications")
@RequiredArgsConstructor
public class InstituteApplicationController {

	private final InstituteApplicationService applications;

	@PostMapping("/codes")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void sendCode(@Valid @RequestBody ApplicationCodeRequest request) {
		applications.sendVerificationCode(request.mobile());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	void apply(@Valid @RequestBody InstituteApplicationRequest request) {
		applications.apply(request);
	}
}
