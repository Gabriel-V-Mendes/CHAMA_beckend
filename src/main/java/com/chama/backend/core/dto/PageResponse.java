package com.chama.backend.core.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/** Envelope padrão de paginação da API CHAMA (Spec 02, seção 3: { items, meta }). */
public record PageResponse<T>(List<T> items, PageMeta meta) {

	public record PageMeta(int page, int pageSize, long totalItems, int totalPages) {}

	/** Converte uma Page do Spring Data (base 0) para o contrato público (base 1). */
	public static <T> PageResponse<T> from(Page<T> springPage) {
		return new PageResponse<>(
				springPage.getContent(),
				new PageMeta(
						springPage.getNumber() + 1,
						springPage.getSize(),
						springPage.getTotalElements(),
						springPage.getTotalPages()));
	}
}
