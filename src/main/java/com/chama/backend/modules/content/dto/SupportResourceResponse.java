package com.chama.backend.modules.content.dto;

import java.util.UUID;

/** DTO de resposta pública para guias rápidos e materiais de apoio (/apoio). */
public record SupportResourceResponse(
		UUID id, String title, String description, String resourceUrl, int displayOrder) {}
