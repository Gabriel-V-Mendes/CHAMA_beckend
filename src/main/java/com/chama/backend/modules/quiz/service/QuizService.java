package com.chama.backend.modules.quiz.service;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.dto.PaginationParams;
import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.quiz.dto.QuizAttemptResponse;
import com.chama.backend.modules.quiz.dto.QuizAttemptResponse.QuestionFeedback;
import com.chama.backend.modules.quiz.dto.QuizAttemptResponse.RecommendedTrack;
import com.chama.backend.modules.quiz.dto.QuizDetailResponse;
import com.chama.backend.modules.quiz.dto.QuizDetailResponse.OptionItem;
import com.chama.backend.modules.quiz.dto.QuizDetailResponse.QuestionItem;
import com.chama.backend.modules.quiz.dto.QuizSummaryResponse;
import com.chama.backend.modules.quiz.dto.SubmitQuizAttemptRequest;
import com.chama.backend.modules.quiz.dto.SubmitQuizAttemptRequest.AnswerItem;
import com.chama.backend.modules.quiz.dto.UserQuizAttemptSummaryResponse;
import com.chama.backend.modules.quiz.model.Quiz;
import com.chama.backend.modules.quiz.model.QuizAttempt;
import com.chama.backend.modules.quiz.model.QuizMode;
import com.chama.backend.modules.quiz.model.QuizOption;
import com.chama.backend.modules.quiz.model.QuizQuestion;
import com.chama.backend.modules.quiz.model.QuizTrack;
import com.chama.backend.modules.quiz.repository.QuizAttemptRepository;
import com.chama.backend.modules.quiz.repository.QuizOptionRepository;
import com.chama.backend.modules.quiz.repository.QuizQuestionRepository;
import com.chama.backend.modules.quiz.repository.QuizRepository;
import com.chama.backend.modules.quiz.repository.QuizTrackRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.repository.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio dos quizzes interativos (/quizzes) e histórico de tentativas (/usuario). */
@Service
public class QuizService {

	private static final Logger log = LoggerFactory.getLogger(QuizService.class);

	private final QuizRepository quizRepository;
	private final QuizQuestionRepository questionRepository;
	private final QuizOptionRepository optionRepository;
	private final QuizTrackRepository trackRepository;
	private final QuizAttemptRepository attemptRepository;
	private final UserRepository userRepository;

	public QuizService(
			QuizRepository quizRepository,
			QuizQuestionRepository questionRepository,
			QuizOptionRepository optionRepository,
			QuizTrackRepository trackRepository,
			QuizAttemptRepository attemptRepository,
			UserRepository userRepository) {
		this.quizRepository = quizRepository;
		this.questionRepository = questionRepository;
		this.optionRepository = optionRepository;
		this.trackRepository = trackRepository;
		this.attemptRepository = attemptRepository;
		this.userRepository = userRepository;
	}

	/** Lista quizzes publicados ordenados com contagem de perguntas em lote (sem N+1). */
	@Transactional(readOnly = true)
	public PageResponse<QuizSummaryResponse> listPublished(Integer page, Integer pageSize) {
		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		Page<Quiz> quizzes = quizRepository.findAllByIsPublishedTrueOrderByDisplayOrderAsc(pageable);

		List<UUID> quizIds = quizzes.getContent().stream().map(Quiz::getId).toList();
		Map<UUID, Long> counts = new HashMap<>();
		if (!quizIds.isEmpty()) {
			for (Object[] row : questionRepository.countGroupedByQuizId(quizIds)) {
				counts.put((UUID) row[0], ((Number) row[1]).longValue());
			}
		}

		return PageResponse.from(
				quizzes.map(
						q ->
								new QuizSummaryResponse(
										q.getId(),
										q.getSlug(),
										q.getMode(),
										q.getTitle(),
										q.getSubtitle(),
										q.getXpReward(),
										counts.getOrDefault(q.getId(), 0L))));
	}

	/** Retorna perguntas e opções de um quiz publicado sem expor gabarito nem trilhas. */
	@Transactional(readOnly = true)
	public QuizDetailResponse getBySlug(String slug) {
		Quiz quiz = requirePublishedQuiz(slug);
		List<QuizQuestion> questions =
				questionRepository.findAllByQuizIdOrderByDisplayOrderAsc(quiz.getId());
		Map<UUID, List<QuizOption>> optionsByQuestion = loadOptionsByQuestion(questions);

		List<QuestionItem> questionItems =
				questions.stream()
						.map(
								q ->
										new QuestionItem(
												q.getId(),
												q.getPrompt(),
												q.getDisplayOrder(),
												optionsByQuestion.getOrDefault(q.getId(), List.of()).stream()
														.map(o -> new OptionItem(o.getId(), o.getLabel(), o.getDisplayOrder()))
														.toList()))
						.toList();

		return new QuizDetailResponse(
				quiz.getId(),
				quiz.getSlug(),
				quiz.getMode(),
				quiz.getTitle(),
				quiz.getSubtitle(),
				quiz.getXpReward(),
				questionItems);
	}

	/**
	 * Avalia uma tentativa de quiz (anônima conforme LGPD ou autenticada com recompensa de XP única
	 * por quiz para prevenir XP farming).
	 */
	@Transactional
	public QuizAttemptResponse submitAttempt(
			String slug, SubmitQuizAttemptRequest request, UUID optionalUserId) {
		Quiz quiz = requirePublishedQuiz(slug);
		List<QuizQuestion> questions =
				questionRepository.findAllByQuizIdOrderByDisplayOrderAsc(quiz.getId());
		if (questions.isEmpty()) {
			throw AppException.unprocessable("QUIZ_EMPTY", "Este quiz não possui perguntas cadastradas.");
		}

		Map<UUID, List<QuizOption>> optionsByQuestion = loadOptionsByQuestion(questions);
		Map<UUID, QuizOption> selectedByQuestion =
				validateAndIndexAnswers(questions, optionsByQuestion, request.answers());

		User activeUser = null;
		int xpAwarded = 0;
		if (optionalUserId != null) {
			// Lock pessimista na linha do usuário serializa envios concorrentes e elimina race condition
			// (TOCTOU) na regra anti-XP-farming.
			activeUser =
					userRepository
							.findActiveByIdForUpdate(optionalUserId)
							.orElseThrow(
									() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
			if (!attemptRepository.existsByQuizIdAndUserId(quiz.getId(), activeUser.getId())) {
				xpAwarded = quiz.getXpReward();
				activeUser.addXp(xpAwarded);
				userRepository.saveAndFlush(activeUser);
			}
		}

		if (quiz.getMode() == QuizMode.KNOWLEDGE) {
			return evaluateKnowledgeQuiz(quiz, questions, optionsByQuestion, selectedByQuestion, activeUser, xpAwarded);
		}
		return evaluateCareerQuiz(quiz, questions, selectedByQuestion, activeUser, xpAwarded);
	}

	/** Lista histórico paginado de tentativas do usuário autenticado (/usuario). */
	@Transactional(readOnly = true)
	public PageResponse<UserQuizAttemptSummaryResponse> listUserAttempts(
			UUID userId, Integer page, Integer pageSize) {
		userRepository
				.findById(userId)
				.filter(u -> u.isActive() && u.getDeletedAt() == null)
				.orElseThrow(
						() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));

		Pageable pageable = PaginationParams.of(page, pageSize, Sort.unsorted());
		Page<QuizAttempt> attempts = attemptRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);

		return PageResponse.from(
				attempts.map(
						a ->
								new UserQuizAttemptSummaryResponse(
										a.getId(),
										a.getQuiz().getId(),
										a.getQuiz().getSlug(),
										a.getQuiz().getTitle(),
										a.getQuiz().getMode(),
										a.getScore(),
										a.getTotalQuestions(),
										a.getRecommendedTrackCode(),
										a.getXpAwarded(),
										a.getCreatedAt())));
	}

	private QuizAttemptResponse evaluateKnowledgeQuiz(
			Quiz quiz,
			List<QuizQuestion> questions,
			Map<UUID, List<QuizOption>> optionsByQuestion,
			Map<UUID, QuizOption> selectedByQuestion,
			User activeUser,
			int xpAwarded) {
		int score = 0;
		List<QuestionFeedback> details = new ArrayList<>(questions.size());

		for (QuizQuestion question : questions) {
			QuizOption selected = selectedByQuestion.get(question.getId());
			UUID correctOptionId =
					optionsByQuestion.getOrDefault(question.getId(), List.of()).stream()
							.filter(QuizOption::isCorrect)
							.map(QuizOption::getId)
							.findFirst()
							.orElse(null);

			boolean isCorrect = selected.isCorrect();
			if (isCorrect) {
				score++;
			}
			details.add(
					new QuestionFeedback(
							question.getId(),
							selected.getId(),
							correctOptionId,
							isCorrect,
							question.getExplanation()));
		}

		QuizAttempt attempt =
				attemptRepository.saveAndFlush(
						new QuizAttempt(quiz, activeUser, score, questions.size(), null, xpAwarded));

		String feedbackLevel = resolveFeedbackLevel(score, questions.size());
		log.info(
				"Tentativa de quiz concluída [attempt_id={}, quiz_slug={}, mode=KNOWLEDGE, authenticated={}]",
				attempt.getId(),
				quiz.getSlug(),
				activeUser != null);

		return new QuizAttemptResponse(
				attempt.getId(),
				quiz.getSlug(),
				quiz.getMode(),
				score,
				questions.size(),
				feedbackLevel,
				null,
				null,
				xpAwarded,
				details,
				attempt.getCreatedAt());
	}

	private QuizAttemptResponse evaluateCareerQuiz(
			Quiz quiz,
			List<QuizQuestion> questions,
			Map<UUID, QuizOption> selectedByQuestion,
			User activeUser,
			int xpAwarded) {
		List<QuizTrack> tracks = trackRepository.findAllByQuizIdOrderByCodeAsc(quiz.getId());
		Map<String, QuizTrack> trackByCode =
				tracks.stream().collect(Collectors.toMap(QuizTrack::getCode, Function.identity()));

		Map<String, Integer> scores = new LinkedHashMap<>();
		for (QuizTrack track : tracks) {
			scores.put(track.getCode(), 0);
		}
		for (QuizQuestion question : questions) {
			String trackCode = selectedByQuestion.get(question.getId()).getTrackCode();
			if (trackCode != null) {
				scores.merge(trackCode, 1, Integer::sum);
			}
		}

		// Critério determinístico de desempate: maior pontuação vence; em caso de empate,
		// reverseOrder() combinado com max() escolhe o código de trilha alfabeticamente menor
		// (ex.: "dados" antes de "design", "dev", "produto").
		String winningCode =
				scores.entrySet().stream()
						.max(
								Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
										.thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
						.map(Map.Entry::getKey)
						.orElse(null);

		QuizTrack winningTrack = winningCode != null ? trackByCode.get(winningCode) : null;
		RecommendedTrack recommended =
				winningTrack != null
						? new RecommendedTrack(
								winningTrack.getCode(),
								winningTrack.getTitle(),
								winningTrack.getSummary(),
								winningTrack.getNextStep())
						: null;

		QuizAttempt attempt =
				attemptRepository.saveAndFlush(
						new QuizAttempt(quiz, activeUser, null, questions.size(), winningCode, xpAwarded));

		log.info(
				"Tentativa de quiz concluída [attempt_id={}, quiz_slug={}, mode=CAREER, authenticated={}]",
				attempt.getId(),
				quiz.getSlug(),
				activeUser != null);

		return new QuizAttemptResponse(
				attempt.getId(),
				quiz.getSlug(),
				quiz.getMode(),
				null,
				questions.size(),
				null,
				recommended,
				scores,
				xpAwarded,
				null,
				attempt.getCreatedAt());
	}

	private Quiz requirePublishedQuiz(String slug) {
		return quizRepository
				.findBySlugAndIsPublishedTrue(slug)
				.orElseThrow(() -> AppException.notFound("QUIZ_NOT_FOUND", "Quiz não encontrado."));
	}

	private Map<UUID, List<QuizOption>> loadOptionsByQuestion(List<QuizQuestion> questions) {
		if (questions.isEmpty()) {
			return Map.of();
		}
		List<UUID> questionIds = questions.stream().map(QuizQuestion::getId).toList();
		return optionRepository.findAllByQuestionIdInOrderByDisplayOrderAsc(questionIds).stream()
				.collect(Collectors.groupingBy(opt -> opt.getQuestion().getId()));
	}

	private Map<UUID, QuizOption> validateAndIndexAnswers(
			List<QuizQuestion> questions,
			Map<UUID, List<QuizOption>> optionsByQuestion,
			List<AnswerItem> answers) {
		if (answers.size() != questions.size()) {
			throw AppException.unprocessable(
					"INVALID_QUIZ_ANSWERS", "Todas as perguntas do quiz devem ser respondidas exatamente uma vez.");
		}

		Map<UUID, Map<UUID, QuizOption>> validOptionLookup = new HashMap<>();
		for (QuizQuestion question : questions) {
			Map<UUID, QuizOption> byOptionId = new HashMap<>();
			for (QuizOption option : optionsByQuestion.getOrDefault(question.getId(), List.of())) {
				byOptionId.put(option.getId(), option);
			}
			validOptionLookup.put(question.getId(), byOptionId);
		}

		Map<UUID, QuizOption> selectedByQuestion = new HashMap<>();
		for (AnswerItem item : answers) {
			if (item == null || item.questionId() == null || item.optionId() == null) {
				throw AppException.unprocessable(
						"INVALID_QUIZ_ANSWERS", "Cada resposta deve informar pergunta e alternativa válidas.");
			}
			Map<UUID, QuizOption> questionOptions = validOptionLookup.get(item.questionId());
			if (questionOptions == null) {
				throw AppException.unprocessable(
						"INVALID_QUIZ_ANSWERS", "Uma ou mais perguntas não pertencem a este quiz.");
			}
			if (selectedByQuestion.containsKey(item.questionId())) {
				throw AppException.unprocessable(
						"INVALID_QUIZ_ANSWERS", "Não é permitido enviar respostas duplicadas para a mesma pergunta.");
			}
			QuizOption chosen = questionOptions.get(item.optionId());
			if (chosen == null) {
				throw AppException.unprocessable(
						"INVALID_QUIZ_ANSWERS", "A alternativa informada não pertence à pergunta selecionada.");
			}
			selectedByQuestion.put(item.questionId(), chosen);
		}
		return selectedByQuestion;
	}

	private String resolveFeedbackLevel(int score, int totalQuestions) {
		double ratio = (double) score / totalQuestions;
		if (ratio >= 0.8) {
			return "high";
		}
		if (ratio >= 0.4) {
			return "mid";
		}
		return "start";
	}
}
