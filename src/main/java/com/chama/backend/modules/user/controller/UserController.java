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

	/** Cadastra um novo usuário no banco e retorna 204 No Content em caso de sucesso. */
	@PostMapping
	public ResponseEntity<Void> create(@Valid @RequestBody CreateUserRequest request) {
		userService.createUser(request);
		return ResponseEntity.noContent().build();
	}
}
