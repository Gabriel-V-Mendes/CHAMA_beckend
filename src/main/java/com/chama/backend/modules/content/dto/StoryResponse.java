package com.chama.backend.modules.content.dto;

import java.util.UUID;

/** DTO de resposta pública para depoimentos de estudantes exibidos na Home. */
public record StoryResponse(
		UUID id, String studentName, String origin, String quote, String avatarUrl, int displayOrder) {}
