package com.chama.backend.modules.event.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Modalidades de realização de eventos e oportunidades (presencial, online ou híbrido). */
public enum EventModality {
	PRESENCIAL("presencial"),
	ONLINE("online"),
	HIBRIDO("hibrido");

	private final String value;

	EventModality(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	/** Converte texto para EventModality de forma insensível a caixa. */
	public static EventModality fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Modalidade inválida");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (EventModality modality : values()) {
			if (modality.value.equals(normalized) || modality.name().equalsIgnoreCase(normalized)) {
				return modality;
			}
		}
		throw new IllegalArgumentException("Modalidade desconhecida: " + raw);
	}
}
