package me.thirannikesh.classlink.service.impl.classes;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import me.thirannikesh.classlink.entity.classes.MaterialType;
import me.thirannikesh.classlink.exception.BusinessRuleException;

/** Checks uploaded files by their content, because the type sent by a browser can be wrong. */
final class MaterialFiles {

	private static final int MAX_NAME = 150;
	/** Some programs write a few bytes before the PDF header, and readers accept them. */
	private static final int PDF_START = 1024;
	private static final byte[] PDF = ascii("%PDF-");
	private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' };
	private static final byte[] JPG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF };
	private static final byte[] ZIP = { 'P', 'K', 3, 4 };

	private MaterialFiles() {
	}

	static MaterialType typeOf(String name, byte[] content) {
		if (contains(content, PDF, PDF_START)) {
			return MaterialType.PDF;
		}
		if (startsWith(content, PNG)) {
			return MaterialType.PNG;
		}
		if (startsWith(content, JPG)) {
			return MaterialType.JPG;
		}
		// Word and PowerPoint files are ZIP archives. The names of the files inside are not compressed.
		String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
		if (startsWith(content, ZIP)) {
			if (lower.endsWith(".docx") && contains(content, ascii("word/document"), content.length)) {
				return MaterialType.DOCX;
			}
			if (lower.endsWith(".pptx") && contains(content, ascii("ppt/presentation"), content.length)) {
				return MaterialType.PPTX;
			}
		}
		throw new BusinessRuleException("INVALID_FILE", "Choose a PDF, Word, PowerPoint, PNG or JPEG file");
	}

	/** The name for downloads: without folders or hidden characters, and ending as its real type does. */
	static String cleanName(String name, MaterialType type) {
		String base = name == null ? "" : name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
		int dot = base.lastIndexOf('.');
		base = (dot < 0 ? base : base.substring(0, dot)).replaceAll("[\\p{Cc}\\p{Cs}\u202A-\u202E\u2066-\u2069<>:\"|?*]", "")
				.trim();
		String ending = "." + type.getExtension();
		if (base.length() > MAX_NAME - ending.length()) {
			base = base.substring(0, MAX_NAME - ending.length());
		}
		return (base.isEmpty() ? "file" : base) + ending;
	}

	private static boolean startsWith(byte[] content, byte[] start) {
		return matchesAt(content, 0, start);
	}

	private static boolean contains(byte[] content, byte[] part, int within) {
		for (int at = 0; at < within && at <= content.length - part.length; at++) {
			if (matchesAt(content, at, part)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesAt(byte[] content, int at, byte[] part) {
		if (content.length - at < part.length) {
			return false;
		}
		for (int i = 0; i < part.length; i++) {
			if (content[at + i] != part[i]) {
				return false;
			}
		}
		return true;
	}

	private static byte[] ascii(String text) {
		return text.getBytes(StandardCharsets.US_ASCII);
	}
}
