package com.chama.backend.modules.quiz.controller;

import com.chama.backend.core.dto.PageResponse;
import com.chama.backend.core.security.JwtSubjectExtractor;
import com.chama.backend.modules.quiz.dto.QuizAttemptResponse;
import com.chama.backend.modules.quiz.dto.QuizDetailResponse;
import com.chama.backend.modules.quiz.dto.QuizSummaryResponse;
import com.chama.backend.modules.quiz.dto.SubmitQuizAttemptRequest;
import com.chama.backend.modules.quiz.service.QuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST dos quizzes interativos da página /quizzes. */
@RestController
@RequestMapping("/api/v1/quizzes")
@Tag(
		name = "Quizzes",
		description =
				"Catálogo público de quizzes interativos (/quizzes), perguntas sem gabarito e submissão "
						+ "anônima ou autenticada com XP único.")
public class QuizController {

	private final QuizService quizService;

	public QuizController(QuizService quizService) {
		this.quizService = quizService;
	}

	/** Lista quizzes publicados disponíveis na plataforma. */
	@GetMapping
	@Operation(
			summary = "Listar quizzes publicados",
			description =
					"Retorna de forma paginada os quizzes publicados com a contagem de perguntas disponíveis.")
	public ResponseEntity<PageResponse<QuizSummaryResponse>> list(
			@RequestParam(name = "page", required = false) Integer page,
			@RequestParam(name = "page_size", required = false) Integer pageSize) {
		return ResponseEntity.ok(quizService.listPublished(page, pageSize));
	}

	/** Retorna perguntas e opções do quiz selecionado (sem gabarito). */
	@GetMapping("/{slug}")
	@Operation(
			summary = "Consultar quiz por slug",
			description =
					"Retorna perguntas e alternativas do quiz selecionado sem expor o gabarito antes da "
							+ "submissão.")
	public ResponseEntity<QuizDetailResponse> getBySlug(@PathVariable String slug) {
		return ResponseEntity.ok(quizService.getBySlug(slug));
	}

	/**
	 * Submete uma tentativa de quiz (público ou autenticado via JWT opcional). Quando autenticado,
	 * persiste no histórico do usuário e concede XP na primeira conclusão.
	 */
	@PostMapping("/{slug}/attempts")
	@Operation(
			summary = "Submeter tentativa de quiz",
			description =
					"Avalia as respostas enviadas (protegido por rate limit por IP). Funciona anonimamente "
							+ "conforme LGPD ou autenticado via Bearer JWT para gravar histórico e conceder XP "
							+ "único anti-farming.")
	public ResponseEntity<QuizAttemptResponse> submitAttempt(
			@PathVariable String slug,
			@Valid @RequestBody SubmitQuizAttemptRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		UUID optionalUserId = jwt != null ? JwtSubjectExtractor.requireUserId(jwt) : null;
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(quizService.submitAttempt(slug, request, optionalUserId));
	}
}
