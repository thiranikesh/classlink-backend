package me.thirannikesh.classlink.service.account;

import me.thirannikesh.classlink.dto.request.account.PasswordCodeRequest;
import me.thirannikesh.classlink.dto.request.account.SetPasswordRequest;

/** Used both to set a first password and to replace a forgotten one. */
public interface PasswordService {

	/** Never reveals whether the account exists. */
	void requestCode(PasswordCodeRequest request);

	void setPassword(SetPasswordRequest request);
}
