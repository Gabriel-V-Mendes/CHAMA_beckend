package com.chama.backend.core.dto;

import com.chama.backend.core.exception.AppException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Utilitário para validar e converter parâmetros de paginação (?page=1&page_size=20, máx 100). */
public final class PaginationParams {

	/** Página inicial padrão (base 1). */
	public static final int DEFAULT_PAGE = 1;
	/** Quantidade padrão de itens por página. */
	public static final int DEFAULT_PAGE_SIZE = 20;
	/** Limite máximo de itens por página (Spec 02). */
	public static final int MAX_PAGE_SIZE = 100;

	private PaginationParams() {}

	/** Constrói um Pageable (base 0) validando limites definidos na Spec 02. */
	public static Pageable of(Integer page, Integer pageSize, Sort sort) {
		int resolvedPage = page != null ? page : DEFAULT_PAGE;
		int resolvedSize = pageSize != null ? pageSize : DEFAULT_PAGE_SIZE;
		Sort resolvedSort = sort != null ? sort : Sort.unsorted();

		if (resolvedPage < 1) {
			throw AppException.unprocessable(
					"INVALID_PAGINATION", "O parâmetro 'page' deve ser maior ou igual a 1.");
		}
		if (resolvedSize < 1 || resolvedSize > MAX_PAGE_SIZE) {
			throw AppException.unprocessable(
					"INVALID_PAGINATION",
					"O parâmetro 'page_size' deve estar entre 1 e " + MAX_PAGE_SIZE + ".");
		}
		return PageRequest.of(resolvedPage - 1, resolvedSize, resolvedSort);
	}
}
