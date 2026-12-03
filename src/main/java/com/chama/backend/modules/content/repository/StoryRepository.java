package com.chama.backend.modules.content.repository;

import com.chama.backend.modules.content.model.Story;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de histórias e depoimentos de participantes exibidos na Home. */
public interface StoryRepository extends JpaRepository<Story, UUID> {

	Page<Story> findAllByIsPublishedTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(Pageable pageable);

	Optional<Story> findByIdAndDeletedAtIsNull(UUID id);
}
