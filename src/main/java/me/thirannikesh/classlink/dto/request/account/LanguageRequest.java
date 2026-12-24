package me.thirannikesh.classlink.dto.request.account;

import jakarta.validation.constraints.NotNull;
import me.thirannikesh.classlink.entity.account.Language;

public record LanguageRequest(@NotNull Language language) {
}
