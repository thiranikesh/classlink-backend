package me.thirannikesh.classlink.dto.request.student;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Letters and digits, as the reader or the card gives them. Spaces and colons are ignored. */
public record CardRequest(@NotNull @Size(max = 100) @Pattern(regexp = CardRequest.NUMBER) String number) {

	public static final String NUMBER = "[\\s:]*(?:[A-Za-z0-9][\\s:]*){4,32}";
}
