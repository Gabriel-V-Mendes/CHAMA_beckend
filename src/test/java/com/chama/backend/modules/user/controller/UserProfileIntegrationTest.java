package com.chama.backend.modules.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.auth.model.RefreshToken;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.event.model.Event;
import com.chama.backend.modules.event.model.EventCategory;
import com.chama.backend.modules.event.model.EventModality;
import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.model.RegistrationStatus;
import com.chama.backend.modules.event.repository.EventRegistrationRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.StudentProfile;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.StudentProfileRepository;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Testes de integração da área "Minha conta" (/usuario): perfil, inscrições e exclusão LGPD. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserProfileIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private StudentProfileRepository studentProfileRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private EventRegistrationRepository registrationRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	private User student;
	private String studentToken;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		student =
				userRepository.saveAndFlush(
						new User(
								"Ana Clara",
								"ana-" + UUID.randomUUID() + "@chama.org",
								"hash",
								"Porto Alegre",
								UserRole.STUDENT,
								"2026-11",
								Instant.now()));
		studentProfileRepository.saveAndFlush(
				new StudentProfile(
						student, "Ana Clara", LocalDate.of(2007, 5, 10), "Restinga", "Porto Alegre", null));
		studentToken = jwtTokenService.generateAccessToken(student, Instant.now());
	}

	@AfterEach
	void cleanDatabase() {
		registrationRepository.deleteAll();
		eventRepository.deleteAll();
		refreshTokenRepository.deleteAll();
		studentProfileRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Retorna e atualiza o perfil do usuário autenticado bloqueando Mass Assignment e URLs inseguras. */
	@Test
	void shouldReadAndUpdateOwnProfileSafely() throws Exception {
		mockMvc
				.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.full_name").value("Ana Clara"))
				.andExpect(jsonPath("$.neighborhood").value("Restinga"))
				.andExpect(jsonPath("$.xp_total").value(0));

		String validUpdate =
				"""
				{
				  "full_name": "Ana Clara Silva",
				  "bio": "Apaixonada por hackathons",
				  "city": "Porto Alegre",
				  "state_uf": "rs",
				  "neighborhood": "Partenon",
				  "avatar_url": "https://cdn.example.org/avatars/ana.jpg"
				}
				""";

		mockMvc
				.perform(
						patch("/api/v1/users/me")
								.header("Authorization", "Bearer " + studentToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(validUpdate))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.full_name").value("Ana Clara Silva"))
				.andExpect(jsonPath("$.state_uf").value("RS"))
				.andExpect(jsonPath("$.neighborhood").value("Partenon"))
				.andExpect(jsonPath("$.avatar_url").value("https://cdn.example.org/avatars/ana.jpg"));

		// Omitir city no PATCH não deve gravar users.city = null em dessincronia com student_profiles
		mockMvc
				.perform(
						patch("/api/v1/users/me")
								.header("Authorization", "Bearer " + studentToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content("""
										{ "full_name": "Ana Clara Silva", "bio": "Bio atualizada" }
										"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.city").value("Porto Alegre"));
		assertThat(userRepository.findById(student.getId()).orElseThrow().getCity())
				.isEqualTo("Porto Alegre");

		// Regressão Mass Assignment: não permite alterar role ou xp_total
		String massAssignment =
				"""
				{
				  "full_name": "Ana Clara Silva",
				  "role": "admin"
				}
				""";
		mockMvc
				.perform(
						patch("/api/v1/users/me")
								.header("Authorization", "Bearer " + studentToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(massAssignment))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));

		// Regressão XSS/SSRF no avatar_url
		String unsafeAvatar =
				"""
				{
				  "full_name": "Ana Clara Silva",
				  "avatar_url": "javascript:alert(1)"
				}
				""";
		mockMvc
				.perform(
						patch("/api/v1/users/me")
								.header("Authorization", "Bearer " + studentToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(unsafeAvatar))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	/** Lista as inscrições do usuário na seção "Meus eventos". */
	@Test
	void shouldListAuthenticatedUsersEventRegistrations() throws Exception {
		User partner =
				userRepository.saveAndFlush(
						new User(
								"Parceiro",
								"partner-" + UUID.randomUUID() + "@chama.org",
								"hash",
								"Porto Alegre",
								UserRole.PARTNER,
								"2026-11",
								Instant.now()));
		Instant startsAt = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		Event event =
				new Event(
						partner,
						"Hackathon CHAMA",
						"Descrição.",
						EventCategory.HACKATHON,
						EventModality.PRESENCIAL,
						"Porto Alegre",
						"RS",
						null,
						null,
						startsAt,
						startsAt.plus(4, ChronoUnit.HOURS),
						null,
						50);
		event.publish();
		event = eventRepository.saveAndFlush(event);
		registrationRepository.saveAndFlush(new EventRegistration(event, student, Instant.now()));

		mockMvc
				.perform(
						get("/api/v1/users/me/registrations")
								.header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].event_title").value("Hackathon CHAMA"))
				.andExpect(jsonPath("$.items[0].status").value("confirmed"));
	}

	/** Regressão LGPD Art. 18, V: GET /users/me/export retorna pacote portátil completo sem vazar hashes. */
	@Test
	void shouldExportOwnPersonalDataPortablyWithoutSecrets() throws Exception {
		mockMvc
				.perform(get("/api/v1/users/me/export").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.exported_at").isNotEmpty())
				.andExpect(jsonPath("$.profile.email").value(student.getEmail()))
				.andExpect(jsonPath("$.legal_consent.terms_version").value("2026-11"))
				.andExpect(jsonPath("$.student_profile.birth_date").value("2007-05-10"))
				.andExpect(jsonPath("$.event_registrations").isArray())
				.andExpect(jsonPath("$.quiz_attempts").isArray())
				.andExpect(jsonPath("$.profile.password_hash").doesNotExist());
	}

	/** Regressão LGPD Art. 14 & 18: DELETE /users/me anonimiza User, StudentProfile, cancela inscrições futuras e revoga tokens. */
	@Test
	void shouldAnonymizeAccountAndRevokeTokensOnDeleteMe() throws Exception {
		RefreshToken token =
				refreshTokenRepository.saveAndFlush(
						new RefreshToken(
								student,
								jwtTokenService.hashToken("token-ativo-" + UUID.randomUUID()),
								Instant.now().plus(7, ChronoUnit.DAYS)));

		User partner =
				userRepository.saveAndFlush(
						new User(
								"Organizador",
								"org-del-" + UUID.randomUUID() + "@chama.org",
								"hash",
								"Porto Alegre",
								UserRole.PARTNER,
								"2026-11",
								Instant.now()));
		Instant futureStart = Instant.now().plus(12, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		Event futureEvent =
				new Event(
						partner,
						"Oficina Futura",
						"Vaga deve ser liberada na exclusão LGPD.",
						EventCategory.WORKSHOP,
						EventModality.ONLINE,
						null,
						null,
						null,
						"https://meet.example.org/oficina",
						futureStart,
						futureStart.plus(2, ChronoUnit.HOURS),
						null,
						10);
		futureEvent.publish();
		futureEvent = eventRepository.saveAndFlush(futureEvent);
		EventRegistration futureRegistration =
				registrationRepository.saveAndFlush(new EventRegistration(futureEvent, student, Instant.now()));

		mockMvc
				.perform(delete("/api/v1/users/me").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isNoContent());

		User updated = userRepository.findById(student.getId()).orElseThrow();
		assertThat(updated.isActive()).isFalse();
		assertThat(updated.getDeletedAt()).isNotNull();
		assertThat(updated.getFullName()).isEqualTo("Usuário anonimizado");
		assertThat(updated.getEmail()).endsWith("@anonymized.invalid");
		assertThat(updated.getPasswordHash()).isEqualTo("!ANONYMIZED!");

		StudentProfile anonymizedProfile =
				studentProfileRepository.findByUserId(student.getId()).orElseThrow();
		assertThat(anonymizedProfile.getFullName()).isEqualTo("Usuário anonimizado");
		assertThat(anonymizedProfile.getBirthDate()).isEqualTo(LocalDate.of(1900, 1, 1));
		assertThat(anonymizedProfile.getGuardianConsentAt()).isNull();
		assertThat(anonymizedProfile.getNeighborhood()).isNull();

		EventRegistration cancelledRegistration =
				registrationRepository.findById(futureRegistration.getId()).orElseThrow();
		assertThat(cancelledRegistration.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
		assertThat(cancelledRegistration.getCancelledAt()).isNotNull();

		RefreshToken revokedToken = refreshTokenRepository.findById(token.getId()).orElseThrow();
		assertThat(revokedToken.getRevokedAt()).isNotNull();

		mockMvc
				.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + studentToken))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
	}
}
