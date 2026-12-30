package me.thirannikesh.classlink.service.account;

import me.thirannikesh.classlink.dto.request.account.LoginRequest;
import me.thirannikesh.classlink.dto.response.account.LoginResponse;
import me.thirannikesh.classlink.dto.response.account.UserResponse;
import me.thirannikesh.classlink.security.CurrentUser;

public interface AuthService {

	/** The refresh token goes into a cookie, so it is kept apart from the response body. */
	record LoginResult(LoginResponse response, String refreshToken) {
	}

	LoginResult login(LoginRequest request);

	LoginResult refresh(String refreshToken);

	void logout(String refreshToken);

	UserResponse currentUser(CurrentUser user);
}
