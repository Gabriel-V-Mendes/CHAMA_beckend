package com.chama.backend.modules.event.controller;

import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.event.dto.CreateEventRequest;
import com.chama.backend.modules.event.dto.EventRegistrationResponse;
import com.chama.backend.modules.event.dto.EventResponse;
import com.chama.backend.modules.event.service.EventRegistrationService;
import com.chama.backend.modules.event.service.EventService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST do domínio de eventos e inscrições (Spec 02 & Spec 06). */
@RestController
@RequestMapping("/api/v1/events")
public class EventController {

	private final EventService eventService;
	private final EventRegistrationService registrationService;

	public EventController(EventService eventService, EventRegistrationService registrationService) {
		this.eventService = eventService;
		this.registrationService = registrationService;
	}

	@PostMapping
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	public ResponseEntity<EventResponse> create(
			@Valid @RequestBody CreateEventRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID organizerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(eventService.createEvent(request, organizerId));
	}

	/** Publica um evento em rascunho; dono do evento ou ADMIN (verificado no serviço). */
	@PostMapping("/{eventId}/publish")
	@PreAuthorize("hasAnyRole('PARTNER', 'ADMIN')")
	public ResponseEntity<EventResponse> publish(
			@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(eventService.publishEvent(eventId, callerId));
	}

	@PostMapping("/{eventId}/registrations")
	@PreAuthorize("hasRole('STUDENT')")
	public ResponseEntity<EventRegistrationResponse> register(
			@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(registrationService.register(eventId, userId));
	}

	/** Dono da inscrição, organizador do evento ou ADMIN (verificado no serviço). */
	@DeleteMapping("/{eventId}/registrations/{registrationId}")
	@PreAuthorize("hasAnyRole('STUDENT', 'PARTNER', 'ADMIN')")
	public ResponseEntity<Void> cancelRegistration(
			@PathVariable UUID eventId,
			@PathVariable UUID registrationId,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		registrationService.cancel(eventId, registrationId, callerId);
		return ResponseEntity.noContent().build();
	}
}
