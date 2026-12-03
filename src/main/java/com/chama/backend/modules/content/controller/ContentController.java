package com.chama.backend.modules.content.controller;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.content.dto.CreateFaqItemRequest;
import com.chama.backend.modules.content.dto.CreatePartnerRequest;
import com.chama.backend.modules.content.dto.CreateStoryRequest;
import com.chama.backend.modules.content.dto.CreateSupportResourceRequest;
import com.chama.backend.modules.content.dto.FaqItemResponse;
import com.chama.backend.modules.content.dto.ImpactMetricsResponse;
import com.chama.backend.modules.content.dto.LegalDocumentResponse;
import com.chama.backend.modules.content.dto.PartnerResponse;
import com.chama.backend.modules.content.dto.StoryResponse;
import com.chama.backend.modules.content.dto.SupportResourceResponse;
import com.chama.backend.modules.content.service.ContentService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST do conteúdo institucional das páginas /, /apoio, /faq e /privacidade. */
@RestController
@RequestMapping("/api/v1")
public class ContentController {

	private final ContentService contentService;

	public ContentController(ContentService contentService) {
		this.contentService = contentService;
	}

	/** Métricas de impacto institucional + indicadores reais da plataforma (/). */
	@GetMapping("/impact-metrics")
	public ResponseEntity<ImpactMetricsResponse> impactMetrics() {
		return ResponseEntity.ok(contentService.getImpactMetrics());
	}

	/** Lista depoimentos publicados exibidos na Home (/). */
	@GetMapping("/stories")
	public ResponseEntity<PageResponse<StoryResponse>> listStories(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listStories(page, pageSize));
	}

	/** Cadastra um novo depoimento de estudante na Home (restrito a ADMIN). */
	@PostMapping("/stories")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<StoryResponse> createStory(
			@Valid @RequestBody CreateStoryRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createStory(request, callerId));
	}

	/** Remove logicamente um depoimento da Home (restrito a ADMIN). */
	@DeleteMapping("/stories/{storyId}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteStory(
			@PathVariable UUID storyId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deleteStory(storyId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Lista parceiros ativos exibidos na Home (/). */
	@GetMapping("/partners")
	public ResponseEntity<PageResponse<PartnerResponse>> listPartners(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listPartners(page, pageSize));
	}

	/** Cadastra um novo parceiro institucional na Home (restrito a ADMIN). */
	@PostMapping("/partners")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<PartnerResponse> createPartner(
			@Valid @RequestBody CreatePartnerRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createPartner(request, callerId));
	}

	/** Remove logicamente um parceiro institucional da Home (restrito a ADMIN). */
	@DeleteMapping("/partners/{partnerId}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deletePartner(
			@PathVariable UUID partnerId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deletePartner(partnerId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Lista guias rápidos e conteúdos de apoio (/apoio). */
	@GetMapping("/support-resources")
	public ResponseEntity<PageResponse<SupportResourceResponse>> listSupportResources(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listSupportResources(page, pageSize));
	}

	/** Cadastra um novo guia rápido de apoio em /apoio (restrito a ADMIN). */
	@PostMapping("/support-resources")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<SupportResourceResponse> createSupportResource(
			@Valid @RequestBody CreateSupportResourceRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createSupportResource(request, callerId));
	}

	/** Remove logicamente um guia rápido de apoio (restrito a ADMIN). */
	@DeleteMapping("/support-resources/{resourceId}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteSupportResource(
			@PathVariable UUID resourceId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deleteSupportResource(resourceId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Lista perguntas frequentes publicadas (/faq) com filtro opcional por categoria. */
	@GetMapping("/faqs")
	public ResponseEntity<PageResponse<FaqItemResponse>> listFaqs(
			@RequestParam(name = "category", required = false) String category,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listFaqs(category, page, pageSize));
	}

	/** Cadastra uma nova pergunta frequente em /faq (restrito a ADMIN). */
	@PostMapping("/faqs")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<FaqItemResponse> createFaq(
			@Valid @RequestBody CreateFaqItemRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createFaq(request, callerId));
	}

	/** Remove logicamente uma pergunta frequente (restrito a ADMIN). */
	@DeleteMapping("/faqs/{faqId}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteFaq(
			@PathVariable UUID faqId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deleteFaq(faqId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Retorna a versão vigente dos Termos de Compromisso e Política de Privacidade (/privacidade). */
	@GetMapping("/legal-documents/current")
	public ResponseEntity<LegalDocumentResponse> currentLegalDocument() {
		return ResponseEntity.ok(contentService.getCurrentLegalDocument());
	}
}
