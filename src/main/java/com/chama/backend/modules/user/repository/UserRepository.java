package com.chama.backend.modules.user.repository;

import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório de acesso a credenciais e perfis base de usuários. */
public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

	long countByRoleAndIsActiveTrueAndDeletedAtIsNull(UserRole role);

	Page<User> findByIsActiveTrueAndDeletedAtIsNullOrderByCreatedAtDesc(Pageable pageable);

	Page<User> findByRoleAndIsActiveTrueAndDeletedAtIsNullOrderByCreatedAtDesc(
			UserRole role, Pageable pageable);

	/**
	 * Busca usuário ativo com lock pessimista (SELECT ... FOR UPDATE) para serializar operações
	 * concorrentes sensíveis como concessão de XP único em quizzes.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT u FROM User u WHERE u.id = :id AND u.isActive = true AND u.deletedAt IS NULL")
	Optional<User> findActiveByIdForUpdate(@Param("id") UUID id);

	/**
	 * Busca usuário ativo por e-mail (case-insensitive) com lock pessimista (SELECT ... FOR UPDATE)
	 * para serializar promoções e vínculos administrativos sem condição de corrida.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query(
			"SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email) AND u.isActive = true AND u.deletedAt IS NULL")
	Optional<User> findActiveByEmailIgnoreCaseForUpdate(@Param("email") String email);
}
