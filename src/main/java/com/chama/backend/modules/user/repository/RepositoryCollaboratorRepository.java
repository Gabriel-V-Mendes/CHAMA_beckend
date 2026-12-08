package com.chama.backend.modules.user.repository;

import com.chama.backend.modules.user.model.RepositoryCollaborator;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Repositório da allowlist de colaboradores oficiais do repositório no banco de dados. */
public interface RepositoryCollaboratorRepository
		extends JpaRepository<RepositoryCollaborator, Long> {

	List<RepositoryCollaborator> findAllByOrderByGithubUsernameAsc();

	Optional<RepositoryCollaborator> findByGithubUsernameIgnoreCase(String githubUsername);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query(
			"SELECT rc FROM RepositoryCollaborator rc WHERE LOWER(rc.githubUsername) = LOWER(:username)")
	Optional<RepositoryCollaborator> findByGithubUsernameIgnoreCaseForUpdate(
			@Param("username") String username);

	Optional<RepositoryCollaborator> findByUserId(UUID userId);
}
