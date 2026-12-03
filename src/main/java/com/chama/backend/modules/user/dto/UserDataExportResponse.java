package com.chama.backend.modules.user.dto;

import com.chama.backend.modules.company.model.CompanyVerificationStatus;
import com.chama.backend.modules.event.dto.UserEventRegistrationResponse;
import com.chama.backend.modules.quiz.dto.UserQuizAttemptSummaryResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Pacote portátil de exportação dos dados pessoais mantidos pela plataforma para o titular
 * autenticado (LGPD Art. 18, V). Nunca inclui hashes de senha, chaves ou refresh tokens.
 */
public record UserDataExportResponse(
		Instant exportedAt,
		UserProfileResponse profile,
		LegalConsentExport legalConsent,
		StudentProfileExport studentProfile,
		PartnerCompanyExport partnerCompany,
		List<UserEventRegistrationResponse> eventRegistrations,
		List<UserQuizAttemptSummaryResponse> quizAttempts) {

	/** Registro auditável do aceite legal dos Termos e Política de Privacidade. */
	public record LegalConsentExport(String termsVersion, Instant termsAcceptedAt) {}

	/** Dados complementares de perfil de estudante/menor mantidos sob LGPD Art. 14. */
	public record StudentProfileExport(
			LocalDate birthDate, String city, String neighborhood, Instant guardianConsentAt) {}

	/** Resumo seguro dos dados corporativos do titular PARTNER (CNPJ mascarado). */
	public record PartnerCompanyExport(
			UUID id,
			String slug,
			String companyName,
			String cnpjMasked,
			String corporateEmail,
			String industry,
			String city,
			String stateUf,
			CompanyVerificationStatus verificationStatus,
			Instant createdAt) {}
}
