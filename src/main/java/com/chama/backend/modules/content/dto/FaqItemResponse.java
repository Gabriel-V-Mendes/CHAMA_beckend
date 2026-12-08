package com.chama.backend.modules.content.dto;

import java.util.UUID;

public record FaqItemResponse(
		UUID id, String question, String answer, String category, int displayOrder) {}
