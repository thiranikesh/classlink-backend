package me.thirannikesh.classlink.integration.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Keeps files on the server's own disk. */
@Component
public class LocalFileStorage implements FileStorage {

	private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);

	private final Path root;

	public LocalFileStorage(@Value("${classlink.storage.folder}") Path folder) {
		this.root = folder.toAbsolutePath().normalize();
	}

	@Override
	public String save(long instituteId, String folder, String extension, byte[] content) {
		String path = instituteId + "/" + folder + "/" + UUID.randomUUID() + "." + extension;
		Path file = resolve(path);
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, content);
			return path;
		} catch (IOException ex) {
			// For example a full disk, which a half-written file would only make worse.
			delete(path);
			throw new UncheckedIOException("Could not save " + path, ex);
		}
	}

	@Override
	public byte[] read(String path) {
		try {
			return Files.readAllBytes(resolve(path));
		} catch (IOException ex) {
			throw new UncheckedIOException("Could not read " + path, ex);
		}
	}

	@Override
	public void delete(String path) {
		try {
			Files.deleteIfExists(resolve(path));
		} catch (IOException ex) {
			// The change itself is already saved, so a leftover file must not make it fail.
			log.warn("Could not delete {}", path, ex);
		}
	}

	private Path resolve(String path) {
		Path file = root.resolve(path).normalize();
		if (!file.startsWith(root)) {
			throw new IllegalArgumentException("The path is outside the storage folder");
		}
		return file;
	}
}
