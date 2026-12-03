package com.chama.backend.modules.content.dto;

import java.util.UUID;

public record SupportResourceResponse(
		UUID id, String title, String description, String resourceUrl, int displayOrder) {}
