package com.chama.backend.modules.company.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.company.dto.OpportunityResponse;
import com.chama.backend.modules.company.dto.PartnerCompanyAuthResponse;
import com.chama.backend.modules.company.dto.PartnerCompanyPrivateResponse;
import com.chama.backend.modules.company.dto.PartnerCompanyPublicResponse;
import com.chama.backend.modules.company.dto.RegisterPartnerCompanyRequest;
import com.chama.backend.modules.company.dto.UpdatePartnerCompanyProfileRequest;
import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import com.chama.backend.modules.company.model.OpportunityType;
import com.chama.backend.modules.company.service.PartnerCompanyService;
import com.chama.backend.modules.company.service.PartnerOpportunityService;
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

/** Endpoints REST da página de empresas parceiras (cadastro, perfil, vitrine e moderação). */
@RestController
@RequestMapping("/api/v1/partner-companies")
@Tag(
		name = "Empresas Parceiras",
		description =
				"Cadastro corporativo (CNPJ cifrado), vitrine pública de empresas aprovadas, gestão do "
						+ "próprio perfil e moderação administrativa.")
public class PartnerCompanyController {

	private final PartnerCompanyService companyService;
	private final PartnerOpportunityService opportunityService;

	public PartnerCompanyController(
			PartnerCompanyService companyService, PartnerOpportunityService opportunityService) {
		this.companyService = companyService;
		this.opportunityService = opportunityService;
	}

	/** Cadastro público de nova empresa parceira (protegido por rate limit por IP). */
	@PostMapping("/register")
	@Operation(
			summary = "Cadastrar empresa parceira",
			description =
					"Cria conta corporativa (role PARTNER) e perfil de empresa em status pending_review, "
							+ "cifrando CNPJ e e-mail corporativo em repouso (AES-256-GCM + HMAC blind index). "
							+ "Retorna tokens de acesso e perfil com CNPJ mascarado.")
	public ResponseEntity<PartnerCompanyAuthResponse> register(
			@Valid @RequestBody RegisterPartnerCompanyRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(companyService.register(request));
	}

	/** Vitrine pública paginada de empresas parceiras aprovadas (sem PII/CNPJ). */
	@GetMapping
	@Operation(
			summary = "Listar empresas parceiras aprovadas",
			description =
					"Retorna a vitrine pública paginada apenas de empresas aprovadas, sem expor CNPJ, e-mail "
							+ "corporativo ou owner_user_id.")
	public ResponseEntity<PageResponse<PartnerCompanyPublicResponse>> listPublic(
			@RequestParam(name = "industry", required = false) String industry,
			@RequestParam(name = "state_uf", required = false) String stateUf,
			@RequestParam(name = "city", required = false) String city,
			@RequestParam(name = "q", required = false) String query,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(
				companyService.listPublicCompanies(industry, stateUf, city, query, page, pageSize));
	}

	/** Perfil privado da própria empresa parceira autenticada (exclusivo PARTNER). */
	@GetMapping("/me")
	@PreAuthorize("hasRole('PARTNER')")
	@Operation(
			summary = "Consultar perfil da minha empresa",
			description =
					"Retorna o perfil privado da empresa vinculada à conta autenticada com CNPJ mascarado.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PartnerCompanyPrivateResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.getMyCompany(callerId));
	}

	/** Atualiza os dados editáveis da própria empresa parceira (exclusivo PARTNER). */
	@PatchMapping("/me")
	@PreAuthorize("hasRole('PARTNER')")
	@Operation(
			summary = "Atualizar perfil da minha empresa",
			description =
					"Atualiza campos institucionais editáveis da empresa autenticada (descrição, logo, ramo, "
							+ "localidade e redes sociais).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PartnerCompanyPrivateResponse> updateMe(
			@Valid @RequestBody UpdatePartnerCompanyProfileRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.updateMyCompany(callerId, request));
	}

	/** Exclui/anonimiza definitivamente o perfil e conta da empresa parceira (LGPD Art. 18, exclusivo PARTNER). */
	@DeleteMapping("/me")
	@PreAuthorize("hasRole('PARTNER')")
	@Operation(
			summary = "Excluir e anonimizar minha empresa (LGPD Art. 18)",
			description =
					"Anonimiza definitivamente os dados da empresa e do titular, arquiva oportunidades "
							+ "vinculadas e revoga todos os refresh tokens ativos.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		companyService.deleteMyCompany(callerId);
		return ResponseEntity.noContent().build();
	}

	/** Listagem administrativa de empresas para verificação/moderação (ADMIN). */
	@GetMapping("/admin")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Listar empresas para moderação (ADMIN)",
			description =
					"Retorna de forma paginada as empresas cadastradas com filtro opcional por status de "
							+ "verificação (pending_review, approved ou suspended).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<PartnerCompanyPrivateResponse>> listAdmin(
			@RequestParam(name = "status", required = false) CompanyVerificationStatus status,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.listForAdmin(callerId, status, page, pageSize));
	}

	/** Aprova uma empresa parceira para aparecer na vitrine pública (ADMIN). */
	@PostMapping("/{companyId}/approve")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Aprovar empresa parceira (ADMIN)",
			description =
					"Altera o status da empresa para approved, habilitando-a na vitrine pública e para "
							+ "publicação de oportunidades e eventos.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PartnerCompanyPrivateResponse> approve(
			@PathVariable UUID companyId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.approveCompany(companyId, callerId));
	}

	/** Suspende uma empresa parceira removendo-a imediatamente da vitrine pública (ADMIN). */
	@PostMapping("/{companyId}/suspend")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Suspender empresa parceira (ADMIN)",
			description =
					"Altera o status da empresa para suspended, ocultando-a imediatamente da vitrine pública "
							+ "e bloqueando novas publicações.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PartnerCompanyPrivateResponse> suspend(
			@PathVariable UUID companyId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.suspendCompany(companyId, callerId));
	}

	/** Perfil público de uma empresa parceira aprovada pelo slug. */
	@GetMapping("/{slug}")
	@Operation(
			summary = "Consultar empresa aprovada por slug",
			description =
					"Retorna o perfil institucional público de uma empresa parceira aprovada sem expor dados "
							+ "sensíveis.")
	public ResponseEntity<PartnerCompanyPublicResponse> getPublicBySlug(@PathVariable String slug) {
		return ResponseEntity.ok(companyService.getPublicBySlug(slug));
	}

	/** Lista oportunidades publicadas (cursos, eventos, vagas) de uma empresa aprovada. */
	@GetMapping("/{slug}/opportunities")
	@Operation(
			summary = "Listar oportunidades públicas de uma empresa",
			description =
					"Retorna de forma paginada as oportunidades publicadas e ativas de uma empresa aprovada "
							+ "identificada pelo slug, com filtro opcional por tipo.")
	public ResponseEntity<PageResponse<OpportunityResponse>> listCompanyOpportunities(
			@PathVariable String slug,
			@RequestParam(name = "type", required = false) OpportunityType type,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(
				opportunityService.listPublicByCompanySlug(slug, type, page, pageSize));
	}
}
