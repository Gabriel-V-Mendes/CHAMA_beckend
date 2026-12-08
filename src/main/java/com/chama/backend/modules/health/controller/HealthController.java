package com.chama.backend.modules.health.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.sql.Connection;
import java.time.Instant;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints de verificação de disponibilidade (liveness/readiness) da aplicação. */
@RestController
@Tag(
		name = "Saúde da Aplicação",
		description = "Sondas públicas de liveness, readiness com verificação de banco e health legado.")
public class HealthController {

	private static final Logger log = LoggerFactory.getLogger(HealthController.class);

	private final DataSource dataSource;

	public HealthController(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	/** Confirma que o processo da aplicação está ativo (liveness probe). */
	@GetMapping("/health/live")
	@Operation(
			summary = "Verificar liveness da aplicação",
			description = "Confirma que o processo HTTP da aplicação está respondendo.")
	public ResponseEntity<LivenessResponse> live() {
		return ResponseEntity.ok(new LivenessResponse("UP", "liveness", Instant.now().toString()));
	}

	/** Verifica conectividade real com o PostgreSQL antes de aceitar tráfego (readiness probe). */
	@GetMapping("/health/ready")
	@Operation(
			summary = "Verificar readiness e conectividade com o banco",
			description =
					"Testa uma conexão real com o banco de dados JDBC antes de marcar a instância pronta "
							+ "para tráfego.")
	public ResponseEntity<ReadinessResponse> ready() {
		try (Connection connection = dataSource.getConnection()) {
			if (connection.isValid(2)) {
				return ResponseEntity.ok(new ReadinessResponse("UP", "UP", Instant.now().toString()));
			}
		} catch (Exception ex) {
			// Registra apenas a classe da exceção sem vazar credenciais ou URL JDBC (inclusive falhas runtime do pool).
			log.warn(
					"Readiness check falhou ao validar conexão JDBC [exception={}]",
					ex.getClass().getSimpleName());
		}
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
				.body(new ReadinessResponse("DOWN", "DOWN", Instant.now().toString()));
	}

	/** Endpoint legado mantido para compatibilidade com verificações iniciais. */
	@GetMapping("/api/health")
	@Operation(
			summary = "Consultar health legado",
			description = "Endpoint legado mantido por compatibilidade com verificações iniciais.")
	public ResponseEntity<LegacyHealthResponse> legacyHealth() {
		return ResponseEntity.ok(
				new LegacyHealthResponse("UP", "chama-backend", Instant.now().toString()));
	}

	public record LivenessResponse(String status, String check, String timestamp) {}

	public record ReadinessResponse(String status, String database, String timestamp) {}

	public record LegacyHealthResponse(String status, String service, String timestamp) {}
}
