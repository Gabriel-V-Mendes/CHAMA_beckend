package com.chama.backend.modules.user.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.event.dto.UserEventRegistrationResponse;
import com.chama.backend.modules.quiz.dto.UserQuizAttemptSummaryResponse;
import com.chama.backend.modules.quiz.service.QuizService;
import com.chama.backend.modules.user.dto.CreateUserRequest;
import com.chama.backend.modules.user.dto.UpdateUserProfileRequest;
import com.chama.backend.modules.user.dto.UserAdminSummaryResponse;
import com.chama.backend.modules.user.dto.UserDataExportResponse;
import com.chama.backend.modules.user.dto.UserProfileResponse;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.service.RepositoryCollaboratorAdminService;
import com.chama.backend.modules.user.service.UserProfileService;
import com.chama.backend.modules.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST do domínio de usuários e área "Minha conta" (/usuario). */
@RestController
@RequestMapping("/api/v1/users")
@Tag(
		name = "Usuários",
		description =
				"Gestão administrativa de contas, perfil do titular (/usuario), exportação e exclusão "
						+ "conforme LGPD Art. 18.")
public class UserController {

	private final UserService userService;
	private final UserProfileService userProfileService;
	private final QuizService quizService;
	private final RepositoryCollaboratorAdminService collaboratorAdminService;

	public UserController(
			UserService userService,
			UserProfileService userProfileService,
			QuizService quizService,
			RepositoryCollaboratorAdminService collaboratorAdminService) {
		this.userService = userService;
		this.userProfileService = userProfileService;
		this.quizService = quizService;
		this.collaboratorAdminService = collaboratorAdminService;
	}

	/** Lista paginada de usuários ativos da plataforma para gestão administrativa (ADMIN). */
	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Listar usuários ativos (ADMIN)",
			description =
					"Retorna de forma paginada os usuários ativos da plataforma sem expor credenciais, com "
							+ "filtro opcional por papel (student, partner ou admin).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<UserAdminSummaryResponse>> listAll(
			@RequestParam(name = "role", required = false) UserRole role,
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(collaboratorAdminService.listUsers(callerId, role, page, pageSize));
	}

	/**
	 * Cadastra um novo usuário administrativamente (ADMIN) e retorna 204 No Content.
	 *
	 * <p>Esclarecimento sobre o comentário de revisão do @akaMaverick (PR #3): "Só pra entendimento,
	 * qual a diferença entre esse endpoint e o do AuthController?". Diferença: este endpoint é de
	 * criação administrativa (exclusivo ADMIN, retorna 204 sem emitir JWT, permite escolher role
	 * student ou partner e campos de perfil como bio/state_uf); já POST /api/v1/auth/register é o
	 * autocadastro público exclusivo de estudantes com validação LGPD Art. 14 (data de nascimento,
	 * termos e consentimento de responsável) retornando 201 Created com tokens JWT. Para empresas
	 * parceiras, o autocadastro público usa POST /api/v1/partner-companies/register.
	 */
	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Criar usuário administrativamente (ADMIN)",
			description =
					"Cria conta student ou partner diretamente por um administrador (retorna 204 sem emitir "
							+ "tokens JWT). Autocadastro público deve usar /api/v1/auth/register (estudantes) ou "
							+ "/api/v1/partner-companies/register (empresas parceiras).",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> create(
			@Valid @RequestBody CreateUserRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		userService.createUser(request, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Retorna o perfil completo seguro do usuário autenticado (/usuario). */
	@GetMapping("/me")
	@Operation(
			summary = "Consultar meu perfil",
			description = "Retorna os dados seguros do usuário autenticado para a página /usuario.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<UserProfileResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.getMyProfile(userId));
	}

	/** Exporta em JSON portátil todos os dados pessoais do titular autenticado (LGPD Art. 18, V). */
	@GetMapping("/me/export")
	@Operation(
			summary = "Exportar meus dados pessoais (LGPD Art. 18, V)",
			description =
					"Gera exportação portátil em JSON contendo perfil, inscrições em eventos, tentativas de "
							+ "quizzes e dados mascarados de empresa parceira do titular autenticado.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<UserDataExportResponse> exportMe(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.exportMyData(userId));
	}

	/** Atualiza dados editáveis do próprio perfil (/usuario). */
	@PatchMapping("/me")
	@Operation(
			summary = "Atualizar meu perfil",
			description =
					"Atualiza campos editáveis do titular autenticado (nome, bio, cidade, UF, bairro, avatar). "
							+ "Campos privilegiados como role ou xp_total são rejeitados.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<UserProfileResponse> updateMe(
			@Valid @RequestBody UpdateUserProfileRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.updateMyProfile(userId, request));
	}

	/** Exclui/anonimiza definitivamente a conta do titular conforme LGPD Art. 18. */
	@DeleteMapping("/me")
	@Operation(
			summary = "Excluir e anonimizar minha conta (LGPD Art. 18)",
			description =
					"Anonimiza definitivamente os dados pessoais do titular, desvincula empresa/colaborador "
							+ "quando aplicável e revoga todos os refresh tokens ativos.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		userProfileService.deleteMyAccount(userId);
		return ResponseEntity.noContent().build();
	}

	/** Lista as inscrições em eventos do usuário autenticado ("Meus eventos"). */
	@GetMapping("/me/registrations")
	@Operation(
			summary = "Listar minhas inscrições em eventos",
			description = "Retorna de forma paginada as inscrições em eventos do usuário autenticado.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<UserEventRegistrationResponse>> listMyRegistrations(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.listMyRegistrations(userId, page, pageSize));
	}

	/** Lista o histórico de tentativas de quiz do usuário autenticado (/usuario). */
	@GetMapping("/me/quiz-attempts")
	@Operation(
			summary = "Listar meu histórico de quizzes",
			description =
					"Retorna de forma paginada as tentativas de quizzes registradas pelo usuário autenticado.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<PageResponse<UserQuizAttemptSummaryResponse>> listMyQuizAttempts(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(quizService.listUserAttempts(userId, page, pageSize));
	}
}
