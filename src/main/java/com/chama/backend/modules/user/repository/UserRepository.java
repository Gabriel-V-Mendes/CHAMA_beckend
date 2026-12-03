package com.chama.backend.modules.user.repository;

import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositório de acesso a credenciais de usuários. */
public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

	long countByRoleAndIsActiveTrueAndDeletedAtIsNull(UserRole role);

	Page<User> findByDeletedAtIsNullOrderByCreatedAtDesc(Pageable pageable);

	Page<User> findByRoleAndDeletedAtIsNullOrderByCreatedAtDesc(UserRole role, Pageable pageable);
}
