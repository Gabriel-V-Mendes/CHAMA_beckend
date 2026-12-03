package com.chama.backend.modules.user.controller;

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
	 * Autocadastro público deve usar /api/v1/auth/register (estudante com LGPD Art. 14) ou
	 * /api/v1/partner-companies/register (empresa parceira com moderação).
	 */
	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> create(
			@Valid @RequestBody CreateUserRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		userService.createUser(request, callerId);
		return ResponseEntity.noContent().build();
	}

	/** Retorna o perfil completo seguro do usuário autenticado (/usuario). */
	@GetMapping("/me")
	public ResponseEntity<UserProfileResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.getMyProfile(userId));
	}

	/** Exporta em JSON portátil todos os dados pessoais do titular autenticado (LGPD Art. 18, V). */
	@GetMapping("/me/export")
	public ResponseEntity<UserDataExportResponse> exportMe(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.exportMyData(userId));
	}

	/** Atualiza dados editáveis do próprio perfil (/usuario). */
	@PatchMapping("/me")
	public ResponseEntity<UserProfileResponse> updateMe(
			@Valid @RequestBody UpdateUserProfileRequest request, @AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.updateMyProfile(userId, request));
	}

	/** Exclui/anonimiza definitivamente a conta do titular conforme LGPD Art. 18. */
	@DeleteMapping("/me")
	public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		userProfileService.deleteMyAccount(userId);
		return ResponseEntity.noContent().build();
	}

	/** Lista as inscrições em eventos do usuário autenticado ("Meus eventos"). */
	@GetMapping("/me/registrations")
	public ResponseEntity<PageResponse<UserEventRegistrationResponse>> listMyRegistrations(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(userProfileService.listMyRegistrations(userId, page, pageSize));
	}

	/** Lista o histórico de tentativas de quiz do usuário autenticado (/usuario). */
	@GetMapping("/me/quiz-attempts")
	public ResponseEntity<PageResponse<UserQuizAttemptSummaryResponse>> listMyQuizAttempts(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize,
			@AuthenticationPrincipal Jwt jwt) {
		UUID userId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(quizService.listUserAttempts(userId, page, pageSize));
	}
}
