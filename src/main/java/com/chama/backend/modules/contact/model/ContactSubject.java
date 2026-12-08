package com.chama.backend.modules.contact.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Assuntos disponíveis no formulário público da página /contato. */
public enum ContactSubject {
	DUVIDA("duvida"),
	ESCOLA("escola"),
	MENTORIA("mentoria"),
	PARCERIA("parceria");

	private final String value;

	ContactSubject(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	public static ContactSubject fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Assunto inválido");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (ContactSubject subject : values()) {
			if (subject.value.equals(normalized) || subject.name().equalsIgnoreCase(normalized)) {
				return subject;
			}
		}
		throw new IllegalArgumentException("Assunto desconhecido: " + raw);
	}
}
