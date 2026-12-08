package com.chama.backend.modules.event.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Categorias temáticas aceitas para eventos da plataforma CHAMA (Spec 06 + V6). */
public enum EventCategory {
	IDEATHON("ideathon"),
	WORKSHOP("workshop"),
	PALESTRA("palestra"),
	HACKATHON("hackathon"),
	MENTORIA("mentoria"),
	VISITA_TECNICA("visita_tecnica"),
	FEIRA("feira"),
	OUTRO("outro");

	private final String value;

	EventCategory(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	/** Converte texto (snake_case ou enum name) para EventCategory de forma insensível a caixa. */
	public static EventCategory fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Categoria inválida");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (EventCategory category : values()) {
			if (category.value.equals(normalized) || category.name().equalsIgnoreCase(normalized)) {
				return category;
			}
		}
		throw new IllegalArgumentException("Categoria desconhecida: " + raw);
	}
}
