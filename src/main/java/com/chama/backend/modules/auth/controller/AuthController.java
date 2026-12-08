package com.chama.backend.modules.auth.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.auth.dto.AuthResponse;
import com.chama.backend.modules.auth.dto.LoginRequest;
import com.chama.backend.modules.auth.dto.RefreshTokenRequest;
import com.chama.backend.modules.auth.dto.RegisterRequest;
import com.chama.backend.modules.auth.dto.UserSummaryResponse;
import com.chama.backend.modules.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST de cadastro, login, renovação de sessão e perfil autenticado. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(
		name = "Autenticação",
		description =
				"Autocadastro público de estudantes (LGPD Art. 14), login, rotação de refresh token, "
						+ "logout e consulta da sessão atual.")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	/** Cadastra um novo estudante e retorna tokens iniciais de acesso. */
	@PostMapping("/register")
	@Operation(
			summary = "Cadastrar estudante e iniciar sessão",
			description =
					"Autocadastro público exclusivo para estudantes (role STUDENT). Valida data de "
							+ "nascimento, aceite dos termos e consentimento de responsável para menores (LGPD "
							+ "Art. 14), cria o student_profile e retorna access_token + refresh_token.")
	public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
	}

	/** Autentica usuário existente com e-mail e senha. */
	@PostMapping("/login")
	@Operation(
			summary = "Autenticar usuário (login)",
			description =
					"Valida e-mail e senha (protegido por rate limit por IP) e retorna par de tokens JWT "
							+ "(access_token e refresh_token) junto ao resumo do usuário.")
	public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
		return ResponseEntity.ok(authService.login(request));
	}

	/** Rotaciona o refresh token e emite um novo par de tokens. */
	@PostMapping("/refresh")
	@Operation(
			summary = "Renovar sessão (rotação de refresh token)",
			description =
					"Invalida o refresh_token anterior sob lock pessimista e emite um novo par de tokens. "
							+ "Detecta reuso de token revogado encerrando sessões comprometidas.")
	public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
		return ResponseEntity.ok(authService.refresh(request));
	}

	/** Revoga o refresh token informado encerrando a sessão correspondente. */
	@PostMapping("/logout")
	@Operation(
			summary = "Encerrar sessão (logout)",
			description = "Revoga o refresh_token enviado encerrando a sessão correspondente.")
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
		authService.logout(request);
		return ResponseEntity.noContent().build();
	}

	/** Retorna os dados seguros do usuário autenticado pelo JWT. */
	@GetMapping("/me")
	@Operation(
			summary = "Consultar resumo do usuário autenticado",
			description = "Retorna dados resumidos da sessão atual a partir do token Bearer JWT.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<UserSummaryResponse> me(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(authService.getCurrentUser(userId));
	}
}
