package com.chama.backend.modules.content.repository;

import com.chama.backend.modules.content.model.FaqItem;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de perguntas frequentes (/faq) ordenadas por prioridade de exibição. */
public interface FaqItemRepository extends JpaRepository<FaqItem, UUID> {

	Page<FaqItem> findAllByIsPublishedTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(Pageable pageable);

	Page<FaqItem> findAllByIsPublishedTrueAndDeletedAtIsNullAndCategoryIgnoreCaseOrderByDisplayOrderAsc(
			String category, Pageable pageable);

	Optional<FaqItem> findByIdAndDeletedAtIsNull(UUID id);
}
