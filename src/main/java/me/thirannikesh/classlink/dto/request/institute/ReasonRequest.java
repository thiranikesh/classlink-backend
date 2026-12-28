package me.thirannikesh.classlink.dto.request.institute;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReasonRequest(@NotBlank @Size(max = 300) String reason) {
}
