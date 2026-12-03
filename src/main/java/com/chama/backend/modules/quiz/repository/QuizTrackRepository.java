package com.chama.backend.modules.quiz.repository;

import com.chama.backend.modules.quiz.model.QuizTrack;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de trilhas recomendadas do quiz de carreira (career-v1). */
public interface QuizTrackRepository extends JpaRepository<QuizTrack, UUID> {

	List<QuizTrack> findAllByQuizIdOrderByCodeAsc(UUID quizId);
}
