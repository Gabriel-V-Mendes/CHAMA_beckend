package com.chama.backend.modules.quiz.repository;

import com.chama.backend.modules.quiz.model.QuizQuestion;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório de perguntas de quizzes com contagem agrupada para evitar consultas N+1. */
public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, UUID> {

	List<QuizQuestion> findAllByQuizIdOrderByDisplayOrderAsc(UUID quizId);

	@Query(
			"SELECT q.quiz.id, COUNT(q) FROM QuizQuestion q WHERE q.quiz.id IN :quizIds GROUP BY q.quiz.id")
	List<Object[]> countGroupedByQuizId(@Param("quizIds") Collection<UUID> quizIds);
}
