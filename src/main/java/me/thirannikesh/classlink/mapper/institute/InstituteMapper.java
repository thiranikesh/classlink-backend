package me.thirannikesh.classlink.mapper.institute;

import org.springframework.stereotype.Component;

import me.thirannikesh.classlink.dto.response.institute.InstituteResponse;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;

@Component
public class InstituteMapper {

	public InstituteResponse toSummary(Institute institute) {
		return toResponse(institute, null);
	}

	public InstituteResponse toResponse(Institute institute, UserAccount owner) {
		return new InstituteResponse(institute.getId(), institute.getCode(), institute.getName(),
				institute.getAddress(), institute.getContactPhone(), institute.getStatus(),
				institute.getRejectionReason(), institute.getSmsLimit(), institute.getAiLimit(),
				institute.getCreatedAt(), owner == null ? null : owner.getFullName(),
				owner == null ? null : owner.getMobile(), owner == null ? null : owner.getEmail());
	}
}
