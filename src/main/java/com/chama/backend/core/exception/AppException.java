package com.chama.backend.core.exception;

import org.springframework.http.HttpStatus;

/** Exceção base de regras de negócio e segurança mapeada para código HTTP controlado. */
public class AppException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final HttpStatus status;
	private final String code;

	public AppException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	/** Retorna o código HTTP associado à violação de domínio/segurança. */
	public HttpStatus getStatus() {
		return status;
	}

	/** Retorna o código semântico estável (ex.: EMAIL_ALREADY_EXISTS) retornado no JSON de erro. */
	public String getCode() {
		return code;
	}

	/** Cria exceção HTTP 409 Conflict (duplicidade, lotação ou estado conflitante). */
	public static AppException conflict(String code, String message) {
		return new AppException(HttpStatus.CONFLICT, code, message);
	}

	/** Cria exceção HTTP 401 Unauthorized (credenciais ou token inválidos/expirados). */
	public static AppException unauthorized(String code, String message) {
		return new AppException(HttpStatus.UNAUTHORIZED, code, message);
	}

	/** Cria exceção HTTP 403 Forbidden (papel ou aprovação insuficiente para o recurso). */
	public static AppException forbidden(String code, String message) {
		return new AppException(HttpStatus.FORBIDDEN, code, message);
	}

	/** Cria exceção HTTP 422 Unprocessable Content (violação de regra de negócio/LGPD). */
	public static AppException unprocessable(String code, String message) {
		return new AppException(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
	}

	/** Cria exceção HTTP 404 Not Found (também usado para ocultar recursos de terceiros em BOLA/IDOR). */
	public static AppException notFound(String code, String message) {
		return new AppException(HttpStatus.NOT_FOUND, code, message);
	}

	/** Cria exceção HTTP 429 Too Many Requests para limites de taxa excedidos. */
	public static AppException tooManyRequests(String message) {
		return new AppException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED", message);
	}
}
