package com.chama.backend.modules.content.dto;

import java.util.UUID;

/** DTO de resposta pública para um item de perguntas frequentes (/faq). */
public record FaqItemResponse(
		UUID id, String question, String answer, String category, int displayOrder) {}
