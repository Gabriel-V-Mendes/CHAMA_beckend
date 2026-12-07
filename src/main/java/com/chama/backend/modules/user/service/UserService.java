package com.chama.backend.modules.user.service;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.core.exception.DatabaseConstraintUtils;
import com.chama.backend.modules.user.dto.CreateUserRequest;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de negócio de criação de usuários no banco de dados. */
@Service
public class UserService {

	private static final Logger log = LoggerFactory.getLogger(UserService.class);
	private static final Set<UserRole> PUBLIC_ALLOWED_ROLES = Set.of(UserRole.STUDENT, UserRole.PARTNER);

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Cria um novo usuário persistindo apenas o hash BCrypt da senha, xp_total = 0 e timestamps
	 * iniciais idênticos. Perfis privilegiados (ADMIN) são bloqueados no cadastro público.
	 */
	@Transactional
	public void createUser(CreateUserRequest request) {
		if (!PUBLIC_ALLOWED_ROLES.contains(request.role())) {
			throw AppException.unprocessable(
					"INVALID_USER_ROLE", "Não é permitido criar conta com este perfil pelo cadastro público.");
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

		log.info("Usuário criado [user_id={}, role={}]", user.getId(), user.getRole());
	}
}
