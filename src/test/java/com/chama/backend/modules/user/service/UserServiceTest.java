package com.chama.backend.modules.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.chama.backend.core.exception.AppException;
import com.chama.backend.modules.user.dto.CreateUserRequest;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Testes unitários das regras de criação de usuários no UserService. */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

	@Mock
	private UserRepository userRepository;

	@Spy
	private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

	private UserService userService;
	private UUID adminId;

	@BeforeEach
	void setUp() {
		userService = new UserService(userRepository, passwordEncoder);
		adminId = UUID.randomUUID();
		User adminCaller =
				new User("admin@chama.org", "hash", UserRole.ADMIN, "2026-11", Instant.now());
		org.mockito.Mockito.lenient()
				.when(userRepository.findById(adminId))
				.thenReturn(Optional.of(adminCaller));
	}

	/** Garante persistência com hash BCrypt, xp_total=0, emailVerifiedAt=null e campos normalizados. */
	@Test
	void shouldCreateStudentWithHashedPasswordAndInitialXpZero() {
		CreateUserRequest request =
				new CreateUserRequest(
						"  Maria Silva  ",
						"  Maria.Silva@Exemplo.org ",
						"SenhaForte@2026",
						"  Estudante apaixonada por Java  ",
						"  Recife ",
						" pe ",
						UserRole.STUDENT);

		when(userRepository.existsByEmailIgnoreCase("maria.silva@exemplo.org")).thenReturn(false);
		when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

		userService.createUser(request, adminId);

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(userRepository).saveAndFlush(captor.capture());

		User saved = captor.getValue();
		assertThat(saved.getFullName()).isEqualTo("Maria Silva");
		assertThat(saved.getEmail()).isEqualTo("maria.silva@exemplo.org");
		assertThat(saved.getPasswordHash()).isNotEqualTo("SenhaForte@2026");
		assertThat(saved.getPasswordHash()).startsWith("$2a$12$");
		assertThat(passwordEncoder.matches("SenhaForte@2026", saved.getPasswordHash())).isTrue();
		assertThat(saved.getBio()).isEqualTo("Estudante apaixonada por Java");
		assertThat(saved.getCity()).isEqualTo("Recife");
		assertThat(saved.getStateUf()).isEqualTo("PE");
		assertThat(saved.getRole()).isEqualTo(UserRole.STUDENT);
		assertThat(saved.getXpTotal()).isZero();
		assertThat(saved.getEmailVerifiedAt()).isNull();
		assertThat(saved.isActive()).isTrue();
	}

	/** Permite criação de conta com perfil PARTNER e campos opcionais nulos. */
	@Test
	void shouldCreatePartnerWithOptionalFieldsNull() {
		CreateUserRequest request =
				new CreateUserRequest(
						"Instituto Tech",
						"contato@institutotech.org",
						"Parceiro@2026",
						"   ",
						null,
						"",
						UserRole.PARTNER);

		when(userRepository.existsByEmailIgnoreCase("contato@institutotech.org")).thenReturn(false);
		when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

		userService.createUser(request, adminId);

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		verify(userRepository).saveAndFlush(captor.capture());

		User saved = captor.getValue();
		assertThat(saved.getRole()).isEqualTo(UserRole.PARTNER);
		assertThat(saved.getBio()).isNull();
		assertThat(saved.getCity()).isNull();
		assertThat(saved.getStateUf()).isNull();
		assertThat(saved.getXpTotal()).isZero();
	}

	/** Bloqueia tentativa de escalação de privilégio ao criar conta ADMIN pelo cadastro público. */
	@Test
	void shouldRejectAdminRoleOnPublicUserCreation() {
		CreateUserRequest request =
				new CreateUserRequest(
						"Invasor",
						"admin@chama.org",
						"SenhaForte@2026",
						null,
						null,
						null,
						UserRole.ADMIN);

		assertThatThrownBy(() -> userService.createUser(request, adminId))
				.isInstanceOf(AppException.class)
				.satisfies(
						ex -> {
							AppException appEx = (AppException) ex;
							assertThat(appEx.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
							assertThat(appEx.getCode()).isEqualTo("INVALID_USER_ROLE");
						});

		verify(userRepository, never()).saveAndFlush(any());
	}

	/** Rejeita e-mail duplicado retornando 409 EMAIL_ALREADY_EXISTS. */
	@Test
	void shouldRejectDuplicateEmail() {
		CreateUserRequest request =
				new CreateUserRequest(
						"João",
						"joao@chama.org",
						"SenhaForte@2026",
						null,
						null,
						null,
						UserRole.STUDENT);

		when(userRepository.existsByEmailIgnoreCase("joao@chama.org")).thenReturn(true);

		assertThatThrownBy(() -> userService.createUser(request, adminId))
				.isInstanceOf(AppException.class)
				.satisfies(
						ex -> {
							AppException appEx = (AppException) ex;
							assertThat(appEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
							assertThat(appEx.getCode()).isEqualTo("EMAIL_ALREADY_EXISTS");
						});

		verify(userRepository, never()).saveAndFlush(any());
	}

	/** Mapeia violação concorrente de UNIQUE no banco para 409 EMAIL_ALREADY_EXISTS. */
	@Test
	void shouldMapConcurrentUniqueViolationToConflict() {
		CreateUserRequest request =
				new CreateUserRequest(
						"João",
						"joao@chama.org",
						"SenhaForte@2026",
						null,
						null,
						null,
						UserRole.STUDENT);

		when(userRepository.existsByEmailIgnoreCase("joao@chama.org")).thenReturn(false);
		when(userRepository.saveAndFlush(any(User.class)))
				.thenThrow(new DataIntegrityViolationException("uk_users_email"));

		assertThatThrownBy(() -> userService.createUser(request, adminId))
				.isInstanceOf(AppException.class)
				.satisfies(
						ex -> {
							AppException appEx = (AppException) ex;
							assertThat(appEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
							assertThat(appEx.getCode()).isEqualTo("EMAIL_ALREADY_EXISTS");
						});
	}
}
