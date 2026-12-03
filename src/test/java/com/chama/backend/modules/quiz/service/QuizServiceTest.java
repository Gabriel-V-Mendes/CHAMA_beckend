package com.chama.backend.modules.quiz.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.chama.backend.modules.quiz.dto.QuizAttemptResponse;
import com.chama.backend.modules.quiz.dto.SubmitQuizAttemptRequest;
import com.chama.backend.modules.quiz.dto.SubmitQuizAttemptRequest.AnswerItem;
import com.chama.backend.modules.quiz.model.Quiz;
import com.chama.backend.modules.quiz.model.QuizAttempt;
import com.chama.backend.modules.quiz.model.QuizMode;
import com.chama.backend.modules.quiz.model.QuizOption;
import com.chama.backend.modules.quiz.model.QuizQuestion;
import com.chama.backend.modules.quiz.repository.QuizAttemptRepository;
import com.chama.backend.modules.quiz.repository.QuizOptionRepository;
import com.chama.backend.modules.quiz.repository.QuizQuestionRepository;
import com.chama.backend.modules.quiz.repository.QuizRepository;
import com.chama.backend.modules.quiz.repository.QuizTrackRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Testes unitários de regras de avaliação e proteção anti-XP-farming (lock pessimista) no QuizService. */
@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

	@Mock
	private QuizRepository quizRepository;

	@Mock
	private QuizTrackRepository trackRepository;

	@Mock
	private QuizQuestionRepository questionRepository;

	@Mock
	private QuizOptionRepository optionRepository;

	@Mock
	private QuizAttemptRepository attemptRepository;

	@Mock
	private UserRepository userRepository;

	private QuizService quizService;

	@BeforeEach
	void setUp() {
		quizService =
				new QuizService(
						quizRepository,
						questionRepository,
						optionRepository,
						trackRepository,
						attemptRepository,
						userRepository);
	}

	/** Garante que submissão autenticada adquire lock pessimista no usuário e concede XP apenas uma vez. */
	@Test
	void shouldUsePessimisticLockOnUserAndAwardXpOnlyOnce() throws Exception {
		UUID quizId = UUID.randomUUID();
		UUID questionId = UUID.randomUUID();
		UUID optionId = UUID.randomUUID();
		UUID userId = UUID.randomUUID();

		Quiz quiz = instantiate(Quiz.class);
		ReflectionTestUtils.setField(quiz, "id", quizId);
		ReflectionTestUtils.setField(quiz, "slug", "knowledge-v1");
		ReflectionTestUtils.setField(quiz, "mode", QuizMode.KNOWLEDGE);
		ReflectionTestUtils.setField(quiz, "xpReward", 25);

		QuizQuestion question = instantiate(QuizQuestion.class);
		ReflectionTestUtils.setField(question, "id", questionId);
		ReflectionTestUtils.setField(question, "quiz", quiz);
		ReflectionTestUtils.setField(question, "prompt", "Pergunta 1");
		ReflectionTestUtils.setField(question, "explanation", "Explicação");

		QuizOption option = instantiate(QuizOption.class);
		ReflectionTestUtils.setField(option, "id", optionId);
		ReflectionTestUtils.setField(option, "question", question);
		ReflectionTestUtils.setField(option, "label", "Correta");
		ReflectionTestUtils.setField(option, "isCorrect", true);

		User student =
				new User("aluno@chama.org", "hash", UserRole.STUDENT, "2026-11", Instant.now());
		ReflectionTestUtils.setField(student, "id", userId);

		when(quizRepository.findBySlugAndIsPublishedTrue("knowledge-v1")).thenReturn(Optional.of(quiz));
		when(questionRepository.findAllByQuizIdOrderByDisplayOrderAsc(quizId))
				.thenReturn(List.of(question));
		when(optionRepository.findAllByQuestionIdInOrderByDisplayOrderAsc(List.of(questionId)))
				.thenReturn(List.of(option));
		when(userRepository.findActiveByIdForUpdate(userId)).thenReturn(Optional.of(student));
		when(attemptRepository.existsByQuizIdAndUserId(quizId, userId)).thenReturn(false);
		when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
		when(attemptRepository.saveAndFlush(any(QuizAttempt.class)))
				.thenAnswer(
						inv -> {
							QuizAttempt attempt = inv.getArgument(0);
							ReflectionTestUtils.setField(attempt, "id", UUID.randomUUID());
							ReflectionTestUtils.setField(attempt, "createdAt", Instant.now());
							return attempt;
						});

		SubmitQuizAttemptRequest request =
				new SubmitQuizAttemptRequest(List.of(new AnswerItem(questionId, optionId)));
		QuizAttemptResponse response = quizService.submitAttempt("knowledge-v1", request, userId);

		verify(userRepository).findActiveByIdForUpdate(userId);
		assertThat(response.xpAwarded()).isEqualTo(25);
		assertThat(student.getXpTotal()).isEqualTo(25);
	}

	private <T> T instantiate(Class<T> type) throws Exception {
		var ctor = type.getDeclaredConstructor();
		ctor.setAccessible(true);
		return ctor.newInstance();
	}
}
