package com.chama.backend.modules.company.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.company.dto.OpportunityResponse;
import com.chama.backend.modules.company.dto.UpsertOpportunityRequest;
import com.chama.backend.modules.company.model.OpportunityType;
import com.chama.backend.modules.company.service.PartnerOpportunityService;
import com.chama.backend.modules.event.model.EventModality;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST das oportunidades (cursos, eventos e vagas de trabalho) de empresas parceiras. */
@RestController
@RequestMapping("/api/v1/opportunities")
@Tag(
		name = "Oportunidades",
		description =
				"Vitrine pública e gestão de cursos, eventos e vagas de trabalho promovidos por empresas "
						+ "parceiras.")
public class PartnerOpportunityController {

	private final PartnerOpportunityService opportunityService;

	public PartnerOpportunityController(PartnerOpportunityService opportunityService) {
		this.opportunityService = opportunityService;
	}

	/** Listagem pública paginada de oportunidades publicadas com filtros. */
	@GetMapping
	@Operation(
			summary = "Listar oportunidades públicas",
			description =
					"Retorna oportunidades publicadas e não expiradas de empresas parceiras aprovadas, com "
							+ "filtros opcionais por tipo, modalidade, ramo, UF, cidade e slug da empresa.")
	public ResponseEntity<PageResponse<OpportunityResponse>> listPublic(
			@RequestParam(name = "type", required = false) OpportunityType type,
			@RequestParam(name = "modality", required = false) EventModality modality,
			@RequestParam(name = "industry", required = false) String industry,
			@RequestParam(name = "state_uf", required = false) String stateUf,
			@RequestParam(name = "city", required = false) String city,
			@RequestParam(name = "company_slug", required = false) String companySlug,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(
				opportunityService.listPublicOpportunities(
						type, modality, industry, stateUf, city, companySlug, page, pageSize));
	}

	/** Lista oportunidades gerenciadas pela própria empresa (PARTNER) ou todas (ADMIN). */
	@GetMapping("/managed")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Listar oportunidades gerenciadas",
			description =
					"Retorna de forma paginada as oportunidades da própria empresa parceira (PARTNER) ou de "
							+ "todas as empresas cadastradas (ADMIN).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<OpportunityResponse>> listManaged(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(opportunityService.listManaged(callerId, page, pageSize));
	}

	/** Detalhes de uma oportunidade (pública se publicada + empresa aprovada; senão BOLA/IDOR). */
	@GetMapping("/{opportunityId}")
	@Operation(
			summary = "Consultar oportunidade por ID",
			description =
					"Retorna os detalhes de uma oportunidade publicada de empresa aprovada. Rascunhos ou "
							+ "oportunidades encerradas são visíveis apenas para a empresa dona ou ADMIN (BOLA/IDOR: "
							+ "terceiros recebem 404).")
	public ResponseEntity<OpportunityResponse> getById(
			@PathVariable UUID opportunityId, @AuthenticationPrincipal Jwt jwt) {
		UUID optionalCallerId = jwt != null ? JwtSubjectExtractor.requireUserId(jwt) : null;
		return ResponseEntity.ok(opportunityService.getById(opportunityId, optionalCallerId));
	}

	/**
	 * Cria oportunidade em rascunho vinculada exclusivamente à empresa do titular autenticado
	 * (exclusivo PARTNER).
	 *
	 * <p>Correção baseada no comentário de revisão do @akaMaverick (PR #4): "Um ponto aqui é que na
	 * Controller permite o uso do Admin, mas nesse método, ele vai jogar exceção se o callerId não
	 * bater com o da empresa". Aplicada a Opção A: apenas PARTNER cria novas oportunidades; ADMIN
	 * mantém gestão/moderação (listManaged, update, publish, close e delete).
	 */
	@PostMapping
	@PreAuthorize("hasRole('PARTNER')")
	@Operation(
			summary = "Criar oportunidade em rascunho (PARTNER)",
			description =
					"Cria uma nova oportunidade (curso, evento ou vaga_trabalho) em status draft vinculada à "
							+ "empresa parceira do usuário autenticado. Restrito ao papel PARTNER.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<OpportunityResponse> create(
			@Valid @RequestBody UpsertOpportunityRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(opportunityService.create(request, callerId));
	}

	/** Atualiza oportunidade da própria empresa (ou qualquer uma se ADMIN). */
	@PatchMapping("/{opportunityId}")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Atualizar oportunidade",
			description =
					"Atualiza os detalhes de uma oportunidade em draft ou published pertencente à própria "
							+ "empresa (PARTNER) ou a qualquer empresa (ADMIN).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<OpportunityResponse> update(
			@PathVariable UUID opportunityId,
			@Valid @RequestBody UpsertOpportunityRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(opportunityService.update(opportunityId, request, callerId));
	}

	/** Publica oportunidade em rascunho (exige empresa APPROVED). */
	@PostMapping("/{opportunityId}/publish")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Publicar oportunidade",
			description =
					"Transita uma oportunidade de draft para published na vitrine pública. Exige que a empresa "
							+ "parceira já esteja aprovada (APPROVED) pela equipe CHAMA.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<OpportunityResponse> publish(
			@PathVariable UUID opportunityId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(opportunityService.publish(opportunityId, callerId));
	}

	/** Encerra oportunidade publicada (dono da empresa ou ADMIN). */
	@PostMapping("/{opportunityId}/close")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Encerrar oportunidade publicada",
			description =
					"Altera uma oportunidade publicada para status closed, removendo-a da vitrine ativa. "
							+ "Permitido ao dono da empresa ou ADMIN.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<OpportunityResponse> close(
			@PathVariable UUID opportunityId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(opportunityService.close(opportunityId, callerId));
	}

	/** Remove logicamente (soft delete) uma oportunidade (dono da empresa ou ADMIN). */
	@DeleteMapping("/{opportunityId}")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Remover oportunidade (soft delete)",
			description =
					"Arquiva e marca logicamente como removida uma oportunidade da própria empresa (PARTNER) "
							+ "ou de qualquer empresa (ADMIN).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> delete(
			@PathVariable UUID opportunityId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		opportunityService.delete(opportunityId, callerId);
		return ResponseEntity.noContent().build();
	}
}
