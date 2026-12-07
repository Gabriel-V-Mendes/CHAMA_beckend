package com.chama.backend.modules.user.controller;

import com.chama.backend.modules.user.dto.CreateUserRequest;
import com.chama.backend.modules.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints REST do domínio de usuários. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	/**
	 * Cadastra um novo usuário no banco e retorna 204 No Content em caso de sucesso.
	 *
	 * <p>Esclarecimento sobre o comentário de revisão do @akaMaverick (PR #3): "Só pra entendimento,
	 * qual a diferença entre esse endpoint e o do AuthController?". Diferença: este endpoint realiza o
	 * cadastro geral de usuários permitindo escolher o papel {@code student} ou {@code partner} e
	 * campos de perfil ({@code bio}, {@code state_uf}), retornando {@code 204 No Content} sem emitir
	 * tokens JWT (e será restringido a {@code ADMIN} no endurecimento de segurança seguinte); já
	 * {@code POST /api/v1/auth/register} no {@code AuthController} é o autocadastro exclusivo de
	 * estudantes com validação LGPD Art. 14 (data de nascimento, termos e consentimento de responsável)
	 * retornando {@code 201 Created} com tokens JWT de sessão.
	 */
	@PostMapping
	public ResponseEntity<Void> create(@Valid @RequestBody CreateUserRequest request) {
		userService.createUser(request);
		return ResponseEntity.noContent().build();
	}
}
