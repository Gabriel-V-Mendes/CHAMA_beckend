package com.chama.backend.modules.event.repository;

import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.model.RegistrationStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório de inscrições de usuários em eventos (Spec 06). */
public interface EventRegistrationRepository extends JpaRepository<EventRegistration, UUID> {

	Optional<EventRegistration> findByEventIdAndUserId(UUID eventId, UUID userId);

	Optional<EventRegistration> findByIdAndEventId(UUID id, UUID eventId);

	long countByEventIdAndStatus(UUID eventId, RegistrationStatus status);

	long countByStatus(RegistrationStatus status);

	/** Cancela em lote todas as inscrições confirmadas quando o evento é cancelado pelo organizador. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(
			"UPDATE EventRegistration r SET r.status = com.chama.backend.modules.event.model.RegistrationStatus.CANCELLED, "
					+ "r.cancelledAt = :now, r.updatedAt = :now "
					+ "WHERE r.event.id = :eventId AND r.status = com.chama.backend.modules.event.model.RegistrationStatus.CONFIRMED")
	int cancelAllConfirmedByEventId(@Param("eventId") UUID eventId, @Param("now") Instant now);

	/**
	 * Cancela em lote inscrições confirmadas do titular em eventos futuros ao excluir a conta (LGPD
	 * Art. 18), liberando imediatamente as vagas ocupadas sem alterar o histórico de eventos passados.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(
			"UPDATE EventRegistration r SET r.status = com.chama.backend.modules.event.model.RegistrationStatus.CANCELLED, "
					+ "r.cancelledAt = :now, r.updatedAt = :now "
					+ "WHERE r.user.id = :userId "
					+ "AND r.status = com.chama.backend.modules.event.model.RegistrationStatus.CONFIRMED "
					+ "AND r.event.id IN (SELECT e.id FROM Event e WHERE e.startsAt > :now)")
	int cancelAllConfirmedFutureByUserId(@Param("userId") UUID userId, @Param("now") Instant now);

	/**
	 * Cancela em lote inscrições confirmadas em eventos futuros organizados por uma conta suspensa ou
	 * excluída via LGPD.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(
			"UPDATE EventRegistration r SET r.status = com.chama.backend.modules.event.model.RegistrationStatus.CANCELLED, "
					+ "r.cancelledAt = :now, r.updatedAt = :now "
					+ "WHERE r.status = com.chama.backend.modules.event.model.RegistrationStatus.CONFIRMED "
					+ "AND r.event.id IN (SELECT e.id FROM Event e WHERE e.organizer.id = :organizerId AND e.startsAt > :now)")
	int cancelAllConfirmedFutureByEventOrganizerId(
			@Param("organizerId") UUID organizerId, @Param("now") Instant now);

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
