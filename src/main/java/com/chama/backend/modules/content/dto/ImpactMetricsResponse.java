package com.chama.backend.modules.content.dto;

import java.util.List;

/** Métricas de impacto institucional + indicadores reais da plataforma para a Home (/). */
public record ImpactMetricsResponse(
		List<HeadlineMetric> highlights,
		long activeStudentsCount,
		long publishedEventsCount,
		long confirmedRegistrationsCount) {

	public record HeadlineMetric(long value, String suffix, String label) {}
}
