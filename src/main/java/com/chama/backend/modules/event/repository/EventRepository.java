package com.chama.backend.modules.event.repository;

import com.chama.backend.modules.event.model.Event;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, UUID> {

	/**
	 * Carrega o evento com SELECT ... FOR UPDATE, serializando inscrições concorrentes no mesmo
	 * evento: a contagem de vagas e o INSERT da inscrição acontecem enquanto a linha está travada,
	 * evitando overbooking (Spec 06, seção 3).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT e FROM Event e WHERE e.id = :id AND e.deletedAt IS NULL")
	Optional<Event> findActiveByIdForUpdate(@Param("id") UUID id);
}
