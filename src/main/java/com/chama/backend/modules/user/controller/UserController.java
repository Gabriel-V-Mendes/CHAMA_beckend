package com.chama.backend.modules.user.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.event.dto.UserEventRegistrationResponse;
import com.chama.backend.modules.quiz.dto.UserQuizAttemptSummaryResponse;
import com.chama.backend.modules.quiz.service.QuizService;
import com.chama.backend.modules.user.dto.CreateUserRequest;
import com.chama.backend.modules.user.dto.UpdateUserProfileRequest;
import com.chama.backend.modules.user.dto.UserProfileResponse;
import com.chama.backend.modules.user.service.UserProfileService;
import com.chama.backend.modules.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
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
				"Cadastro de usuários, perfil do titular (/usuario), histórico de eventos/quizzes e "
						+ "exclusão conforme LGPD Art. 18.")
public class UserController {

	private final UserService userService;
	private final UserProfileService userProfileService;
	private final QuizService quizService;

	public UserController(
			UserService userService, UserProfileService userProfileService, QuizService quizService) {
		this.userService = userService;
		this.userProfileService = userProfileService;
		this.quizService = quizService;
	}

	/**
	 * Cadastra um novo usuário no banco e retorna 204 No Content em caso de sucesso.
	 *
	 * <p>Esclarecimento sobre o comentário de revisão do @akaMaverick (PR #3): "Só pra entendimento,
	 * qual a diferença entre esse endpoint e o do AuthController?". Diferença: este endpoint realiza o
	 * cadastro geral de usuários permitindo escolher o papel {@code student} ou {@code partner} e
	 * campos de perfil ({@code bio}, {@code state_uf}), retornando {@code 204 No Content} sem emitir
	 * tokens JWT (e será restringido a {@code ADMIN} no endurecimento de segurança seguinte); já
	 * {@code POST /api/v1/auth/register} no {@code AuthController} é o autocadastro exclusivo de
	 * estudantes com validação LGPD Art. 14 (data de nascimento, termos e consentimento de responsável)
	 * retornando {@code 201 Created} com tokens JWT de sessão.
	 */
	@PostMapping
	@Operation(
			summary = "Cadastrar usuário",
			description =
					"Cadastra conta student ou partner (retorna 204 sem emitir tokens JWT). Para "
							+ "autocadastro de estudantes com LGPD Art. 14 e emissão de sessão, utilize "
							+ "POST /api/v1/auth/register; para empresas parceiras, POST /api/v1/partner-companies/register.")
	public ResponseEntity<Void> create(@Valid @RequestBody CreateUserRequest request) {
		userService.createUser(request);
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
					"Anonimiza definitivamente os dados pessoais do titular e revoga todos os refresh tokens ativos.",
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
