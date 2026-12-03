package com.chama.backend.modules.content.dto;

import java.util.UUID;

public record StoryResponse(
		UUID id, String studentName, String origin, String quote, String avatarUrl, int displayOrder) {}
