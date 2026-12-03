package com.chama.backend.modules.user.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Papéis de acesso previstos para RBAC (Spec 02). */
public enum UserRole {
	STUDENT("student"),
	PARTNER("partner"),
	ADMIN("admin");

	private final String value;

	UserRole(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	/** Converte texto case-insensitive (ex.: admin, student, partner) em UserRole. */
	@JsonCreator
	public static UserRole fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (UserRole role : values()) {
			if (role.value.equals(normalized) || role.name().equalsIgnoreCase(normalized)) {
				return role;
			}
		}
		throw new IllegalArgumentException("Papel de usuário inválido: " + raw);
	}
}
