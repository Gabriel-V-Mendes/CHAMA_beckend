package com.chama.backend.modules.content.repository;

import com.chama.backend.modules.content.model.SupportResource;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de guias rápidos e recursos de apoio (/apoio). */
public interface SupportResourceRepository extends JpaRepository<SupportResource, UUID> {

	Page<SupportResource> findAllByIsPublishedTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(
			Pageable pageable);

	Optional<SupportResource> findByIdAndDeletedAtIsNull(UUID id);
}
