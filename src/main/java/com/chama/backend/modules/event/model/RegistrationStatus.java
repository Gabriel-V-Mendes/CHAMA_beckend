package com.chama.backend.modules.event.model;

import com.fasterxml.jackson.annotation.JsonValue;

/** Situação de uma inscrição; só CONFIRMED conta para a capacidade do evento. */
public enum RegistrationStatus {
	CONFIRMED("confirmed"),
	CANCELLED("cancelled");

	private final String value;

	RegistrationStatus(String value) {
		this.value = value;
	}

	@JsonValue
	public String getValue() {
		return value;
	}
}
