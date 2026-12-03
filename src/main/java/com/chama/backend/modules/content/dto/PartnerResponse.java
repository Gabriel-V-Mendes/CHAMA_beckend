package com.chama.backend.modules.content.dto;

import java.util.UUID;

public record PartnerResponse(
		UUID id, String slug, String name, String logoUrl, String websiteUrl, int displayOrder) {}
