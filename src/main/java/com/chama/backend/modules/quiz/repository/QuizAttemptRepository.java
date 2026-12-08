package com.chama.backend.modules.quiz.repository;

import com.chama.backend.modules.quiz.model.QuizAttempt;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de tentativas de quiz (anônimas ou autenticadas) com suporte a histórico do titular. */
public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, UUID> {

	boolean existsByQuizIdAndUserId(UUID quizId, UUID userId);

	@EntityGraph(attributePaths = {"quiz"})
	Page<QuizAttempt> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
}
