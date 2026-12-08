package com.chama.backend.modules.content.repository;

import com.chama.backend.modules.content.model.Partner;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de parceiros institucionais exibidos no rodapé e vitrine da Home. */
public interface PartnerRepository extends JpaRepository<Partner, UUID> {

	Page<Partner> findAllByIsActiveTrueAndDeletedAtIsNullOrderByDisplayOrderAsc(Pageable pageable);

	Optional<Partner> findByIdAndDeletedAtIsNull(UUID id);

	boolean existsBySlugIgnoreCase(String slug);
}
