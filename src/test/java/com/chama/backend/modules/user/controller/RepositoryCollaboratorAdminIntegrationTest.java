package com.chama.backend.modules.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.content.repository.FaqItemRepository;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.RepositoryCollaborator;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.RepositoryCollaboratorRepository;
import com.chama.backend.modules.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes de integração da allowlist de colaboradores oficiais do repositório no banco de dados,
 * ativação segura como ADMIN, restrição estrita contra não-colaboradores e acesso total à
 * plataforma.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RepositoryCollaboratorAdminIntegrationTest {

	private static final String TEST_BOOTSTRAP_TOKEN =
			"chama-test-collaborator-admin-bootstrap-token-min-32-bytes";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepositoryCollaboratorRepository collaboratorRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private EventRegistrationRepository eventRegistrationRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private FaqItemRepository faqItemRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	@AfterEach
	void cleanUpTestState() {
		for (RepositoryCollaborator collab : collaboratorRepository.findAll()) {
			if (collab.getUser() != null) {
				collab.unlinkUser();
				collaboratorRepository.saveAndFlush(collab);
			}
		}
		eventRegistrationRepository.deleteAll();
		eventRepository.deleteAll();
		refreshTokenRepository.deleteAll();
		userRepository.deleteAll();
	}

	/**
	 * A migração V9 deve registrar estritamente os 4 colaboradores ativos do repositório com flags
	 * is_repo_collaborator = true e is_platform_admin = true.
	 */
	@Test
	void shouldSeedStrictlyTheFourActiveRepositoryCollaboratorsInDatabase() {
		List<RepositoryCollaborator> collaborators =
				collaboratorRepository.findAllByOrderByGithubUsernameAsc();

		assertThat(collaborators)
				.extracting(RepositoryCollaborator::getGithubUsername)
				.containsExactly("Gabriel-V-Mendes", "Galmreis", "Montews", "akaMaverick");

		assertThat(collaborators)
				.allSatisfy(
						collab -> {
							assertThat(collab.isRepoCollaborator()).isTrue();
							assertThat(collab.isPlatformAdmin()).isTrue();
							assertThat(collab.isActive()).isTrue();
							assertThat(collab.getRepositoryFullName())
									.isEqualTo("Gabriel-V-Mendes/CHAMA_beckend");
						});
	}

	/**
	 * Colaborador registrado ativa sua conta ADMIN com flag is_repo_collaborator = true e recebe
	 * acesso total à plataforma (colaboradores, usuários, conteúdo, eventos e inscrições).
	 */
	@Test
	void shouldActivateRegisteredCollaboratorAndGrantFullPlatformAdminAccess() throws Exception {
		String activateBody =
				"""
				{
				  "github_username": "Gabriel-V-Mendes",
				  "email": "gabriel.collab.admin@chama.org",
				  "password": "CollabAdmin#2026!Strong",
				  "terms_version": "2026-11",
				  "bootstrap_token": "%s"
				}
				"""
						.formatted(TEST_BOOTSTRAP_TOKEN);

		String activationJson =
				mockMvc
						.perform(
								post("/api/v1/admin/collaborators/activate")
										.contentType(MediaType.APPLICATION_JSON)
										.content(activateBody))
						.andExpect(status().isCreated())
						.andExpect(jsonPath("$.token_type").value("Bearer"))
						.andExpect(jsonPath("$.user.role").value("admin"))
						.andExpect(jsonPath("$.user.is_repo_collaborator").value(true))
						.andReturn()
						.getResponse()
						.getContentAsString();

		String adminToken = JsonPath.read(activationJson, "$.access_token");
		String adminUserId = JsonPath.read(activationJson, "$.user.id");

		// Confirma persistência da flag no banco de dados
		User persisted = userRepository.findById(UUID.fromString(adminUserId)).orElseThrow();
		assertThat(persisted.getRole()).isEqualTo(UserRole.ADMIN);
		assertThat(persisted.isRepoCollaborator()).isTrue();
		assertThat(persisted.getGithubUserId()).isEqualTo(147349102L);
		assertThat(persisted.getGithubUsername()).isEqualTo("Gabriel-V-Mendes");

		// Confirma /api/v1/users/me expondo a flag de colaborador do repositório
		mockMvc
				.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("admin"))
				.andExpect(jsonPath("$.is_repo_collaborator").value(true))
				.andExpect(jsonPath("$.github_username").value("Gabriel-V-Mendes"));

		// Tentativa de reativar o mesmo colaborador é bloqueada com 409 Conflict
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/activate")
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{
										  "github_username": "gabriel-v-mendes",
										  "email": "outro.email@chama.org",
										  "password": "CollabAdmin#2026!Strong",
										  "terms_version": "2026-11",
										  "bootstrap_token": "%s"
										}
										"""
												.formatted(TEST_BOOTSTRAP_TOKEN)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("COLLABORATOR_ALREADY_ACTIVATED"));

		// Acesso total: listar colaboradores oficiais, listar usuários, criar conteúdo, criar/publicar/inscrever-se em evento
		mockMvc
				.perform(
						get("/api/v1/admin/collaborators").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4))
				.andExpect(jsonPath("$[0].github_username").value("Gabriel-V-Mendes"))
				.andExpect(jsonPath("$[0].activated").value(true));

		// Conta inativa (is_active = false, deleted_at IS NULL) não deve aparecer em GET /api/v1/users
		UUID inactiveId = UUID.randomUUID();
		jdbcTemplate.update(
				"""
				INSERT INTO users (id, full_name, email, password_hash, role, is_repo_collaborator, is_active, xp_total, created_at, updated_at)
				VALUES (?, 'Usuario Inativo', 'inativo@chama.org', 'hash', 'STUDENT', FALSE, FALSE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
				""",
				inactiveId);

		mockMvc
				.perform(get("/api/v1/users").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1));

		mockMvc
				.perform(
						get("/api/v1/users?role=admin").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].is_repo_collaborator").value(true));

		mockMvc
				.perform(
						get("/api/v1/partner-companies/admin")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk());

		mockMvc
				.perform(
						get("/api/v1/contact-messages").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk());

		String faqResponse =
				mockMvc
						.perform(
								post("/api/v1/faqs")
										.header("Authorization", "Bearer " + adminToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												"""
												{
												  "category": "Admin",
												  "question": "Colaboradores oficiais têm acesso total?",
												  "answer": "Sim, todos os colaboradores ativos registrados no repositório possuem perfil ADMIN.",
												  "display_order": 99
												}
												"""))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String createdFaqId = JsonPath.read(faqResponse, "$.id");
		faqItemRepository.deleteById(UUID.fromString(createdFaqId));

		Instant startsAt = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		Instant endsAt = startsAt.plus(2, ChronoUnit.HOURS);
		String createdEventJson =
				mockMvc
						.perform(
								post("/api/v1/events")
										.header("Authorization", "Bearer " + adminToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												"""
												{
												  "title": "Workshop Administrativo CHAMA",
												  "description": "Evento criado por colaborador oficial do repositório.",
												  "category": "workshop",
												  "modality": "online",
												  "online_url": "https://meet.chama.org/admin-workshop",
												  "starts_at": "%s",
												  "ends_at": "%s",
												  "capacity": 20
												}
												"""
														.formatted(startsAt, endsAt)))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String eventId = JsonPath.read(createdEventJson, "$.id");

		mockMvc
				.perform(
						post("/api/v1/events/{id}/publish", eventId)
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("published"));

		// ADMIN também pode se inscrever em evento publicado (acesso total à plataforma)
		mockMvc
				.perform(
						post("/api/v1/events/{id}/registrations", eventId)
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("confirmed"));
	}

	/**
	 * Usuários que NÃO são colaboradores ativos do repositório (inclusive convites expirados ou
	 * logins externos) são estritamente bloqueados na ativação administrativa.
	 */
	@Test
	void shouldStrictlyRejectNonRepositoryCollaboratorsAndInvalidBootstrapTokens() throws Exception {
		// Convite expirado (Fab-ne) não pode receber acesso admin
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/activate")
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{
										  "github_username": "Fab-ne",
										  "email": "fabne.externo@example.com",
										  "password": "ExternalUser#2026!Strong",
										  "terms_version": "2026-11",
										  "bootstrap_token": "%s"
										}
										"""
												.formatted(TEST_BOOTSTRAP_TOKEN)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("NOT_REPOSITORY_COLLABORATOR"));

		// Qualquer login aleatório é rejeitado
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/activate")
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{
										  "github_username": "usuario-externo-nao-colaborador",
										  "email": "externo@example.com",
										  "password": "ExternalUser#2026!Strong",
										  "terms_version": "2026-11",
										  "bootstrap_token": "%s"
										}
										"""
												.formatted(TEST_BOOTSTRAP_TOKEN)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("NOT_REPOSITORY_COLLABORATOR"));

		// Token de bootstrap inválido é rejeitado mesmo para um colaborador válido
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/activate")
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{
										  "github_username": "Montews",
										  "email": "montews.admin@chama.org",
										  "password": "CollabAdmin#2026!Strong",
										  "terms_version": "2026-11",
										  "bootstrap_token": "token-invalido-com-mais-de-32-caracteres-rejeitado"
										}
										"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("INVALID_BOOTSTRAP_TOKEN"));

		// Versão desatualizada dos termos é rejeitada com 422 OUTDATED_TERMS_VERSION
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/activate")
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{
										  "github_username": "Montews",
										  "email": "montews.admin@chama.org",
										  "password": "CollabAdmin#2026!Strong",
										  "terms_version": "2026-01",
										  "bootstrap_token": "%s"
										}
										"""
												.formatted(TEST_BOOTSTRAP_TOKEN)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("OUTDATED_TERMS_VERSION"));
	}

	/**
	 * Colaborador já ativo pode vincular/promover uma conta existente de outro colaborador oficial
	 * (ex.: Montews), enquanto usuários comuns (STUDENT) recebem 403 nos endpoints admin.
	 */
	@Test
	void shouldAllowActiveCollaboratorToLinkAnotherOfficialCollaboratorAndBlockStudents()
			throws Exception {
		// Ativa Gabriel-V-Mendes como primeiro colaborador ADMIN
		String activationJson =
				mockMvc
						.perform(
								post("/api/v1/admin/collaborators/activate")
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												"""
												{
												  "github_username": "Gabriel-V-Mendes",
												  "email": "gabriel.owner@chama.org",
												  "password": "CollabAdmin#2026!Strong",
												  "terms_version": "2026-11",
												  "bootstrap_token": "%s"
												}
												"""
														.formatted(TEST_BOOTSTRAP_TOKEN)))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String ownerAdminToken = JsonPath.read(activationJson, "$.access_token");

		// Cria conta comum que pertence ao colaborador Montews
		User montewsAccount =
				userRepository.saveAndFlush(
						new User(
								"Matheus",
								"matheus.montews@chama.org",
								"$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
								null,
								"Recife",
								"PE",
								UserRole.STUDENT));
		String studentToken = jwtTokenService.generateAccessToken(montewsAccount, Instant.now());

		// Antes da promoção, STUDENT não acessa rotas administrativas
		mockMvc
				.perform(
						get("/api/v1/admin/collaborators").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isForbidden());
		mockMvc
				.perform(get("/api/v1/users").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isForbidden());

		// Colaborador ativo vincula e promove a conta de Montews (que está na allowlist)
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/Montews/link-user")
								.header("Authorization", "Bearer " + ownerAdminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{ "user_id": "%s" }
										"""
												.formatted(montewsAccount.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.github_username").value("Montews"))
				.andExpect(jsonPath("$.activated").value(true))
				.andExpect(jsonPath("$.linked_user_id").value(montewsAccount.getId().toString()));

		User promoted = userRepository.findById(montewsAccount.getId()).orElseThrow();
		assertThat(promoted.getRole()).isEqualTo(UserRole.ADMIN);
		assertThat(promoted.isRepoCollaborator()).isTrue();
		assertThat(promoted.getGithubUserId()).isEqualTo(76413565L);

		// Tentar vincular um usuário a um login que NÃO está na allowlist falha com 403
		User outsider =
				userRepository.saveAndFlush(
						new User(
								"Externo",
								"externo.link@chama.org",
								"$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
								null,
								"Recife",
								"PE",
								UserRole.STUDENT));

		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/usuario-fora-do-repo/link-user")
								.header("Authorization", "Bearer " + ownerAdminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{ "user_id": "%s" }
										"""
												.formatted(outsider.getId())))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("NOT_REPOSITORY_COLLABORATOR"));
	}

	/**
	 * Permite vincular e promover uma conta existente de colaborador oficial informando apenas o
	 * e-mail (case-insensitive), rejeitando payloads ambíguos, vazios ou inválidos com 422.
	 */
	@Test
	void shouldLinkAndPromoteExistingAccountByEmailAndValidateTargetPayload() throws Exception {
		String activationJson =
				mockMvc
						.perform(
								post("/api/v1/admin/collaborators/activate")
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												"""
												{
												  "github_username": "Gabriel-V-Mendes",
												  "email": "gabriel.email.link@chama.org",
												  "password": "CollabAdmin#2026!Strong",
												  "terms_version": "2026-11",
												  "bootstrap_token": "%s"
												}
												"""
														.formatted(TEST_BOOTSTRAP_TOKEN)))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String ownerAdminToken = JsonPath.read(activationJson, "$.access_token");

		User reisAccount =
				userRepository.saveAndFlush(
						new User(
								"Reis",
								"galmreis.test@chama.org",
								"$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
								null,
								"Recife",
								"PE",
								UserRole.STUDENT));

		// Payload vazio deve falhar com 422 VALIDATION_ERROR
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/Galmreis/link-user")
								.header("Authorization", "Bearer " + ownerAdminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content("{}"))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

		// Payload ambíguo (user_id + email simultâneos) deve falhar com 422 VALIDATION_ERROR
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/Galmreis/link-user")
								.header("Authorization", "Bearer " + ownerAdminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{ "user_id": "%s", "email": "galmreis.test@chama.org" }
										"""
												.formatted(reisAccount.getId())))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

		// E-mail inexistente deve retornar 404 USER_NOT_FOUND
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/Galmreis/link-user")
								.header("Authorization", "Bearer " + ownerAdminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{ "email": "inexistente@chama.org" }
										"""))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("USER_NOT_FOUND"));

		// Vínculo por e-mail (com espaços e maiúsculas) promove corretamente para ADMIN
		mockMvc
				.perform(
						post("/api/v1/admin/collaborators/Galmreis/link-user")
								.header("Authorization", "Bearer " + ownerAdminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										"""
										{ "email": "  GALMREIS.TEST@CHAMA.ORG  " }
										"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.github_username").value("Galmreis"))
				.andExpect(jsonPath("$.activated").value(true))
				.andExpect(jsonPath("$.linked_user_id").value(reisAccount.getId().toString()));

		User promoted = userRepository.findById(reisAccount.getId()).orElseThrow();
		assertThat(promoted.getRole()).isEqualTo(UserRole.ADMIN);
		assertThat(promoted.isRepoCollaborator()).isTrue();
		assertThat(promoted.getGithubUserId()).isEqualTo(89349692L);
		assertThat(promoted.getGithubUsername()).isEqualTo("Galmreis");
	}

	/**
	 * Constraints do banco impedem que um usuário fora da allowlist receba is_repo_collaborator =
	 * TRUE ou que um colaborador seja salvo sem role ADMIN.
	 */
	@Test
	void shouldEnforceCollaboratorFlagIntegrityAtDatabaseConstraintLevel() {
		UUID fakeUserId = UUID.randomUUID();
		assertThatThrownBy(
						() ->
								jdbcTemplate.update(
										"""
										INSERT INTO users (id, full_name, email, password_hash, role, is_repo_collaborator, github_user_id, github_username, is_active, xp_total, created_at, updated_at)
										VALUES (?, 'Intruso', 'intruso@example.com', 'hash', 'ADMIN', TRUE, 999999999, 'intruso', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
										""",
										fakeUserId))
				.isInstanceOf(DataIntegrityViolationException.class);

		UUID wrongRoleUserId = UUID.randomUUID();
		assertThatThrownBy(
						() ->
								jdbcTemplate.update(
										"""
										INSERT INTO users (id, full_name, email, password_hash, role, is_repo_collaborator, github_user_id, github_username, is_active, xp_total, created_at, updated_at)
										VALUES (?, 'Nao Admin', 'naoadmin@example.com', 'hash', 'STUDENT', TRUE, 89349692, 'Galmreis', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
										""",
										wrongRoleUserId))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
