package me.thirannikesh.classlink.dto.response.classes;

/** The SMS that a change sends. The text is an example for one student, or null when nobody is told. */
public record NoticeResponse(int messages, int parts, String text) {
}
