package com.chama.backend.modules.content.controller;

import com.chama.backend.core.config.OpenApiConfig;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST do conteúdo institucional das páginas /, /apoio, /faq e /privacidade. */
@RestController
@RequestMapping("/api/v1")
@Tag(
		name = "Conteúdo Institucional",
		description =
				"Métricas de impacto, depoimentos, parceiros institucionais, guias de apoio, FAQs e "
						+ "documentos legais vigentes.")
public class ContentController {

	private final ContentService contentService;

	public ContentController(ContentService contentService) {
		this.contentService = contentService;
	}

	/** Métricas de impacto institucional + indicadores reais da plataforma (/). */
	@GetMapping("/impact-metrics")
	@Operation(
			summary = "Consultar métricas de impacto",
			description =
					"Retorna indicadores institucionais e métricas reais da plataforma (estudantes ativos, "
							+ "eventos publicados e inscrições confirmadas).")
	public ResponseEntity<ImpactMetricsResponse> impactMetrics() {
		return ResponseEntity.ok(contentService.getImpactMetrics());
	}

	/** Lista depoimentos publicados exibidos na Home (/). */
	@GetMapping("/stories")
	@Operation(
			summary = "Listar depoimentos",
			description = "Retorna de forma paginada os depoimentos publicados exibidos na Home.")
	public ResponseEntity<PageResponse<StoryResponse>> listStories(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listStories(page, pageSize));
	}

	/** Cadastra um novo depoimento de estudante na Home (restrito a ADMIN). */
	@PostMapping("/stories")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Cadastrar depoimento (ADMIN)",
			description = "Publica um novo depoimento de estudante exibido na página inicial.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<StoryResponse> createStory(
			@Valid @RequestBody CreateStoryRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createStory(request, callerId));
	}

	/** Remove logicamente um depoimento da Home (restrito a ADMIN). */
	@DeleteMapping("/stories/{storyId}")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Remover depoimento (ADMIN)",
			description = "Remove logicamente um depoimento da vitrine institucional.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> deleteStory(
			@PathVariable UUID storyId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deleteStory(storyId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Lista parceiros ativos exibidos na Home (/). */
	@GetMapping("/partners")
	@Operation(
			summary = "Listar parceiros institucionais",
			description = "Retorna de forma paginada os parceiros institucionais ativos exibidos na Home.")
	public ResponseEntity<PageResponse<PartnerResponse>> listPartners(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listPartners(page, pageSize));
	}

	/** Cadastra um novo parceiro institucional na Home (restrito a ADMIN). */
	@PostMapping("/partners")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Cadastrar parceiro institucional (ADMIN)",
			description = "Adiciona um novo parceiro institucional à vitrine da página inicial.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PartnerResponse> createPartner(
			@Valid @RequestBody CreatePartnerRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createPartner(request, callerId));
	}

	/** Remove logicamente um parceiro institucional da Home (restrito a ADMIN). */
	@DeleteMapping("/partners/{partnerId}")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Remover parceiro institucional (ADMIN)",
			description = "Remove logicamente um parceiro institucional da página inicial.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> deletePartner(
			@PathVariable UUID partnerId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deletePartner(partnerId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Lista guias rápidos e conteúdos de apoio (/apoio). */
	@GetMapping("/support-resources")
	@Operation(
			summary = "Listar guias de apoio",
			description = "Retorna de forma paginada os guias rápidos e conteúdos da página /apoio.")
	public ResponseEntity<PageResponse<SupportResourceResponse>> listSupportResources(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listSupportResources(page, pageSize));
	}

	/** Cadastra um novo guia rápido de apoio em /apoio (restrito a ADMIN). */
	@PostMapping("/support-resources")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Cadastrar guia de apoio (ADMIN)",
			description = "Cria um novo guia rápido de apoio exibido na página /apoio.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<SupportResourceResponse> createSupportResource(
			@Valid @RequestBody CreateSupportResourceRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createSupportResource(request, callerId));
	}

	/** Remove logicamente um guia rápido de apoio (restrito a ADMIN). */
	@DeleteMapping("/support-resources/{resourceId}")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Remover guia de apoio (ADMIN)",
			description = "Remove logicamente um guia rápido de apoio da página /apoio.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> deleteSupportResource(
			@PathVariable UUID resourceId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deleteSupportResource(resourceId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Lista perguntas frequentes publicadas (/faq) com filtro opcional por categoria. */
	@GetMapping("/faqs")
	@Operation(
			summary = "Listar perguntas frequentes (FAQ)",
			description =
					"Retorna de forma paginada as perguntas frequentes publicadas para /faq, com filtro "
							+ "opcional por categoria.")
	public ResponseEntity<PageResponse<FaqItemResponse>> listFaqs(
			@RequestParam(name = "category", required = false) String category,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(contentService.listFaqs(category, page, pageSize));
	}

	/** Cadastra uma nova pergunta frequente em /faq (restrito a ADMIN). */
	@PostMapping("/faqs")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Cadastrar pergunta frequente (ADMIN)",
			description = "Cria um novo item de FAQ exibido na página /faq.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<FaqItemResponse> createFaq(
			@Valid @RequestBody CreateFaqItemRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(contentService.createFaq(request, callerId));
	}

	/** Remove logicamente uma pergunta frequente (restrito a ADMIN). */
	@DeleteMapping("/faqs/{faqId}")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Remover pergunta frequente (ADMIN)",
			description = "Remove logicamente um item de FAQ.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> deleteFaq(
			@PathVariable UUID faqId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		contentService.deleteFaq(faqId, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Retorna a versão vigente dos Termos de Compromisso e Política de Privacidade (/privacidade). */
	@GetMapping("/legal-documents/current")
	@Operation(
			summary = "Consultar termos e política de privacidade vigentes",
			description =
					"Retorna a versão ativa dos Termos de Compromisso e da Política de Privacidade usada nos "
							+ "fluxos de aceite LGPD.")
	public ResponseEntity<LegalDocumentResponse> currentLegalDocument() {
		return ResponseEntity.ok(contentService.getCurrentLegalDocument());
	}
}
