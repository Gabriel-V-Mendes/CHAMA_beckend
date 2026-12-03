package com.chama.backend.core.exception;

import java.sql.SQLException;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Inspeciona exceções de integridade do banco (PostgreSQL e H2) para diferenciar violações de
 * unicidade (SQLState 23505) específicas de cada constraint de outros erros de schema/NOT NULL/CHECK.
 */
public final class DatabaseConstraintUtils {

	/** Código SQLState padrão ISO/PostgreSQL/H2 para violação de chave única. */
	private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

	private DatabaseConstraintUtils() {}

	/**
	 * Retorna {@code true} se a exceção representar violação de unicidade (SQLState 23505) associada à
	 * constraint esperada. Quando {@code expectedConstraintName} é informado, exige correspondência
	 * pelo nome da constraint para evitar falsos positivos em tabelas com múltiplas chaves UNIQUE.
	 */
	public static boolean isUniqueViolation(
			DataIntegrityViolationException exception, String expectedConstraintName) {
		String expectedLower =
				expectedConstraintName != null && !expectedConstraintName.isBlank()
						? expectedConstraintName.toLowerCase(Locale.ROOT)
						: null;

		boolean foundSqlException = false;
		boolean foundUniqueSqlState = false;
		boolean matchedConstraintName = false;

		Throwable cursor = exception;
		while (cursor != null) {
			if (cursor instanceof ConstraintViolationException cve) {
				String constraintName = cve.getConstraintName();
				if (expectedLower != null
						&& constraintName != null
						&& constraintName.toLowerCase(Locale.ROOT).contains(expectedLower)) {
					matchedConstraintName = true;
				}
			}
			if (cursor instanceof SQLException sqlEx) {
				foundSqlException = true;
				if (UNIQUE_VIOLATION_SQL_STATE.equals(sqlEx.getSQLState())) {
					foundUniqueSqlState = true;
				}
			}
			String message = cursor.getMessage();
			if (expectedLower != null
					&& message != null
					&& message.toLowerCase(Locale.ROOT).contains(expectedLower)) {
				matchedConstraintName = true;
			}
			cursor = cursor.getCause();
		}

		// Sem nome esperado: qualquer SQLState 23505 caracteriza violação de unicidade.
		if (expectedLower == null) {
			return foundUniqueSqlState;
		}
		// Se houve SQLException real, exige que seja 23505 E corresponda à constraint esperada.
		if (foundSqlException) {
			return foundUniqueSqlState && matchedConstraintName;
		}
		// Em testes unitários com mocks sem SQLException encadeada, aceita a menção à constraint.
		return matchedConstraintName;
	}
}
