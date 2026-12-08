package com.chama.backend.modules.content.dto;

import java.util.UUID;

/** DTO de resposta pública para parceiros institucionais exibidos na Home. */
public record PartnerResponse(
		UUID id, String slug, String name, String logoUrl, String websiteUrl, int displayOrder) {}
