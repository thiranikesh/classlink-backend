package me.thirannikesh.classlink.service.demo;

/** An institute with invented people, for showing the system without real data or login codes. */
public interface DemoInstituteService {

	/** Everyone in it logs in with this password. Returns false, and changes nothing, when the code is in use. */
	boolean createIfMissing(String code, String password);
}
