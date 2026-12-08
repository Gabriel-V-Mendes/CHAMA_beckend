package com.chama.backend.modules.company.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Visão pública segura de uma empresa parceira aprovada (vitrine pública). Nunca expõe CNPJ,
 * e-mail corporativo nem identificadores de conta interna (minimização de dados / LGPD).
 */
public record PartnerCompanyPublicResponse(
		UUID id,
		String slug,
		String companyName,
		String logoUrl,
		String description,
		String whatWeDo,
		String industry,
		String city,
		String stateUf,
		String websiteUrl,
		String linkedinUrl,
		String instagramUrl,
		String youtubeUrl,
		Instant createdAt) {}
