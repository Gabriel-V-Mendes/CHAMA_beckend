package com.chama.backend.core.config;

import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import com.chama.backend.modules.company.model.OpportunityStatus;
import com.chama.backend.modules.company.model.OpportunityType;
import com.chama.backend.modules.contact.model.ContactMessageStatus;
import com.chama.backend.modules.contact.model.ContactSubject;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.user.model.UserRole;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registra conversores case-insensitive/snake_case de enums em query params da API. */
@Configuration
public class WebEnumConverterConfig implements WebMvcConfigurer {

	@Override
	public void addFormatters(FormatterRegistry registry) {
		registry.addConverter(String.class, EventCategory.class, EventCategory::fromValue);
		registry.addConverter(String.class, EventModality.class, EventModality::fromValue);
		registry.addConverter(String.class, ContactSubject.class, ContactSubject::fromValue);
		registry.addConverter(String.class, ContactMessageStatus.class, ContactMessageStatus::fromValue);
		registry.addConverter(String.class, OpportunityType.class, OpportunityType::fromValue);
		registry.addConverter(String.class, OpportunityStatus.class, OpportunityStatus::fromValue);
		registry.addConverter(
				String.class, CompanyVerificationStatus.class, CompanyVerificationStatus::fromValue);
		registry.addConverter(String.class, UserRole.class, UserRole::fromValue);
	}
}
