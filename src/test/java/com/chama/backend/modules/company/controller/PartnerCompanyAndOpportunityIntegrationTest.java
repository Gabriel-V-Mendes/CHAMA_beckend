package com.chama.backend.modules.company.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.chama.backend.core.security.JwtTokenService;
import com.chama.backend.modules.auth.repository.RefreshTokenRepository;
import com.chama.backend.modules.company.model.PartnerCompany;
import com.chama.backend.modules.company.repository.PartnerCompanyRepository;
import com.chama.backend.modules.company.repository.PartnerOpportunityRepository;
import com.chama.backend.modules.event.repository.EventRepository;
import com.chama.backend.modules.user.model.User;
import com.chama.backend.modules.user.model.UserRole;
import com.chama.backend.modules.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes end-to-end da página de empresas parceiras, oportunidades (curso, evento, vaga_trabalho) e
 * controles de segurança/LGPD (criptografia AES-256-GCM, BOLA/IDOR, Mass Assignment, XSS/SSRF).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PartnerCompanyAndOpportunityIntegrationTest {

	private static final String VALID_CNPJ_A = "11.222.333/0001-81";
	private static final String VALID_CNPJ_B = "11.444.777/0001-61";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private PartnerOpportunityRepository opportunityRepository;

	@Autowired
	private PartnerCompanyRepository companyRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JwtTokenService jwtTokenService;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		opportunityRepository.deleteAll();
		eventRepository.deleteAll();
		companyRepository.deleteAll();
		refreshTokenRepository.deleteAll();
		userRepository.deleteAll();
	}

	/**
	 * Fluxo completo: cadastro seguro com CNPJ cifrado no BD -> empresa pendente oculta na vitrine ->
	 * aprovação ADMIN -> criação e publicação de curso/evento/vaga -> vitrine pública sem vazar CNPJ.
	 */
	@Test
	void shouldRegisterEncryptCnpjApproveAndPublishOpportunities() throws Exception {
		String registerJson =
				registerPayload("Tech Sul Inovação", VALID_CNPJ_A, "rh@techsul.com.br");

		String registerResponse =
				mockMvc
						.perform(
								post("/api/v1/partner-companies/register")
										.with(req -> {
											req.setRemoteAddr("198.51.100.30");
											return req;
										})
										.contentType(MediaType.APPLICATION_JSON)
										.content(registerJson))
						.andExpect(status().isCreated())
						.andExpect(header().string("Referrer-Policy", "no-referrer"))
						.andExpect(jsonPath("$.access_token").isNotEmpty())
						.andExpect(jsonPath("$.refresh_token").isNotEmpty())
						.andExpect(jsonPath("$.company.verification_status").value("pending_review"))
						.andExpect(jsonPath("$.company.cnpj_masked").value("**.***.***/**01-81"))
						.andExpect(jsonPath("$.company.cnpj").doesNotExist())
						.andReturn()
						.getResponse()
						.getContentAsString();

		String companyToken = JsonPath.read(registerResponse, "$.access_token");
		String companyId = JsonPath.read(registerResponse, "$.company.id");
		String companySlug = JsonPath.read(registerResponse, "$.company.slug");

		// Verifica criptografia em repouso no banco: CNPJ nunca armazenado em texto claro
		PartnerCompany persisted = companyRepository.findById(UUID.fromString(companyId)).orElseThrow();
		assertThat(persisted.getCnpjEncrypted()).startsWith("v1:").doesNotContain("11222333000181");
		assertThat(persisted.getCorporateEmailEncrypted()).startsWith("v1:").doesNotContain("rh@techsul.com.br");
		assertThat(persisted.getCnpjHash()).hasSize(64);

		// Enquanto PENDING_REVIEW, não aparece na vitrine pública
		mockMvc
				.perform(get("/api/v1/partner-companies"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(0));

		mockMvc
				.perform(get("/api/v1/partner-companies/" + companySlug))
				.andExpect(status().isNotFound());

		// Cria rascunho de oportunidade (vaga_trabalho) antes da aprovação
		String jobPayload =
				"""
				{
				  "type": "vaga_trabalho",
				  "title": "Estágio em Desenvolvimento Back-end",
				  "description": "Vaga afirmativa para jovens de escolas públicas.",
				  "modality": "hibrido",
				  "city": "porto alegre",
				  "state_uf": "rs",
				  "application_url": "https://carreiras.example.org/estagio-java",
				  "expires_at": "%s"
				}
				""".formatted(Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS));

		String createdOpp =
				mockMvc
						.perform(
								post("/api/v1/opportunities")
										.header("Authorization", "Bearer " + companyToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(jobPayload))
						.andExpect(status().isCreated())
						.andExpect(jsonPath("$.type").value("vaga_trabalho"))
						.andExpect(jsonPath("$.city").value("Porto Alegre"))
						.andExpect(jsonPath("$.status").value("draft"))
						.andReturn()
						.getResponse()
						.getContentAsString();
		String oppId = JsonPath.read(createdOpp, "$.id");

		// Tentativa de publicar antes da aprovação ADMIN é bloqueada com 403 COMPANY_NOT_APPROVED
		mockMvc
				.perform(
						post("/api/v1/opportunities/" + oppId + "/publish")
								.header("Authorization", "Bearer " + companyToken))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("COMPANY_NOT_APPROVED"));

		// ADMIN aprova a empresa
		String adminToken = tokenFor(UserRole.ADMIN);
		mockMvc
				.perform(
						post("/api/v1/partner-companies/" + companyId + "/approve")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.verification_status").value("approved"));

		// Agora a empresa publica a vaga
		mockMvc
				.perform(
						post("/api/v1/opportunities/" + oppId + "/publish")
								.header("Authorization", "Bearer " + companyToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("published"));

		// Vitrine pública exibe a empresa SEM expor CNPJ, e-mail corporativo ou owner_user_id
		mockMvc
				.perform(get("/api/v1/partner-companies/" + companySlug))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.company_name").value("Tech Sul Inovação"))
				.andExpect(jsonPath("$.industry").value("Tecnologia"))
				.andExpect(jsonPath("$.linkedin_url").value("https://linkedin.com/company/techsul"))
				.andExpect(jsonPath("$.cnpj").doesNotExist())
				.andExpect(jsonPath("$.cnpj_masked").doesNotExist())
				.andExpect(jsonPath("$.corporate_email").doesNotExist());

		// Listagem pública de oportunidades com filtro por tipo "vaga_trabalho"
		mockMvc
				.perform(get("/api/v1/opportunities").param("type", "vaga_trabalho"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].company_slug").value(companySlug));

		// Listagem de oportunidades da página da empresa
		mockMvc
				.perform(get("/api/v1/partner-companies/" + companySlug + "/opportunities"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1));
	}

	/** Regressão de segurança: rejeita CNPJ inválido, CNPJ duplicado, Mass Assignment e XSS/SSRF. */
	@Test
	void shouldEnforceCnpjValidationUniquenessAntiMassAssignmentAndSafeUrls() throws Exception {
		// CNPJ com dígito verificador inválido -> 422
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(req -> {
									req.setRemoteAddr("198.51.100.31");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(registerPayload("Empresa Fake", "11.222.333/0001-99", "a@fake.com.br")))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

		// Cadastro válido
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(req -> {
									req.setRemoteAddr("198.51.100.32");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(registerPayload("Empresa A", VALID_CNPJ_A, "contato@empresaa.com.br")))
				.andExpect(status().isCreated());

		// Mesmo CNPJ com outro e-mail -> 409 CNPJ_ALREADY_EXISTS (via blind index HMAC)
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(req -> {
									req.setRemoteAddr("198.51.100.33");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(registerPayload("Empresa A Clone", "11222333000181", "outro@empresaa.com.br")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("CNPJ_ALREADY_EXISTS"));

		// Mass Assignment (campo desconhecido verification_status) -> 400 MALFORMED_REQUEST
		String massAssignment =
				registerPayload("Empresa B", VALID_CNPJ_B, "contato@empresab.com.br")
						.replace("\"terms_version\": \"2026-11\"", "\"terms_version\": \"2026-11\", \"verification_status\": \"approved\"");
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(req -> {
									req.setRemoteAddr("198.51.100.34");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(massAssignment))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));

		// XSS / SSRF na URL de rede social -> 422 VALIDATION_ERROR
		String ssrfPayload =
				registerPayload("Empresa B", VALID_CNPJ_B, "contato@empresab.com.br")
						.replace("https://linkedin.com/company/techsul", "http://169.254.169.254/latest/meta-data/");
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(req -> {
									req.setRemoteAddr("198.51.100.35");
									return req;
								})
								.contentType(MediaType.APPLICATION_JSON)
								.content(ssrfPayload))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	/** Regressão BOLA/IDOR e LGPD Art. 18: empresa B não altera oportunidade da empresa A; DELETE /me anonimiza tudo. */
	@Test
	void shouldProtectOpportunitiesAgainstBolaAndSupportLgpdDeletion() throws Exception {
		String respA =
				mockMvc
						.perform(
								post("/api/v1/partner-companies/register")
										.with(req -> {
											req.setRemoteAddr("198.51.100.36");
											return req;
										})
										.contentType(MediaType.APPLICATION_JSON)
										.content(registerPayload("Empresa Alfa", VALID_CNPJ_A, "alfa@empresa.com.br")))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String tokenA = JsonPath.read(respA, "$.access_token");
		String companyIdA = JsonPath.read(respA, "$.company.id");

		String respB =
				mockMvc
						.perform(
								post("/api/v1/partner-companies/register")
										.with(req -> {
											req.setRemoteAddr("198.51.100.37");
											return req;
										})
										.contentType(MediaType.APPLICATION_JSON)
										.content(registerPayload("Empresa Beta", VALID_CNPJ_B, "beta@empresa.com.br")))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String tokenB = JsonPath.read(respB, "$.access_token");

		String coursePayload =
				"""
				{
				  "type": "curso",
				  "title": "Bootcamp Gratuito de Java",
				  "description": "Curso online para iniciantes.",
				  "modality": "online",
				  "application_url": "https://cursos.example.org/java"
				}
				""";
		String oppResp =
				mockMvc
						.perform(
								post("/api/v1/opportunities")
										.header("Authorization", "Bearer " + tokenA)
										.contentType(MediaType.APPLICATION_JSON)
										.content(coursePayload))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String oppId = JsonPath.read(oppResp, "$.id");

		// Empresa B tenta editar ou excluir oportunidade da Empresa A -> 404 (BOLA/IDOR)
		mockMvc
				.perform(
						patch("/api/v1/opportunities/" + oppId)
								.header("Authorization", "Bearer " + tokenB)
								.contentType(MediaType.APPLICATION_JSON)
								.content(coursePayload))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("OPPORTUNITY_NOT_FOUND"));

		mockMvc
				.perform(
						delete("/api/v1/opportunities/" + oppId).header("Authorization", "Bearer " + tokenB))
				.andExpect(status().isNotFound());

		// Empresa A solicita exclusão/anonimização definitiva (LGPD Art. 18)
		mockMvc
				.perform(delete("/api/v1/partner-companies/me").header("Authorization", "Bearer " + tokenA))
				.andExpect(status().isNoContent());

		PartnerCompany deletedCompany =
				companyRepository.findById(UUID.fromString(companyIdA)).orElseThrow();
		assertThat(deletedCompany.getDeletedAt()).isNotNull();
		assertThat(deletedCompany.getCompanyName()).isEqualTo("Empresa removida");
		assertThat(deletedCompany.getCnpjLast4()).isEqualTo("0000");

		// Token da Empresa A deixa de funcionar imediatamente
		mockMvc
				.perform(get("/api/v1/partner-companies/me").header("Authorization", "Bearer " + tokenA))
				.andExpect(status().isUnauthorized());
	}

	/**
	 * Regressão de segurança e LGPD: empresa PENDING_REVIEW não pode publicar eventos públicos
	 * (403 COMPANY_NOT_APPROVED), e DELETE /api/v1/users/me também anonimiza a empresa parceira.
	 */
	@Test
	void shouldBlockUnapprovedCompanyFromPublishingEventsAndAnonymizeCompanyOnDeleteUserMe()
			throws Exception {
		String regJson =
				mockMvc
						.perform(
								post("/api/v1/partner-companies/register")
										.with(
												req -> {
													req.setRemoteAddr("198.51.100.70");
													return req;
												})
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												registerPayload("Empresa Pendente", VALID_CNPJ_A, "pendente@empresa.org")))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String partnerToken = JsonPath.read(regJson, "$.access_token");
		String companyId = JsonPath.read(regJson, "$.company.id");

		// Cria rascunho de evento, mas tentativa de publicar enquanto PENDING_REVIEW é bloqueada com 403.
		Instant startsAt = Instant.now().plus(20, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		String eventBody =
				"""
				{
				  "title": "Workshop Pendente",
				  "description": "Tentativa antes de aprovação.",
				  "category": "workshop",
				  "modality": "online",
				  "online_url": "https://meet.example.org/pendente",
				  "starts_at": "%s",
				  "ends_at": "%s"
				}
				""".formatted(startsAt, startsAt.plus(2, ChronoUnit.HOURS));

		String eventJson =
				mockMvc
						.perform(
								post("/api/v1/events")
										.header("Authorization", "Bearer " + partnerToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(eventBody))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String eventId = JsonPath.read(eventJson, "$.id");

		mockMvc
				.perform(
						post("/api/v1/events/" + eventId + "/publish")
								.header("Authorization", "Bearer " + partnerToken))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("COMPANY_NOT_APPROVED"));

		// Precedência BOLA/IDOR: evento inexistente/alheio retorna 404 antes de 403 COMPANY_NOT_APPROVED
		mockMvc
				.perform(
						post("/api/v1/events/" + UUID.randomUUID() + "/publish")
								.header("Authorization", "Bearer " + partnerToken))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));

		// ADMIN também não pode publicar rascunho de empresa ainda PENDING_REVIEW
		String adminToken = tokenFor(UserRole.ADMIN);
		mockMvc
				.perform(
						post("/api/v1/events/" + eventId + "/publish")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("COMPANY_NOT_APPROVED"));

		// Após aprovação e publicação do evento, suspender a empresa cancela e oculta imediatamente o evento
		mockMvc
				.perform(
						post("/api/v1/partner-companies/" + companyId + "/approve")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk());
		mockMvc
				.perform(
						post("/api/v1/events/" + eventId + "/publish")
								.header("Authorization", "Bearer " + partnerToken))
				.andExpect(status().isOk());
		mockMvc
				.perform(
						post("/api/v1/partner-companies/" + companyId + "/suspend")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk());
		mockMvc
				.perform(get("/api/v1/events/" + eventId))
				.andExpect(status().isNotFound());

		// Exclusão via DELETE /api/v1/users/me também anonimiza a PartnerCompany vinculada (LGPD Art. 18).
		mockMvc
				.perform(delete("/api/v1/users/me").header("Authorization", "Bearer " + partnerToken))
				.andExpect(status().isNoContent());

		PartnerCompany anonymized =
				companyRepository.findById(UUID.fromString(companyId)).orElseThrow();
		assertThat(anonymized.getDeletedAt()).isNotNull();
		assertThat(anonymized.getCompanyName()).isEqualTo("Empresa removida");
		assertThat(anonymized.getCnpjLast4()).isEqualTo("0000");
	}

	/**
	 * Regressão da revisão do @akaMaverick (PR #4, Opção A): ADMIN não pode criar oportunidade em
	 * POST /api/v1/opportunities (403 FORBIDDEN em vez de 404 COMPANY_NOT_FOUND), mas mantém gestão
	 * completa (listar /managed, editar, publicar, encerrar e remover) sobre oportunidades existentes.
	 */
	@Test
	void shouldForbidAdminFromCreatingOpportunityWhileKeepingAdminModerationAccess() throws Exception {
		String adminToken = tokenFor(UserRole.ADMIN);
		String oppPayload =
				"""
				{
				  "type": "curso",
				  "title": "Curso criado por admin",
				  "description": "Tentativa administrativa que deve retornar 403.",
				  "modality": "online",
				  "application_url": "https://cursos.example.org/admin"
				}
				""";

		// ADMIN tentando criar oportunidade -> 403 FORBIDDEN (Opção A)
		mockMvc
				.perform(
						post("/api/v1/opportunities")
								.header("Authorization", "Bearer " + adminToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(oppPayload))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

		// ADMIN tentando acessar /api/v1/partner-companies/me -> 403 FORBIDDEN (exclusivo PARTNER)
		mockMvc
				.perform(get("/api/v1/partner-companies/me").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		mockMvc
				.perform(delete("/api/v1/partner-companies/me").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

		// Empresa parceira cria a oportunidade e ADMIN consegue moderar/listar/editar/remover
		String regResp =
				mockMvc
						.perform(
								post("/api/v1/partner-companies/register")
										.with(
												req -> {
													req.setRemoteAddr("198.51.100.71");
													return req;
												})
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												registerPayload("Empresa Moderada", VALID_CNPJ_B, "mod@empresa.org")))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String partnerToken = JsonPath.read(regResp, "$.access_token");
		String companyId = JsonPath.read(regResp, "$.company.id");

		String oppResp =
				mockMvc
						.perform(
								post("/api/v1/opportunities")
										.header("Authorization", "Bearer " + partnerToken)
										.contentType(MediaType.APPLICATION_JSON)
										.content(oppPayload))
						.andExpect(status().isCreated())
						.andReturn()
						.getResponse()
						.getContentAsString();
		String oppId = JsonPath.read(oppResp, "$.id");

		mockMvc
				.perform(
						get("/api/v1/opportunities/managed").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1));

		mockMvc
				.perform(
						delete("/api/v1/opportunities/" + oppId)
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isNoContent());

		// Empresa suspensa pelo ADMIN fica impedida de criar novas oportunidades (403 COMPANY_NOT_APPROVED)
		mockMvc
				.perform(
						post("/api/v1/partner-companies/" + companyId + "/suspend")
								.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.verification_status").value("suspended"));

		mockMvc
				.perform(
						post("/api/v1/opportunities")
								.header("Authorization", "Bearer " + partnerToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content(oppPayload))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("COMPANY_NOT_APPROVED"));
	}

	/**
	 * Regressão da revisão do @akaMaverick (PR #4): cadastro aceita CNPJ alfanumérico oficial
	 * (IN RFB nº 2.229/2024), mascara corretamente os 4 caracteres finais e bloqueia duplicidade
	 * independentemente de caixa ou pontuação.
	 */
	@Test
	void shouldAcceptOfficialAlphanumericCnpjAndDetectCaseInsensitiveDuplicate() throws Exception {
		// CNPJ alfanumérico oficial SERPRO/RFB: 12.ABC.345/01DE-35
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(
										req -> {
											req.setRemoteAddr("198.51.100.72");
											return req;
										})
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										registerPayload("Alfa Tech Inclusão", "12.ABC.345/01DE-35", "alfa@empresa.org")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.company.cnpj_masked").value("**.***.***/**DE-35"));

		// Mesmo CNPJ em minúsculas e sem pontuação -> 409 CNPJ_ALREADY_EXISTS (blind index canônico)
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(
										req -> {
											req.setRemoteAddr("198.51.100.73");
											return req;
										})
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										registerPayload("Alfa Clone", "12abc34501de35", "alfa2@empresa.org")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("CNPJ_ALREADY_EXISTS"));

		// CNPJ alfanumérico com DV inválido -> 422 VALIDATION_ERROR
		mockMvc
				.perform(
						post("/api/v1/partner-companies/register")
								.with(
										req -> {
											req.setRemoteAddr("198.51.100.74");
											return req;
										})
								.contentType(MediaType.APPLICATION_JSON)
								.content(
										registerPayload("Alfa Inválido", "12.ABC.345/01DE-36", "alfa3@empresa.org")))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
	}

	private String registerPayload(String companyName, String cnpj, String email) {
		return """
				{
				  "company_name": "%s",
				  "cnpj": "%s",
				  "corporate_email": "%s",
				  "password": "EmpresaForte@2026!",
				  "logo_url": "https://cdn.example.org/logos/techsul.png",
				  "description": "Somos uma empresa de tecnologia focada em inclusão produtiva.",
				  "what_we_do": "Desenvolvemos software e programas de formação gratuita para jovens.",
				  "industry": "Tecnologia",
				  "city": "porto alegre",
				  "state_uf": "rs",
				  "website_url": "https://techsul.example.org",
				  "linkedin_url": "https://linkedin.com/company/techsul",
				  "instagram_url": "https://instagram.com/techsul",
				  "youtube_url": "https://youtube.com/@techsul",
				  "terms_accepted": true,
				  "terms_version": "2026-11"
				}
				""".formatted(companyName, cnpj, email);
	}

	private String tokenFor(UserRole role) {
		User user =
				userRepository.saveAndFlush(
						new User(
								"Admin CHAMA",
								role.getValue() + "-" + UUID.randomUUID() + "@chama.org",
								"hash",
								"Porto Alegre",
								role,
								"2026-11",
								Instant.now()));
		return jwtTokenService.generateAccessToken(user, Instant.now());
	}
}
