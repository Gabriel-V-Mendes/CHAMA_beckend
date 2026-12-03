package com.chama.backend.modules.quiz.repository;

import com.chama.backend.modules.quiz.model.Quiz;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório dos quizzes publicados da plataforma (/quizzes). */
public interface QuizRepository extends JpaRepository<Quiz, UUID> {

	Page<Quiz> findAllByIsPublishedTrueOrderByDisplayOrderAsc(Pageable pageable);

	Optional<Quiz> findBySlugAndIsPublishedTrue(String slug);
}
