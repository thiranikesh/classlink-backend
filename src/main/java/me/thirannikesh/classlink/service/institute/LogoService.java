package me.thirannikesh.classlink.service.institute;

public interface LogoService {

	record Logo(String contentType, byte[] content) {
	}

	Logo get();

	void replace(byte[] image);

	void remove();
}
