package com.chama.backend.core.exception;

import java.sql.SQLException;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Inspeciona exceções de integridade do banco (PostgreSQL e H2) para diferenciar violações de
 * unicidade (SQLState 23505) de outros erros de schema/NOT NULL/CHECK.
 */
public final class DatabaseConstraintUtils {

	private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

	private DatabaseConstraintUtils() {}

	/**
	 * Retorna {@code true} se a exceção representar violação de unicidade (SQLState 23505) ou
	 * mencionar explicitamente o nome da constraint esperada.
	 */
	public static boolean isUniqueViolation(
			DataIntegrityViolationException exception, String expectedConstraintName) {
		String expectedLower =
				expectedConstraintName != null ? expectedConstraintName.toLowerCase(Locale.ROOT) : null;

		Throwable cursor = exception;
		while (cursor != null) {
			if (cursor instanceof SQLException sqlEx
					&& UNIQUE_VIOLATION_SQL_STATE.equals(sqlEx.getSQLState())) {
				return true;
			}
			String message = cursor.getMessage();
			if (message != null && expectedLower != null) {
				if (message.toLowerCase(Locale.ROOT).contains(expectedLower)) {
					return true;
				}
			}
			cursor = cursor.getCause();
		}
		return false;
	}
}
