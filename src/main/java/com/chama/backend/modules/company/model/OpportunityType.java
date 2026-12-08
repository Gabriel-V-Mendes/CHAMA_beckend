package com.chama.backend.modules.company.model;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Tipos de oportunidades promovidas por empresas parceiras: cursos, eventos e vagas de trabalho. */
public enum OpportunityType {
	COURSE("curso"),
	EVENT("evento"),
	JOB("vaga_trabalho");

	private final String value;

	OpportunityType(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}

	public static OpportunityType fromValue(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Tipo de oportunidade inválido");
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (OpportunityType type : values()) {
			if (type.value.equals(normalized) || type.name().equalsIgnoreCase(normalized)) {
				return type;
			}
		}
		throw new IllegalArgumentException("Tipo de oportunidade desconhecido: " + raw);
	}
}
