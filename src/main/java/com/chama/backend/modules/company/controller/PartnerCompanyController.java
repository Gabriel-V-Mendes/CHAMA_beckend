package com.chama.backend.modules.company.controller;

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
	public ResponseEntity<PartnerCompanyAuthResponse> register(
			@Valid @RequestBody RegisterPartnerCompanyRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(companyService.register(request));
	}

	/** Vitrine pública paginada de empresas parceiras aprovadas (sem PII/CNPJ). */
	@GetMapping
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

	/** Perfil privado da própria empresa parceira autenticada. */
	@GetMapping("/me")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	public ResponseEntity<PartnerCompanyPrivateResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.getMyCompany(callerId));
	}

	/** Atualiza os dados editáveis da própria empresa parceira. */
	@PatchMapping("/me")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	public ResponseEntity<PartnerCompanyPrivateResponse> updateMe(
			@Valid @RequestBody UpdatePartnerCompanyProfileRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.updateMyCompany(callerId, request));
	}

	/** Exclui/anonimiza definitivamente o perfil e conta da empresa parceira (LGPD Art. 18). */
	@DeleteMapping("/me")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		companyService.deleteMyCompany(callerId);
		return ResponseEntity.noContent().build();
	}

	/** Listagem administrativa de empresas para verificação/moderação (ADMIN). */
	@GetMapping("/admin")
	@PreAuthorize("hasRole('ADMIN')")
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
	public ResponseEntity<PartnerCompanyPrivateResponse> approve(
			@PathVariable UUID companyId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.approveCompany(companyId, callerId));
	}

	/** Suspende uma empresa parceira removendo-a imediatamente da vitrine pública (ADMIN). */
	@PostMapping("/{companyId}/suspend")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<PartnerCompanyPrivateResponse> suspend(
			@PathVariable UUID companyId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(companyService.suspendCompany(companyId, callerId));
	}

	/** Perfil público de uma empresa parceira aprovada pelo slug. */
	@GetMapping("/{slug}")
	public ResponseEntity<PartnerCompanyPublicResponse> getPublicBySlug(@PathVariable String slug) {
		return ResponseEntity.ok(companyService.getPublicBySlug(slug));
	}

	/** Lista oportunidades publicadas (cursos, eventos, vagas) de uma empresa aprovada. */
	@GetMapping("/{slug}/opportunities")
	public ResponseEntity<PageResponse<OpportunityResponse>> listCompanyOpportunities(
			@PathVariable String slug,
			@RequestParam(name = "type", required = false) OpportunityType type,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(
				opportunityService.listPublicByCompanySlug(slug, type, page, pageSize));
	}
}
