package com.chama.backend.modules.event.repository;

import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.model.RegistrationStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRegistrationRepository extends JpaRepository<EventRegistration, UUID> {

	Optional<EventRegistration> findByEventIdAndUserId(UUID eventId, UUID userId);

	Optional<EventRegistration> findByIdAndEventId(UUID id, UUID eventId);

	long countByEventIdAndStatus(UUID eventId, RegistrationStatus status);

	long countByStatus(RegistrationStatus status);

	/** Lista inscrições do usuário com fetch explícito do evento para evitar N+1 na página /usuario. */
	@EntityGraph(attributePaths = {"event"})
	Page<EventRegistration> findByUserIdOrderByRegisteredAtDesc(UUID userId, Pageable pageable);

	/** Conta inscrições em lote por evento para listagens paginadas sem consultas N+1. */
	@Query(
			"SELECT r.event.id, COUNT(r) FROM EventRegistration r "
					+ "WHERE r.event.id IN :eventIds AND r.status = :status GROUP BY r.event.id")
	List<Object[]> countGroupedByEventIdAndStatus(
			@Param("eventIds") Collection<UUID> eventIds, @Param("status") RegistrationStatus status);
}
