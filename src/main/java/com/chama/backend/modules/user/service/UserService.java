package com.chama.backend.modules.user.service;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.modules.user.dto.CreateUserRequest;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio de criação administrativa de usuários no banco de dados. */
@Service
public class UserService {

	private static final Logger log = LoggerFactory.getLogger(UserService.class);
	/** Perfis permitidos via endpoint administrativo (ADMIN é exclusivo da allowlist V9). */
	private static final Set<UserRole> CREATABLE_ROLES = Set.of(UserRole.STUDENT, UserRole.PARTNER);

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Cria um novo usuário sob autorização administrativa (ADMIN validado no banco), persistindo
	 * apenas hash BCrypt da senha, xp_total = 0 e timestamps iniciais idênticos. Perfis ADMIN
	 * continuam bloqueados aqui pois exigem vínculo com colaborador oficial do repositório (V9).
	 */
	@Transactional
	public void createUser(CreateUserRequest request, UUID callerId) {
		User caller =
				userRepository
						.findById(callerId)
						.filter(u -> u.isActive() && u.getDeletedAt() == null)
						.orElseThrow(
								() -> AppException.unauthorized("INVALID_TOKEN", "Conta inativa ou indisponível."));
		if (caller.getRole() != UserRole.ADMIN) {
			throw AppException.forbidden(
					"FORBIDDEN", "Apenas administradores podem criar contas diretamente por este endpoint.");
		}

		if (!CREATABLE_ROLES.contains(request.role())) {
			throw AppException.unprocessable(
					"INVALID_USER_ROLE",
					"Não é permitido criar conta ADMIN por este endpoint; use a ativação oficial de colaboradores.");
		}

		if (userRepository.existsByEmailIgnoreCase(request.email())) {
			throw AppException.conflict(
					"EMAIL_ALREADY_EXISTS", "Já existe uma conta cadastrada com este e-mail.");
		}

		User user =
				new User(
						request.fullName(),
						request.email(),
						passwordEncoder.encode(request.password()),
						request.bio(),
						request.city(),
						request.stateUf(),
						request.role());

		try {
			user = userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException ex) {
			if (DatabaseConstraintUtils.isUniqueViolation(ex, "uk_users_email")) {
				throw AppException.conflict(
						"EMAIL_ALREADY_EXISTS", "Já existe uma conta cadastrada com este e-mail.");
			}
			throw ex;
		}

		log.info("Usuário criado [user_id={}, role={}, caller_id={}]", user.getId(), user.getRole(), callerId);
	}
}
