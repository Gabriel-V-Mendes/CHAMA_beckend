package com.chama.backend.modules.company.dto;

import com.chama.backend.core.validation.SafeHttpUrl;
import com.chama.backend.modules.company.model.OpportunityType;
import com.chama.backend.modules.event.model.EventModality;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Locale;

/** Payload para criar ou atualizar uma oportunidade (curso, evento ou vaga de trabalho). */
public record UpsertOpportunityRequest(
		@NotNull(message = "Tipo de oportunidade é obrigatório (curso, evento ou vaga_trabalho)")
		OpportunityType type,

		@NotBlank(message = "Título da oportunidade é obrigatório")
		@Size(max = 150, message = "Título deve ter no máximo 150 caracteres")
		String title,

		@NotBlank(message = "Descrição da oportunidade é obrigatória")
		@Size(max = 6000, message = "Descrição deve ter no máximo 6000 caracteres")
		String description,

		@NotNull(message = "Modalidade é obrigatória")
		EventModality modality,

		@Size(max = 100, message = "Cidade deve ter no máximo 100 caracteres")
		String city,

		@Pattern(
				regexp = "^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
				message = "UF deve ser uma sigla válida de estado brasileiro")
		String stateUf,

		@Size(max = 500, message = "URL de inscrição deve ter no máximo 500 caracteres")
		@SafeHttpUrl(message = "URL de inscrição deve ser uma URL HTTP/HTTPS pública válida")
		String applicationUrl,

		Instant startsAt,

		Instant expiresAt) {

	public UpsertOpportunityRequest {
		title = title != null ? title.trim() : null;
		description = description != null ? description.trim() : null;
		city = city != null && !city.isBlank() ? city.trim() : null;
		stateUf = stateUf != null && !stateUf.isBlank() ? stateUf.trim().toUpperCase(Locale.ROOT) : null;
		applicationUrl =
				applicationUrl != null && !applicationUrl.isBlank() ? applicationUrl.trim() : null;
	}
}
