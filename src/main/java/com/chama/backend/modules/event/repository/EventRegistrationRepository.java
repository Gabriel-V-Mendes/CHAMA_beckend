package com.chama.backend.modules.event.repository;

import com.chama.backend.modules.event.model.EventRegistration;
import com.chama.backend.modules.event.model.RegistrationStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRegistrationRepository extends JpaRepository<EventRegistration, UUID> {

	Optional<EventRegistration> findByEventIdAndUserId(UUID eventId, UUID userId);

	Optional<EventRegistration> findByIdAndEventId(UUID id, UUID eventId);

	long countByEventIdAndStatus(UUID eventId, RegistrationStatus status);
}
