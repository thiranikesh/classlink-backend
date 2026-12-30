package me.thirannikesh.classlink.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.ModelAndView;

class PublicRateLimitFilterTests {

	private final PublicRateLimitFilter filter = new PublicRateLimitFilter(2,
			Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC), (request, response, handler, ex) -> {
				response.setStatus(429);
				return new ModelAndView();
			});

	@Test
	void stopsAnAddressThatTriesTooOften() throws Exception {
		assertThat(call("/api/v1/auth/login", "10.0.0.1")).isEqualTo(200);
		assertThat(call("/api/v1/auth/password", "10.0.0.1")).isEqualTo(200);
		assertThat(call("/api/v1/auth/login", "10.0.0.1")).isEqualTo(429);
		assertThat(call("/api/v1/auth/login", "10.0.0.2")).isEqualTo(200);
		assertThat(call("/api/v1/auth/refresh", "10.0.0.1")).isEqualTo(200);
	}

	@Test
	void openingTheLoginPageDoesNotUseUpTheTries() throws Exception {
		String page = "/api/v1/public/institutes/abc";
		for (int i = 0; i < 10; i++) {
			assertThat(call(page, "10.0.0.3")).isEqualTo(200);
		}
		assertThat(call(page, "10.0.0.3")).isEqualTo(429);
		assertThat(call("/api/v1/auth/login", "10.0.0.3")).isEqualTo(200);
	}

	private int call(String path, String address) throws Exception {
		String method = path.startsWith(PublicRateLimitFilter.PUBLIC_PAGES) ? "GET" : "POST";
		MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		request.setServletPath(path);
		request.setRemoteAddr(address);
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response.getStatus();
	}
}
