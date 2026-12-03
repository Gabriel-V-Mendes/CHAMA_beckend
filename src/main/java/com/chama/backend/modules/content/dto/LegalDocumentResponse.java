package com.chama.backend.modules.content.dto;

import java.time.Instant;
import java.util.List;

/** Resposta dos Termos de Compromisso e Política de Privacidade vigentes (/privacidade). */
public record LegalDocumentResponse(
		String version,
		String title,
		String intro,
		MinorsCallout minorsCallout,
		List<Section> sections,
		Instant publishedAt) {

	public record MinorsCallout(String heading, String body) {}

	public record Section(String id, String heading, List<String> paragraphs) {}
}
