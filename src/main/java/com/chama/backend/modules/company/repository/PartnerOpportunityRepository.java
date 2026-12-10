package com.chama.backend.modules.company.repository;

import com.chama.backend.modules.company.model.OpportunityStatus;
import com.chama.backend.modules.company.model.PartnerOpportunity;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PartnerOpportunityRepository
		extends JpaRepository<PartnerOpportunity, UUID>, JpaSpecificationExecutor<PartnerOpportunity> {

	@EntityGraph(attributePaths = {"company"})
	Optional<PartnerOpportunity> findByIdAndDeletedAtIsNull(UUID id);

	@EntityGraph(attributePaths = {"company"})
	Page<PartnerOpportunity> findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(
			UUID companyId, Pageable pageable);

	@EntityGraph(attributePaths = {"company"})
	Page<PartnerOpportunity> findAllByCompanyIdAndStatusAndDeletedAtIsNullOrderByCreatedAtDesc(
			UUID companyId, OpportunityStatus status, Pageable pageable);

	/** Arquiva todas as oportunidades da empresa ao remover/anonimizar a conta (LGPD Art. 18). */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(
			"UPDATE PartnerOpportunity o SET o.status = 'ARCHIVED', o.deletedAt = :now, o.updatedAt = :now "
					+ "WHERE o.company.id = :companyId AND o.deletedAt IS NULL")
	void archiveAllByCompanyId(@Param("companyId") UUID companyId, @Param("now") Instant now);
}
