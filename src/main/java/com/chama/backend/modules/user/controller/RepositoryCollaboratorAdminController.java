package com.chama.backend.modules.user.controller;

import com.chama.backend.core.config.OpenApiConfig;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.auth.dto.AuthResponse;
import com.chama.backend.modules.user.dto.ActivateCollaboratorAdminRequest;
import com.chama.backend.modules.user.dto.LinkCollaboratorUserRequest;
import com.chama.backend.modules.user.dto.RepositoryCollaboratorResponse;
import com.chama.backend.modules.user.service.RepositoryCollaboratorAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints administrativos da allowlist de colaboradores oficiais do repositório com acesso ADMIN
 * total à plataforma.
 */
@RestController
@RequestMapping("/api/v1/admin/collaborators")
@Tag(
		name = "Administração de Colaboradores",
		description =
				"Ativação segura e vínculo de contas ADMIN vinculadas à allowlist oficial de "
						+ "colaboradores do repositório (V9).")
public class RepositoryCollaboratorAdminController {

	private final RepositoryCollaboratorAdminService collaboratorAdminService;

	public RepositoryCollaboratorAdminController(
			RepositoryCollaboratorAdminService collaboratorAdminService) {
		this.collaboratorAdminService = collaboratorAdminService;
	}

	/**
	 * Ativa a conta administrativa de um colaborador registrado na tabela repository_collaborators
	 * mediante token de bootstrap configurado em variável de ambiente.
	 */
	@PostMapping("/activate")
	@Operation(
			summary = "Ativar conta ADMIN de colaborador oficial",
			description =
					"Provisiona a conta ADMIN para um GitHub username registrado na allowlist "
							+ "repository_collaborators mediante COLLABORATOR_BOOTSTRAP_TOKEN (fail-closed quando "
							+ "vazio, comparação em tempo constante e rate limit por IP).")
	public ResponseEntity<AuthResponse> activate(
			@Valid @RequestBody ActivateCollaboratorAdminRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(collaboratorAdminService.activateCollaborator(request));
	}

	/** Lista todos os colaboradores registrados na allowlist oficial do repositório (ADMIN). */
	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Listar colaboradores oficiais do repositório (ADMIN)",
			description =
					"Retorna todos os colaboradores presentes na allowlist V9 e o respectivo status de "
							+ "ativação na plataforma.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<List<RepositoryCollaboratorResponse>> list(
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(collaboratorAdminService.listCollaborators(callerId));
	}

	/**
	 * Vincula e promove uma conta existente para ADMIN de um colaborador oficial ainda não ativado.
	 */
	@PostMapping("/{githubUsername}/link-user")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(
			summary = "Vincular e promover conta de colaborador oficial (ADMIN)",
			description =
					"Vincula uma conta já cadastrada (por user_id ou email) a um colaborador da allowlist "
							+ "ainda não ativado, promovendo-a a ADMIN e revogando refresh tokens anteriores.",
			security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME))
	public ResponseEntity<RepositoryCollaboratorResponse> linkExistingUser(
			@PathVariable("githubUsername") String githubUsername,
			@Valid @RequestBody LinkCollaboratorUserRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID callerId = JwtSubjectExtractor.requireUserId(jwt);
		return ResponseEntity.ok(
				collaboratorAdminService.linkExistingUser(githubUsername, request, callerId));
	}
}
