package com.chama.backend.modules.company.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Status de verificação administrativa de uma empresa parceira (governança anti-spam). */
public enum CompanyVerificationStatus {
	PENDING_REVIEW("pending_review"),
	APPROVED("approved"),
	SUSPENDED("suspended");

	private final String value;

	CompanyVerificationStatus(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	public static CompanyVerificationStatus fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Status de verificação inválido");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (CompanyVerificationStatus status : values()) {
			if (status.value.equals(normalized) || status.name().equalsIgnoreCase(normalized)) {
				return status;
			}
		}
		throw new IllegalArgumentException("Status de verificação desconhecido: " + raw);
	}
}
