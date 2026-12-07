package com.chama.backend.core.exception;

import com.chama.backend.core.exception.ApiErrorResponse.FieldIssue;
import com.chama.backend.core.security.RequestIdFilter;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Intercepta exceções da API e devolve erros padronizados sem vazar stack trace ou PII. */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private static final Pattern CAMEL_TO_SNAKE = Pattern.compile("([a-z0-9])([A-Z])");

	/** Trata falhas de Bean Validation (@Valid) em campos e nível de objeto retornando 422. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
		List<FieldIssue> details = new ArrayList<>();
		for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
			details.add(toFieldIssue(fieldError));
		}
		for (ObjectError globalError : ex.getBindingResult().getGlobalErrors()) {
			String issue =
					globalError.getDefaultMessage() != null ? globalError.getDefaultMessage() : "Valor inválido";
			details.add(new FieldIssue(toSnakeCase(globalError.getObjectName()), issue));
		}
		return buildResponse(
				HttpStatus.UNPROCESSABLE_CONTENT,
				"VALIDATION_ERROR",
				"Os dados enviados são inválidos.",
				details);
	}

	/** Trata falhas de validação de parâmetros/constraints diretas retornando 422. */
	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
			ConstraintViolationException ex) {
		List<FieldIssue> details =
				ex.getConstraintViolations().stream()
						.map(
								violation -> {
									String path = violation.getPropertyPath().toString();
									int lastDot = path.lastIndexOf('.');
									String field = lastDot >= 0 ? path.substring(lastDot + 1) : path;
									String issue =
											violation.getMessage() != null ? violation.getMessage() : "Valor inválido";
									return new FieldIssue(toSnakeCase(field), issue);
								})
						.toList();
		return buildResponse(
				HttpStatus.UNPROCESSABLE_CONTENT,
				"VALIDATION_ERROR",
				"Os dados enviados são inválidos.",
				details);
	}

	/** Trata JSON malformado ou campos desconhecidos rejeitados pelo Jackson (400). */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiErrorResponse> handleUnreadable() {
		// Oculta detalhes de deserialização para não expor classes internas (anti-Mass Assignment).
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"MALFORMED_REQUEST",
				"Corpo da requisição inválido ou com campos não permitidos.",
				List.of());
	}

	/** Trata parâmetros obrigatórios ausentes ou headers/cookies inválidos retornando 400. */
	@ExceptionHandler(ServletRequestBindingException.class)
	public ResponseEntity<ApiErrorResponse> handleBindingError() {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"INVALID_PARAMETER",
				"Parâmetro obrigatório ausente ou inválido.",
				List.of());
	}

	/** Trata parâmetros de rota/query com tipo inválido (ex.: id que não é UUID) retornando 400. */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
			MethodArgumentTypeMismatchException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"INVALID_PARAMETER",
				"Parâmetro da requisição em formato inválido.",
				List.of(new FieldIssue(toSnakeCase(ex.getName()), "Formato inválido")));
	}

	/** Trata rotas inexistentes retornando 404 padronizado no envelope RFC 7807 simplificado. */
	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNoResourceFound() {
		return buildResponse(
				HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Recurso não encontrado.", List.of());
	}

	/** Trata método HTTP não suportado pela rota retornando 405. */
	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleMethodNotSupported() {
		return buildResponse(
				HttpStatus.METHOD_NOT_ALLOWED,
				"METHOD_NOT_ALLOWED",
				"Método HTTP não permitido para este endpoint.",
				List.of());
	}

	/** Trata Content-Type não suportado retornando 415. */
	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleUnsupportedMediaType() {
		return buildResponse(
				HttpStatus.UNSUPPORTED_MEDIA_TYPE,
				"UNSUPPORTED_MEDIA_TYPE",
				"Tipo de conteúdo (Content-Type) não suportado. Use application/json.",
				List.of());
	}

	/** Trata exceções de regra de negócio mapeando status e código controlado. */
	@ExceptionHandler(AppException.class)
	public ResponseEntity<ApiErrorResponse> handleAppException(AppException ex) {
		return buildResponse(ex.getStatus(), ex.getCode(), ex.getMessage(), List.of());
	}

	/** Trata acessos negados por falta de permissão (RBAC) retornando 403. */
	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiErrorResponse> handleAccessDenied() {
		return buildResponse(
				HttpStatus.FORBIDDEN,
				"FORBIDDEN",
				"Você não tem permissão para acessar este recurso.",
				List.of());
	}

	/** Fallback para erros inesperados retornando 500 com request_id e origem sanitizada em log. */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex) {
		// Registra apenas request_id, classe e origem do stack frame (sem ex.getMessage() para evitar PII).
		log.error(
				"Erro interno não tratado [request_id={}, exception={}, origin={}]",
				currentRequestId(),
				ex.getClass().getSimpleName(),
				topOriginFrame(ex));
		return buildResponse(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"INTERNAL_ERROR",
				"Erro interno inesperado. Tente novamente mais tarde.",
				List.of());
	}

	private ResponseEntity<ApiErrorResponse> buildResponse(
			HttpStatus status, String code, String message, List<FieldIssue> details) {
		List<FieldIssue> safeDetails = details.isEmpty() ? null : details;
		return ResponseEntity.status(status)
				.body(ApiErrorResponse.of(code, message, safeDetails, currentRequestId()));
	}

	private FieldIssue toFieldIssue(FieldError error) {
		String issue =
				error.getDefaultMessage() != null ? error.getDefaultMessage() : "Valor inválido";
		return new FieldIssue(toSnakeCase(error.getField()), issue);
	}

	private String toSnakeCase(String field) {
		if (field == null || field.isBlank()) {
			return "parameter";
		}
		return CAMEL_TO_SNAKE.matcher(field).replaceAll("$1_$2").toLowerCase(Locale.ROOT);
	}

	private String topOriginFrame(Throwable ex) {
		StackTraceElement[] frames = ex.getStackTrace();
		if (frames == null || frames.length == 0) {
			return "unknown";
		}
		for (StackTraceElement frame : frames) {
			if (frame.getClassName().startsWith("com.chama.backend.")) {
				return frame.getClassName() + "#" + frame.getMethodName() + ":" + frame.getLineNumber();
			}
		}
		StackTraceElement first = frames[0];
		return first.getClassName() + "#" + first.getMethodName() + ":" + first.getLineNumber();
	}

	private String currentRequestId() {
		String requestId = MDC.get(RequestIdFilter.MDC_KEY);
		return requestId != null ? requestId : "req_unknown";
	}
}
