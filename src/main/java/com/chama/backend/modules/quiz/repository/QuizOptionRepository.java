package com.chama.backend.modules.quiz.repository;

import com.chama.backend.modules.quiz.model.QuizOption;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de alternativas de perguntas de quizzes ordenadas por exibição. */
public interface QuizOptionRepository extends JpaRepository<QuizOption, UUID> {

	List<QuizOption> findAllByQuestionIdInOrderByDisplayOrderAsc(Collection<UUID> questionIds);
}
