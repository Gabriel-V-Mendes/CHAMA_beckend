package com.chama.backend.modules.quiz.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.quiz.repository.QuizAttemptRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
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

/** Testes de integração dos quizzes interativos (/quizzes) e histórico de tentativas (/usuario). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuizIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private QuizAttemptRepository attemptRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		attemptRepository.deleteAll();
		userRepository.deleteAll();
	}

	/** Lista quizzes oficiais e garante que o gabarito (is_correct) nunca vaza antes do envio. */
	@Test
	void shouldListQuizzesAndHideAnswerKeyOnDetail() throws Exception {
		mockMvc
				.perform(get("/api/v1/quizzes"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].slug").value("knowledge-v1"))
				.andExpect(jsonPath("$.items[0].question_count").value(5))
				.andExpect(jsonPath("$.items[1].slug").value("career-v1"));

		mockMvc
				.perform(get("/api/v1/quizzes/knowledge-v1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.questions.length()").value(5))
				.andExpect(jsonPath("$.questions[0].explanation").doesNotExist())
				.andExpect(jsonPath("$.questions[0].options[0].is_correct").doesNotExist());
	}

	/** Submissão anônima de quiz de conhecimentos funciona sem cadastro (LGPD) e sem conceder XP. */
	@Test
	void shouldEvaluateKnowledgeQuizAnonymously() throws Exception {
		String body =
				"""
				{
				  "answers": [
				    { "question_id": "62000000-0000-4000-8000-000000000001", "option_id": "63000000-0000-4000-8000-000000000002" },
				    { "question_id": "62000000-0000-4000-8000-000000000002", "option_id": "63000000-0000-4000-8000-000000000004" },
				    { "question_id": "62000000-0000-4000-8000-000000000003", "option_id": "63000000-0000-4000-8000-000000000007" },
				    { "question_id": "62000000-0000-4000-8000-000000000004", "option_id": "63000000-0000-4000-8000-000000000011" },
				    { "question_id": "62000000-0000-4000-8000-000000000005", "option_id": "63000000-0000-4000-8000-000000000013" }
				  ]
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/quizzes/knowledge-v1/attempts")
								.with(req -> {
									req.setRemoteAddr("198.51.100.20");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.score").value(5))
				.andExpect(jsonPath("$.total_questions").value(5))
				.andExpect(jsonPath("$.feedback_level").value("high"))
				.andExpect(jsonPath("$.xp_awarded").value(0))
				.andExpect(jsonPath("$.details.length()").value(5));
	}

	/** Submissão autenticada concede XP apenas na 1ª tentativa (anti-XP-farming) e salva histórico. */
	@Test
	void shouldAwardXpOnlyOncePerQuizForAuthenticatedUser() throws Exception {
		User student =
				userRepository.saveAndFlush(
						new User(
								"Estudante Quiz",
								"quiz-" + UUID.randomUUID() + "@chama.org",
								"hash",
								"Porto Alegre",
								UserRole.STUDENT,
								"2026-11",
								Instant.now()));
		String token = jwtTokenService.generateAccessToken(student, Instant.now());

		String careerBody =
				"""
				{
				  "answers": [
				    { "question_id": "62000000-0000-4000-8000-000000000006", "option_id": "63000000-0000-4000-8000-000000000016" },
				    { "question_id": "62000000-0000-4000-8000-000000000007", "option_id": "63000000-0000-4000-8000-000000000020" },
				    { "question_id": "62000000-0000-4000-8000-000000000008", "option_id": "63000000-0000-4000-8000-000000000024" },
				    { "question_id": "62000000-0000-4000-8000-000000000009", "option_id": "63000000-0000-4000-8000-000000000028" },
				    { "question_id": "62000000-0000-4000-8000-000000000010", "option_id": "63000000-0000-4000-8000-000000000032" }
				  ]
				}
				""";

		// 1ª tentativa concede 15 XP e recomenda trilha "dev"
		mockMvc
				.perform(
						post("/api/v1/quizzes/career-v1/attempts")
								.with(req -> {
									req.setRemoteAddr("198.51.100.21");
									return req;
								})
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(careerBody))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.recommended_track.code").value("dev"))
				.andExpect(jsonPath("$.xp_awarded").value(15));

		// 2ª tentativa no mesmo quiz concede 0 XP (anti-farming)
		mockMvc
				.perform(
						post("/api/v1/quizzes/career-v1/attempts")
								.with(req -> {
									req.setRemoteAddr("198.51.100.21");
									return req;
								})
								.header("Authorization", "Bearer " + token)
								.contentType(MediaType.APPLICATION_JSON)
								.content(careerBody))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.xp_awarded").value(0));

		User reloaded = userRepository.findById(student.getId()).orElseThrow();
		assertThat(reloaded.getXpTotal()).isEqualTo(15L);

		mockMvc
				.perform(
						get("/api/v1/users/me/quiz-attempts").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].quiz_slug").value("career-v1"));
	}

	/** Rejeita submissão incompleta de respostas com 422 INVALID_QUIZ_ANSWERS. */
	@Test
	void shouldRejectIncompleteQuizAnswers() throws Exception {
		String incomplete =
				"""
				{
				  "answers": [
				    { "question_id": "62000000-0000-4000-8000-000000000001", "option_id": "63000000-0000-4000-8000-000000000002" }
				  ]
				}
				""";

		mockMvc
				.perform(
						post("/api/v1/quizzes/knowledge-v1/attempts")
								.with(req -> {
									req.setRemoteAddr("198.51.100.22");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(incomplete))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("INVALID_QUIZ_ANSWERS"));

		// Regressão NPE: elementos nulos na lista answers devem retornar 422 VALIDATION_ERROR (nunca 500)
		mockMvc
				.perform(
						post("/api/v1/quizzes/knowledge-v1/attempts")
								.with(req -> {
									req.setRemoteAddr("198.51.100.23");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content("""
										{ "answers": [null, null, null, null, null] }
										"""))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}
}
