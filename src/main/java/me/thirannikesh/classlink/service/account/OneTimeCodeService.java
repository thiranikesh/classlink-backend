package me.thirannikesh.classlink.service.account;

import me.thirannikesh.classlink.entity.account.CodePurpose;

public interface OneTimeCodeService {

	/** Creates a code and returns it for sending. Only its hash is kept. */
	String create(CodePurpose purpose, String mobile, Long instituteId, Long userId);

	/** Uses up the code, or throws if it is wrong, old or already used. A wrong try is always counted. */
	void use(CodePurpose purpose, String mobile, Long userId, String code);
}
