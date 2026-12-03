package com.chama.backend.modules.company.dto;

/** Resposta do cadastro de empresa parceira com tokens iniciais de sessão JWT + Refresh opaco. */
public record PartnerCompanyAuthResponse(
		String accessToken,
		String refreshToken,
		String tokenType,
		long expiresIn,
		PartnerCompanyPrivateResponse company) {

	public static PartnerCompanyAuthResponse bearer(
			String accessToken,
			String refreshToken,
			long expiresIn,
			PartnerCompanyPrivateResponse company) {
		return new PartnerCompanyAuthResponse(accessToken, refreshToken, "Bearer", expiresIn, company);
	}
}
