package com.chama.backend.modules.company.repository;

import com.chama.backend.modules.company.model.PartnerCompany;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Repositório de empresas parceiras com consultas por índice cego de CNPJ, slug e titular. */
public interface PartnerCompanyRepository
		extends JpaRepository<PartnerCompany, UUID>, JpaSpecificationExecutor<PartnerCompany> {

	boolean existsByCnpjHash(String cnpjHash);

	boolean existsBySlugIgnoreCase(String slug);

	Optional<PartnerCompany> findByOwnerUserId(UUID ownerUserId);

	Optional<PartnerCompany> findByOwnerUserIdAndDeletedAtIsNull(UUID ownerUserId);

	Optional<PartnerCompany> findBySlugIgnoreCaseAndDeletedAtIsNull(String slug);

	Optional<PartnerCompany> findByIdAndDeletedAtIsNull(UUID id);
}
