package me.thirannikesh.classlink.tenant;

import java.util.Map;

import org.hibernate.cfg.MultiTenancySettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

/** Tells Hibernate which institute to add to every query and insert. */
@Component
public class TenantIdentifierResolver
		implements CurrentTenantIdentifierResolver<Long>, HibernatePropertiesCustomizer {

	/** Matches no institute: reads find nothing, and inserts break the foreign key (TEN-5). */
	static final Long NO_INSTITUTE = -1L;

	@Override
	public Long resolveCurrentTenantIdentifier() {
		Long instituteId = TenantContext.get();
		return instituteId != null ? instituteId : NO_INSTITUTE;
	}

	@Override
	public boolean validateExistingCurrentSessions() {
		return false;
	}

	@Override
	public void customize(Map<String, Object> hibernateProperties) {
		hibernateProperties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
	}
}
