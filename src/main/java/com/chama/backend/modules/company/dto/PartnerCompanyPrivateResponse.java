package com.chama.backend.modules.company.dto;

import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Visão autenticada da empresa parceira (próprio titular ou ADMIN). Expõe apenas versão mascarada
 * do CNPJ para reduzir superfície de vazamento mesmo em sessões autenticadas.
 */
public record PartnerCompanyPrivateResponse(
		UUID id,
		String slug,
		String companyName,
		String cnpjMasked,
		String corporateEmail,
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
		CompanyVerificationStatus verificationStatus,
		Instant verifiedAt,
		Instant createdAt) {}
