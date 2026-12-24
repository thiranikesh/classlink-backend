package me.thirannikesh.classlink.dto.request.institute;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApplicationCodeRequest(@NotBlank @Size(max = 20) String mobile) {
}
