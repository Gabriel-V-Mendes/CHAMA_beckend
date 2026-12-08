package com.chama.backend.modules.company.dto;

import com.chama.backend.modules.company.model.OpportunityStatus;
import com.chama.backend.modules.company.model.OpportunityType;
import com.chama.backend.modules.event.model.EventModality;
import java.time.Instant;
import java.util.UUID;

/** Resposta padronizada de uma oportunidade promovida por empresa parceira. */
public record OpportunityResponse(
		UUID id,
		UUID companyId,
		String companySlug,
		String companyName,
		String companyLogoUrl,
		OpportunityType type,
		String title,
		String description,
		EventModality modality,
		String city,
		String stateUf,
		String applicationUrl,
		Instant startsAt,
		Instant expiresAt,
		OpportunityStatus status,
		Instant createdAt) {}
