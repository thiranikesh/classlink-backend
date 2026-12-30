package me.thirannikesh.classlink.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotEmpty;

@Validated
@ConfigurationProperties("classlink.cors")
public record CorsProperties(@NotEmpty List<String> allowedOrigins) {
}
