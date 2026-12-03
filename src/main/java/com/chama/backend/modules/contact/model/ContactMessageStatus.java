package com.chama.backend.modules.contact.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Fluxo de triagem das mensagens recebidas pela página /contato. */
public enum ContactMessageStatus {
	NEW("new"),
	IN_REVIEW("in_review"),
	RESOLVED("resolved"),
	ARCHIVED("archived");

	private final String value;

	ContactMessageStatus(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	public static ContactMessageStatus fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Status inválido");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (ContactMessageStatus status : values()) {
			if (status.value.equals(normalized) || status.name().equalsIgnoreCase(normalized)) {
				return status;
			}
		}
		throw new IllegalArgumentException("Status desconhecido: " + raw);
	}
}
