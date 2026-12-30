package me.thirannikesh.classlink.common;

import java.net.URI;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Each institute has its own address, made by putting its code before the main one:
 * https://example.lk gives https://sipwin.example.lk.
 */
@Component
public class InstituteAddresses {

	/** The institute with invented people that DEMO_ENABLED creates. */
	public static final String DEMO = "demo";

	/** Names needed for the system itself, so no institute may use them. */
	private static final Set<String> RESERVED = Set.of("www", "api", "app", "mail", "smtp", "imap", "ftp", "admin",
			"platform", "static", "cdn", "assets", "support", "help", "status", "blog", "docs", "staging",
			"classlink", "localhost", DEMO);

	private final String scheme;
	private final String mainHost;
	private final Pattern instituteOrigin;

	public InstituteAddresses(@Value("${classlink.app-url}") String appUrl) {
		URI main = URI.create(appUrl);
		if (main.getHost() == null) {
			throw new IllegalArgumentException("classlink.app-url must be a full address, such as https://example.lk");
		}
		scheme = main.getScheme() + "://";
		mainHost = main.getHost() + (main.getPort() == -1 ? "" : ":" + main.getPort());
		instituteOrigin = Pattern.compile(Pattern.quote(scheme) + "[a-z][a-z0-9]{2,19}" + Pattern.quote("." + mainHost));
	}

	/** The path starts with a slash. */
	public String of(String instituteCode, String path) {
		return scheme + instituteCode + "." + mainHost + path;
	}

	public boolean isInstituteOrigin(String origin) {
		return instituteOrigin.matcher(origin).matches();
	}

	/** The form that Spring's CORS settings use. */
	public String originPattern() {
		return scheme + "*." + mainHost;
	}

	public static boolean isReserved(String instituteCode) {
		return RESERVED.contains(instituteCode);
	}
}
