package com.chama.backend.modules.company.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Ciclo de vida de uma oportunidade promovida por empresa parceira. */
public enum OpportunityStatus {
	DRAFT("draft"),
	PUBLISHED("published"),
	CLOSED("closed"),
	ARCHIVED("archived");

	private final String value;

	OpportunityStatus(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	public static OpportunityStatus fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Status de oportunidade inválido");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (OpportunityStatus status : values()) {
			if (status.value.equals(normalized) || status.name().equalsIgnoreCase(normalized)) {
				return status;
			}
		}
		throw new IllegalArgumentException("Status de oportunidade desconhecido: " + raw);
	}
}
