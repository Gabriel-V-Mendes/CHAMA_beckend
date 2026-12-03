package com.chama.backend.modules.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.StudentProfileRepository;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

/** Testes de integração end-to-end para criação de usuário (POST /api/v1/users) e login integrado. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private EventRegistrationRepository eventRegistrationRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private StudentProfileRepository studentProfileRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	private String adminToken;

	@BeforeEach
	void cleanDatabase() {
		eventRegistrationRepository.deleteAll();
		eventRepository.deleteAll();
		refreshTokenRepository.deleteAll();
		studentProfileRepository.deleteAll();
		userRepository.deleteAll();

		User admin =
				userRepository.saveAndFlush(
						new User(
								"Admin CHAMA",
								"admin.setup@chama.org",
								passwordEncoder.encode("ChamaAdmin@2026!"),
								"Porto Alegre",
								UserRole.ADMIN,
								"2026-11",
								Instant.now()));
		adminToken = jwtTokenService.generateAccessToken(admin, Instant.now());
	}

	/** Garante bloqueio LGPD/BFLA: anônimo (401) e não-admin (403) não podem criar contas via POST /api/v1/users. */
	@Test
	void shouldBlockAnonymousAndNonAdminAccessToCreateUser() throws Exception {
		String body =
				"""
				{
				  "full_name": "Tentativa Bypass",
				  "email": "bypass@exemplo.org",
				  "password": "Chama@2026Strong",
				  "role": "partner"
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.10"))
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

		User student =
				userRepository.saveAndFlush(
						new User(
								"Estudante",
								"estudante.bloqueado@chama.org",
								passwordEncoder.encode("Chama@2026Strong"),
								"Recife",
								UserRole.STUDENT,
								"2026-11",
								Instant.now()));
		String studentToken = jwtTokenService.generateAccessToken(student, Instant.now());

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.11"))
								.header("Authorization", "Bearer " + studentToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	/** Cria usuário com todos os campos, valida 204, hash BCrypt, xp=0, created_at==updated_at e login. */
	@Test
	void shouldCreateUserReturning204AndAllowSubsequentLoginAndMe() throws Exception {
		String createBody =
				"""
				{
				  "full_name": "Gabriel Mendes",
				  "email": "Gabriel.Mendes@Exemplo.org",
				  "password": "Chama@2026Strong",
				  "bio": "Estudante de engenharia de software",
				  "city": "Belo Horizonte",
				  "state_uf": "mg",
				  "role": "student"
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.1"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(createBody))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().exists("X-Request-Id"));

		User persisted = userRepository.findByEmailIgnoreCase("gabriel.mendes@exemplo.org").orElseThrow();
		assertThat(persisted.getFullName()).isEqualTo("Gabriel Mendes");
		assertThat(persisted.getEmail()).isEqualTo("gabriel.mendes@exemplo.org");
		assertThat(persisted.getPasswordHash()).isNotEqualTo("Chama@2026Strong");
		assertThat(persisted.getPasswordHash()).startsWith("$2a$12$");
		assertThat(passwordEncoder.matches("Chama@2026Strong", persisted.getPasswordHash())).isTrue();
		assertThat(persisted.getBio()).isEqualTo("Estudante de engenharia de software");
		assertThat(persisted.getCity()).isEqualTo("Belo Horizonte");
		assertThat(persisted.getStateUf()).isEqualTo("MG");
		assertThat(persisted.getRole()).isEqualTo(UserRole.STUDENT);
		assertThat(persisted.getXpTotal()).isZero();
		assertThat(persisted.getEmailVerifiedAt()).isNull();
		assertThat(persisted.getCreatedAt()).isNotNull();
		assertThat(persisted.getUpdatedAt()).isEqualTo(persisted.getCreatedAt());

		// Usuário criado via POST /api/v1/users consegue autenticar em POST /api/v1/auth/login e consultar /me.
		String loginBody =
				"""
				{
				  "email": "gabriel.mendes@exemplo.org",
				  "password": "Chama@2026Strong"
				}
				""";

		MvcResult loginResult =
				mockMvc
						.perform(
								post("/api/v1/auth/login")
										.with(remoteIp("10.20.0.2"))
										.contentType(MediaType.APPLICATION_JSON)
										.content(loginBody))
						.andExpect(status().isOk())
						.andExpect(jsonPath("$.access_token").isNotEmpty())
						.andExpect(jsonPath("$.user.full_name").value("Gabriel Mendes"))
						.andExpect(jsonPath("$.user.city").value("Belo Horizonte"))
						.andExpect(jsonPath("$.user.role").value("student"))
						.andReturn();

		String accessToken =
				jsonMapper
						.readTree(loginResult.getResponse().getContentAsString())
						.get("access_token")
						.asString();

		mockMvc
				.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("gabriel.mendes@exemplo.org"))
				.andExpect(jsonPath("$.full_name").value("Gabriel Mendes"))
				.andExpect(jsonPath("$.city").value("Belo Horizonte"))
				.andExpect(jsonPath("$.role").value("student"));
	}

	/** Permite criação apenas com os campos obrigatórios (bio, city, state_uf omitidos). */
	@Test
	void shouldCreatePartnerWithOnlyRequiredFields() throws Exception {
		String createBody =
				"""
				{
				  "full_name": "ONG Chama Tech",
				  "email": "parceiro@chama.org",
				  "password": "Chama@2026Strong",
				  "role": "partner"
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.3"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(createBody))
				.andExpect(status().isNoContent());

		User persisted = userRepository.findByEmailIgnoreCase("parceiro@chama.org").orElseThrow();
		assertThat(persisted.getRole()).isEqualTo(UserRole.PARTNER);
		assertThat(persisted.getBio()).isNull();
		assertThat(persisted.getCity()).isNull();
		assertThat(persisted.getStateUf()).isNull();
		assertThat(persisted.getXpTotal()).isZero();
		assertThat(persisted.getEmailVerifiedAt()).isNull();
		assertThat(persisted.getUpdatedAt()).isEqualTo(persisted.getCreatedAt());
	}

	/** Bloqueia criação de conta com perfil ADMIN pelo endpoint público. */
	@Test
	void shouldRejectAdminRoleCreationWith422() throws Exception {
		String body =
				"""
				{
				  "full_name": "Tentativa Admin",
				  "email": "admin@chama.org",
				  "password": "Chama@2026Strong",
				  "role": "admin"
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.4"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("INVALID_USER_ROLE"));

		assertThat(userRepository.findByEmailIgnoreCase("admin@chama.org")).isEmpty();
	}

	/** Rejeita e-mail duplicado com 409 EMAIL_ALREADY_EXISTS. */
	@Test
	void shouldRejectDuplicateEmailWith409() throws Exception {
		String body =
				"""
				{
				  "full_name": "Carla Souza",
				  "email": "carla@chama.org",
				  "password": "Chama@2026Strong",
				  "role": "student"
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.5"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isNoContent());

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.6"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_EXISTS"));
	}

	/** Bloqueia Mass Assignment (ex.: tentar injetar xp_total ou is_active no JSON). */
	@Test
	void shouldRejectMassAssignmentOfXpTotal() throws Exception {
		String body =
				"""
				{
				  "full_name": "Carla Souza",
				  "email": "mass@chama.org",
				  "password": "Chama@2026Strong",
				  "role": "student",
				  "xp_total": 99999
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.7"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
	}

	/** Valida erro 422 para senha fraca ou UF inválida. */
	@Test
	void shouldRejectWeakPasswordAndInvalidStateUf() throws Exception {
		String body =
				"""
				{
				  "full_name": "Ana",
				  "email": "ana@chama.org",
				  "password": "123",
				  "state_uf": "SAO",
				  "role": "student"
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.8"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	/** Garante que o rate limit por IP protege POST /api/v1/users contra abuso. */
	@Test
	void shouldEnforceRateLimitOnUserCreation() throws Exception {
		String invalidBody =
				"""
				{
				  "full_name": "A",
				  "email": "invalido",
				  "password": "123",
				  "role": "student"
				}
				""";

		for (int i = 0; i < 20; i++) {
			mockMvc
					.perform(
							post("/api/v1/users")
									.with(remoteIp("10.20.0.99"))
									.header("Authorization", "Bearer " + adminToken)
									.contentType(MediaType.APPLICATION_JSON)
									.content(invalidBody))
					.andExpect(status().isUnprocessableContent());
		}

		mockMvc
				.perform(
						post("/api/v1/users")
								.with(remoteIp("10.20.0.99"))
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(invalidBody))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.error.code").value("RATE_LIMIT_EXCEEDED"));
	}

	private RequestPostProcessor remoteIp(String ip) {
		return request -> {
			request.setRemoteAddr(ip);
			return request;
		};
	}
}
