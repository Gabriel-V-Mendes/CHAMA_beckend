package com.chama.backend.modules.event.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.event.dto.CreateEventRequest;
import com.chama.backend.modules.event.dto.EventPublicResponse;
import com.chama.backend.modules.event.dto.EventRegistrationResponse;
import com.chama.backend.modules.event.dto.EventResponse;
import com.chama.backend.modules.event.dto.UpdateEventRequest;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.service.EventQueryService;
import com.chama.backend.modules.event.service.EventRegistrationService;
import com.chama.backend.modules.event.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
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

/** Endpoints REST do domínio de eventos e inscrições (Spec 02 & Spec 06). */
@RestController
@RequestMapping("/api/v1/events")
@Tag(
		name = "Eventos",
		description =
				"Catálogo público de eventos (/eventos), gestão pelo organizador/admin (/painel) e "
						+ "inscrição/cancelamento com controle de concorrência.")
public class EventController {

	private final EventService eventService;
	private final EventQueryService eventQueryService;
	private final EventRegistrationService registrationService;

	public EventController(
			EventService eventService,
			EventQueryService eventQueryService,
			EventRegistrationService registrationService) {
		this.eventService = eventService;
		this.eventQueryService = eventQueryService;
		this.registrationService = registrationService;
	}

	/** Listagem pública paginada de eventos publicados para a página /eventos. */
	@GetMapping
	@Operation(
			summary = "Listar eventos publicados",
			description =
					"Retorna eventos publicados com contagem de vagas confirmadas/disponíveis e filtros "
							+ "opcionais por categoria, modalidade, UF, cidade e período.")
	public ResponseEntity<PageResponse<EventPublicResponse>> listPublic(
			@RequestParam(name = "category", required = false) EventCategory category,
			@RequestParam(name = "modality", required = false) EventModality modality,
			@RequestParam(name = "state_uf", required = false) String stateUf,
			@RequestParam(name = "city", required = false) String city,
			@RequestParam(name = "starts_from", required = false) Instant startsFrom,
			@RequestParam(name = "starts_to", required = false) Instant startsTo,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(
				eventQueryService.listPublicEvents(
						category, modality, stateUf, city, startsFrom, startsTo, page, pageSize));
	}

	/** Listagem paginada de rascunhos e publicados do organizador (ou todos para ADMIN) no /painel. */
	@GetMapping("/managed")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Listar eventos gerenciados (/painel)",
			description =
					"Retorna de forma paginada rascunhos e eventos do organizador autenticado (PARTNER) ou "
							+ "todos os eventos da plataforma (ADMIN).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<EventPublicResponse>> listManaged(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(eventQueryService.listManagedEvents(callerId, page, pageSize));
	}

	/** Detalhes de um evento publicado (ou rascunho do próprio organizador / ADMIN). */
	@GetMapping("/{eventId}")
	@Operation(
			summary = "Consultar evento por ID",
			description =
					"Retorna os detalhes de um evento publicado. Rascunhos ou cancelados são visíveis apenas "
							+ "ao organizador dono ou ADMIN (terceiros recebem 404 — proteção BOLA/IDOR).")
	public ResponseEntity<EventPublicResponse> getById(
			@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		UUID optionalCallerId = jwt != null ? JwtSubjectExtractor.requireUserId(jwt) : null;
		return ResponseEntity.ok(eventQueryService.getEventById(eventId, optionalCallerId));
	}

	@PostMapping
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Criar evento em rascunho",
			description =
					"Cria um novo evento em status draft associado ao organizador autenticado (PARTNER ou "
							+ "ADMIN), validando modalidade, localidade/URL e intervalo de datas.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<EventResponse> create(
			@Valid @RequestBody CreateEventRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID organizerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(eventService.createEvent(request, organizerId));
	}

	/** Atualiza os detalhes de um evento em rascunho (dono PARTNER ou ADMIN). */
	@PatchMapping("/{eventId}")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Atualizar evento em rascunho",
			description =
					"Atualiza os campos editáveis de um evento ainda em status draft pertencente ao "
							+ "organizador autenticado ou qualquer rascunho para ADMIN.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<EventResponse> update(
			@PathVariable UUID eventId,
			@Valid @RequestBody UpdateEventRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(eventService.updateEvent(eventId, request, callerId));
	}

	/** Publica um evento em rascunho; dono do evento ou ADMIN (verificado no serviço). */
	@PostMapping("/{eventId}/publish")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Publicar evento",
			description =
					"Muda o status do evento de draft para published, abrindo-o para inscrições. Empresas "
							+ "parceiras precisam estar aprovadas (APPROVED) antes de publicar.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<EventResponse> publish(
			@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(eventService.publishEvent(eventId, callerId));
	}

	/** Cancela um evento em rascunho ou publicado; dono do evento ou ADMIN. */
	@PostMapping("/{eventId}/cancel")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	@Operation(
			summary = "Cancelar evento",
			description =
					"Cancela um evento em draft ou published e cancela automaticamente todas as inscrições "
							+ "confirmadas associadas.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<EventResponse> cancel(
			@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(eventService.cancelEvent(eventId, callerId));
	}

	/** Inscreve estudante (ou ADMIN com acesso total à plataforma) em um evento publicado. */
	@PostMapping("/{eventId}/registrations")
	@PreAuthorize("hasAnyRole('STUDENT', 'ADMIN')")
	@Operation(
			summary = "Inscrever-se em evento",
			description =
					"Inscreve o usuário autenticado (STUDENT ou ADMIN) no evento publicado sob lock "
							+ "pessimista e constraint UNIQUE (event_id, user_id), protegido por rate limit por IP.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<EventRegistrationResponse> register(
			@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(registrationService.register(eventId, userId));
	}

	/** Dono da inscrição, organizador do evento ou ADMIN (verificado no serviço). */
	@DeleteMapping("/{eventId}/registrations/{registrationId}")
	@PreAuthorize("hasAnyRole('STUDENT', 'PARTNER', 'ADMIN')")
	@Operation(
			summary = "Cancelar inscrição em evento",
			description =
					"Cancela uma inscrição confirmada liberando a vaga sob lock do evento. Permitido ao "
							+ "dono da inscrição, ao organizador do evento ou ADMIN.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> cancelRegistration(
			@PathVariable UUID eventId,
			@PathVariable UUID registrationId,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		registrationService.cancel(eventId, registrationId, callerId);
		return ResponseEntity.noContent().build();
	}
}
