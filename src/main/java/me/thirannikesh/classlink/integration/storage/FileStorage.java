package me.thirannikesh.classlink.integration.storage;

/** Keeps uploaded files. Paths are made here, never from the name of the uploaded file. */
public interface FileStorage {

	/** Saves the file for an institute and returns the path to store in the database. */
	String save(long instituteId, String folder, String extension, byte[] content);

	byte[] read(String path);

	/** Does nothing when the file is already gone. */
	void delete(String path);
}
