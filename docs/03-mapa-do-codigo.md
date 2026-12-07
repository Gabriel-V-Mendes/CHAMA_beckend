# 03 — Mapa do Código (O Que Cada Arquivo Faz)

Este guia resume o papel de cada arquivo do repositório (até a migração `V9`) para acelerar o onboarding de novos colaboradores.

---

## 1. Raiz, Build, Infraestrutura, CI/CD e Scripts

| Arquivo | O que faz |
| :--- | :--- |
| [`pom.xml`](../pom.xml) | Define Java 25, Spring Boot 4.2.0 e dependências (`webmvc`, `validation`, `actuator`, `data-jpa`, `flyway`, `postgresql`, `security`, `oauth2-resource-server`, `springdoc-openapi-starter-webmvc-ui`, `h2` para testes). |
| [`ChamaBackendApplication.java`](../src/main/java/com/chama/backend/ChamaBackendApplication.java) | Classe principal `@SpringBootApplication` com `@ConfigurationPropertiesScan` e `@EnableScheduling` para rotinas de retenção/limpeza. |
| [`application.properties`](../src/main/resources/application.properties) | Configuração base de produção: datasource PostgreSQL via env vars (fail-fast sem `DB_PASSWORD` vazio), `ddl-auto=validate`, Flyway, Jackson `SNAKE_CASE` + `fail-on-unknown-properties=true`, parâmetros `app.security.*`, CORS sem `localhost`, Actuator restrito e SpringDoc desabilitado por padrão (*fail-closed*). |
| [`application-dev.properties`](../src/main/resources/application-dev.properties) | Defaults locais apenas para perfil `dev` (chaves dev locais, CORS com `localhost:3000`/`5173` e habilitação do Swagger UI / OpenAPI). |
| [`application-test.properties`](../src/main/resources/application-test.properties) | Configura banco em memória H2 no modo PostgreSQL + Flyway para testes rápidos e isolados. |
| [`.env.example`](../.env.example) e [`.env.mcp.example`](../.env.mcp.example) | Templates seguros das variáveis de ambiente da aplicação e do servidor MCP (nunca commitar `.env` ou `.env.mcp`). |
| [`Dockerfile`](../Dockerfile) e [`.dockerignore`](../.dockerignore) | Build multi-stage com JDK 25 / JRE 25, JAR `root:chama` `440`, usuário não-root `chama` e healthcheck dinâmico. |
| [`docker-compose.yml`](../docker-compose.yml) | Orquestra PostgreSQL 17 (`postgres` com init da role `chama_app` `NOSUPERUSER`) e backend Spring Boot (`app` com `read_only`, `cap_drop: ALL`, `no-new-privileges`, portas em `127.0.0.1`). |
| [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) | Esteira CI/DevSecOps: `./mvnw clean verify`, checagem de arquivos sensíveis, ShellCheck, Gitleaks, Trivy (`fs` + `image`) e Docker build. |
| [`.github/CODEOWNERS`](../.github/CODEOWNERS), [`dependabot.yml`](../.github/dependabot.yml), [`PULL_REQUEST_TEMPLATE.md`](../.github/PULL_REQUEST_TEMPLATE.md), [`.gitleaks.toml`](../.gitleaks.toml), [`SECURITY.md`](../SECURITY.md) | Governança de PRs, revisão obrigatória em arquivos críticos, atualizações semanais de dependências e regras de secret scanning. |
| [`scripts/setup-fedora.sh`](../scripts/setup-fedora.sh) | Script idempotente para instalar JDK 25, Maven e PostgreSQL com `scram-sha-256` no Fedora. |
| [`scripts/setup-postgres-security.sh`](../scripts/setup-postgres-security.sh) | Provisiona role `NOSUPERUSER` da app e role `chama_mcp_readonly` com *Column-Level Security* (V1–V9) sem expor senhas em CLI. |
| [`scripts/postgres-init-app-role.sh`](../scripts/postgres-init-app-role.sh) | Script `/docker-entrypoint-initdb.d/` que cria a role `NOSUPERUSER` no container PostgreSQL. |
| [`scripts/mcp-postgres.sh`](../scripts/mcp-postgres.sh) | Wrapper fail-closed (exige `.env.mcp` `chmod 600`/`400`) para o servidor MCP PostgreSQL somente leitura. |
| [`scripts/devsecops-check.sh`](../scripts/devsecops-check.sh) e [`scripts/install-git-hooks.sh`](../scripts/install-git-hooks.sh) | Verificações shift-left locais (arquivos sensíveis, segredos, Gitleaks, ShellCheck, compose, `./mvnw verify`) e instalação do hook `pre-commit`. |

---

## 2. Núcleo Transversal (`src/main/java/com/chama/backend/core/`)

### `core/config/`
- [`AppSecurityProperties.java`](../src/main/java/com/chama/backend/core/config/AppSecurityProperties.java) — `record` `@ConfigurationProperties("app.security")` validando entropia mínima (≥ 32 bytes) e separação NIST SP 800-57 entre `JWT_SECRET`, `DATA_ENCRYPTION_KEY`, `DATA_HASH_PEPPER` e `COLLABORATOR_BOOTSTRAP_TOKEN`, além de BCrypt ≥ 12, TTLs, CORS explícito e rate limit.
- [`OpenApiConfig.java`](../src/main/java/com/chama/backend/core/config/OpenApiConfig.java) — Metadados OpenAPI 3 da API CHAMA e esquema de autenticação `bearerAuth` (`JWT`).
- [`WebEnumConverterConfig.java`](../src/main/java/com/chama/backend/core/config/WebEnumConverterConfig.java) — Conversores de query params `snake_case` para enums de `event`, `contact`, `company` e `user`.

### `core/dto/`
- [`PageResponse.java`](../src/main/java/com/chama/backend/core/dto/PageResponse.java) e [`PaginationParams.java`](../src/main/java/com/chama/backend/core/dto/PaginationParams.java) — Contrato padronizado `{items, meta}` e validação de `?page=1&page_size=20` (máx. 100).

### `core/security/`
- [`RequestIdFilter.java`](../src/main/java/com/chama/backend/core/security/RequestIdFilter.java) — Filtro de mais alta precedência que sanitiza/gera `X-Request-Id`, popula o `MDC` e ecoa no header de resposta.
- [`AuthRateLimitFilter.java`](../src/main/java/com/chama/backend/core/security/AuthRateLimitFilter.java) — Rate limit por IP para a lista explícita de rotas `POST` sensíveis (`/api/v1/auth/*`, `/api/v1/users`, `/api/v1/contact-messages`, `/api/v1/partner-companies/register`, `/api/v1/admin/collaborators/activate`, `/api/v1/quizzes/*/attempts` e `/api/v1/events/*/registrations`) com cap fail-closed de 10k chaves e `Retry-After` dinâmico.
- [`JwtTokenService.java`](../src/main/java/com/chama/backend/core/security/JwtTokenService.java) — Emite Access Tokens JWT (`HS256` com `role` e `is_repo_collaborator`), gera Refresh Tokens opacos (256 bits) e calcula hash `SHA-256`.
- [`JwtSubjectExtractor.java`](../src/main/java/com/chama/backend/core/security/JwtSubjectExtractor.java) — Extrai e valida o UUID do `sub` do JWT (`401 INVALID_TOKEN` se inválido).
- [`SensitiveDataCryptoService.java`](../src/main/java/com/chama/backend/core/security/SensitiveDataCryptoService.java) — Criptografia autenticada **AES-256-GCM** (`v1:<base64>`), blind index **HMAC-SHA256** com pepper e mascaramento seguro de CNPJ (`**.***.***/**XX-XX`).
- [`SecurityConfig.java`](../src/main/java/com/chama/backend/core/security/SecurityConfig.java) — Cadeia HTTP stateless (`@Order(2)`), cadeia opcional `@Order(1)` (`openApiSecurityFilterChain`) ativa apenas quando `springdoc.api-docs.enabled=true`, precedência de rotas autenticadas antes de wildcards públicos, CORS, headers OWASP, handlers JSON `401`/`403`, BCrypt, `JwtEncoder`/`JwtDecoder` (com validação de `iss`) e `JwtAuthenticationConverter`.

### `core/validation/`
- [`MaxUtf8Bytes.java`](../src/main/java/com/chama/backend/core/validation/MaxUtf8Bytes.java) / [`MaxUtf8BytesValidator.java`](../src/main/java/com/chama/backend/core/validation/MaxUtf8BytesValidator.java) — Limite de 72 bytes UTF-8 para compatibilidade com BCrypt no Spring Security 7.
- [`SafeHttpUrl.java`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrl.java) / [`SafeHttpUrlValidator.java`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrlValidator.java) — Anti-Stored XSS e anti-SSRF (bloqueia esquemas inválidos, credenciais embutidas, `localhost`, RFC 1918, CGNAT, link-local, ULA IPv6 e IPv4-mapped IPv6 sem DNS lookup).
- [`ValidCnpj.java`](../src/main/java/com/chama/backend/core/validation/ValidCnpj.java) / [`ValidCnpjValidator.java`](../src/main/java/com/chama/backend/core/validation/ValidCnpjValidator.java) — Validação oficial de CNPJ brasileiro numérico e alfanumérico (IN RFB nº 2.229/2024: `[0-9A-Z]{12}[0-9]{2}`, módulo 11 com `ASCII - 48`).

### `core/exception/`
- [`ApiErrorResponse.java`](../src/main/java/com/chama/backend/core/exception/ApiErrorResponse.java), [`AppException.java`](../src/main/java/com/chama/backend/core/exception/AppException.java), [`DatabaseConstraintUtils.java`](../src/main/java/com/chama/backend/core/exception/DatabaseConstraintUtils.java), [`GlobalExceptionHandler.java`](../src/main/java/com/chama/backend/core/exception/GlobalExceptionHandler.java) — Envelope RFC 7807 sem PII/stack trace e mapeamento preciso de constraints `UNIQUE` (`SQLState 23505` + nome da constraint).

---

## 3. Módulo de Usuários & Colaboradores (`src/main/java/com/chama/backend/modules/user/`)

- **Modelos:** [`UserRole.java`](../src/main/java/com/chama/backend/modules/user/model/UserRole.java), [`User.java`](../src/main/java/com/chama/backend/modules/user/model/User.java) (inclui `avatar_url` da V6 e flags `is_repo_collaborator`/`github_user_id`/`github_username` da V9), [`StudentProfile.java`](../src/main/java/com/chama/backend/modules/user/model/StudentProfile.java), [`RepositoryCollaborator.java`](../src/main/java/com/chama/backend/modules/user/model/RepositoryCollaborator.java).
- **Repositórios:** [`UserRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/UserRepository.java) (inclui `findActiveByIdForUpdate`), [`StudentProfileRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/StudentProfileRepository.java), [`RepositoryCollaboratorRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/RepositoryCollaboratorRepository.java).
- **DTOs:** [`CreateUserRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/CreateUserRequest.java), [`UpdateUserProfileRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/UpdateUserProfileRequest.java), [`UserProfileResponse.java`](../src/main/java/com/chama/backend/modules/user/dto/UserProfileResponse.java), [`UserDataExportResponse.java`](../src/main/java/com/chama/backend/modules/user/dto/UserDataExportResponse.java), [`UserAdminSummaryResponse.java`](../src/main/java/com/chama/backend/modules/user/dto/UserAdminSummaryResponse.java), [`ActivateCollaboratorAdminRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/ActivateCollaboratorAdminRequest.java), [`LinkCollaboratorUserRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/LinkCollaboratorUserRequest.java), [`RepositoryCollaboratorResponse.java`](../src/main/java/com/chama/backend/modules/user/dto/RepositoryCollaboratorResponse.java).
- **Serviços:** [`UserService.java`](../src/main/java/com/chama/backend/modules/user/service/UserService.java) (criação administrativa restrita a `ADMIN`), [`UserProfileService.java`](../src/main/java/com/chama/backend/modules/user/service/UserProfileService.java) (leitura, edição, exportação portátil LGPD Art. 18 e anonimização completa em cascata de `User`, `StudentProfile`, `PartnerCompany` e `RefreshToken`), [`RepositoryCollaboratorAdminService.java`](../src/main/java/com/chama/backend/modules/user/service/RepositoryCollaboratorAdminService.java) (ativação segura de colaboradores oficiais do repositório).
- **Controllers:** [`UserController.java`](../src/main/java/com/chama/backend/modules/user/controller/UserController.java) (`/api/v1/users/**`) e [`RepositoryCollaboratorAdminController.java`](../src/main/java/com/chama/backend/modules/user/controller/RepositoryCollaboratorAdminController.java) (`/api/v1/admin/collaborators/**`).

---

## 4. Módulo de Autenticação (`src/main/java/com/chama/backend/modules/auth/`)

- **Modelo & Repositório:** [`RefreshToken.java`](../src/main/java/com/chama/backend/modules/auth/model/RefreshToken.java), [`RefreshTokenRepository.java`](../src/main/java/com/chama/backend/modules/auth/repository/RefreshTokenRepository.java) (`findByTokenHashForUpdate`, revogação em lote e expurgo periódico de tokens expirados/revogados).
- **DTOs:** [`RegisterRequest.java`](../src/main/java/com/chama/backend/modules/auth/dto/RegisterRequest.java), [`LoginRequest.java`](../src/main/java/com/chama/backend/modules/auth/dto/LoginRequest.java), [`RefreshTokenRequest.java`](../src/main/java/com/chama/backend/modules/auth/dto/RefreshTokenRequest.java), [`UserSummaryResponse.java`](../src/main/java/com/chama/backend/modules/auth/dto/UserSummaryResponse.java), [`AuthResponse.java`](../src/main/java/com/chama/backend/modules/auth/dto/AuthResponse.java).
- **Serviços & Controller:** [`AuthService.java`](../src/main/java/com/chama/backend/modules/auth/service/AuthService.java), [`RefreshTokenCleanupJob.java`](../src/main/java/com/chama/backend/modules/auth/service/RefreshTokenCleanupJob.java) (expurgo agendado de retenção), [`AuthController.java`](../src/main/java/com/chama/backend/modules/auth/controller/AuthController.java).

---

## 5. Módulo de Eventos (`src/main/java/com/chama/backend/modules/event/`)

- **Modelos:** [`EventCategory.java`](../src/main/java/com/chama/backend/modules/event/model/EventCategory.java) (inclui `IDEATHON`), [`EventModality.java`](../src/main/java/com/chama/backend/modules/event/model/EventModality.java), [`EventStatus.java`](../src/main/java/com/chama/backend/modules/event/model/EventStatus.java), [`RegistrationStatus.java`](../src/main/java/com/chama/backend/modules/event/model/RegistrationStatus.java), [`Event.java`](../src/main/java/com/chama/backend/modules/event/model/Event.java), [`EventRegistration.java`](../src/main/java/com/chama/backend/modules/event/model/EventRegistration.java).
- **Repositórios:** [`EventRepository.java`](../src/main/java/com/chama/backend/modules/event/repository/EventRepository.java) (`findActiveByIdForUpdate`), [`EventRegistrationRepository.java`](../src/main/java/com/chama/backend/modules/event/repository/EventRegistrationRepository.java) (contagem em lote sem N+1 e cancelamento em lote).
- **DTOs & Mapper:** [`CreateEventRequest.java`](../src/main/java/com/chama/backend/modules/event/dto/CreateEventRequest.java), [`UpdateEventRequest.java`](../src/main/java/com/chama/backend/modules/event/dto/UpdateEventRequest.java), [`EventResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventResponse.java), [`EventPublicResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventPublicResponse.java), [`EventRegistrationResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventRegistrationResponse.java), [`UserEventRegistrationResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/UserEventRegistrationResponse.java), [`EventMapper.java`](../src/main/java/com/chama/backend/modules/event/mapper/EventMapper.java).
- **Serviços & Controller:** [`EventService.java`](../src/main/java/com/chama/backend/modules/event/service/EventService.java), [`EventQueryService.java`](../src/main/java/com/chama/backend/modules/event/service/EventQueryService.java), [`EventRegistrationService.java`](../src/main/java/com/chama/backend/modules/event/service/EventRegistrationService.java), [`EventController.java`](../src/main/java/com/chama/backend/modules/event/controller/EventController.java).

---

## 6. Módulo de Empresas Parceiras e Oportunidades (`src/main/java/com/chama/backend/modules/company/`)

- **Modelos:** [`CompanyVerificationStatus.java`](../src/main/java/com/chama/backend/modules/company/model/CompanyVerificationStatus.java), [`OpportunityType.java`](../src/main/java/com/chama/backend/modules/company/model/OpportunityType.java), [`OpportunityStatus.java`](../src/main/java/com/chama/backend/modules/company/model/OpportunityStatus.java), [`PartnerCompany.java`](../src/main/java/com/chama/backend/modules/company/model/PartnerCompany.java), [`PartnerOpportunity.java`](../src/main/java/com/chama/backend/modules/company/model/PartnerOpportunity.java).
- **Repositórios:** [`PartnerCompanyRepository.java`](../src/main/java/com/chama/backend/modules/company/repository/PartnerCompanyRepository.java), [`PartnerOpportunityRepository.java`](../src/main/java/com/chama/backend/modules/company/repository/PartnerOpportunityRepository.java).
- **DTOs:** [`RegisterPartnerCompanyRequest.java`](../src/main/java/com/chama/backend/modules/company/dto/RegisterPartnerCompanyRequest.java), [`UpdatePartnerCompanyProfileRequest.java`](../src/main/java/com/chama/backend/modules/company/dto/UpdatePartnerCompanyProfileRequest.java), [`UpsertOpportunityRequest.java`](../src/main/java/com/chama/backend/modules/company/dto/UpsertOpportunityRequest.java), [`PartnerCompanyAuthResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/PartnerCompanyAuthResponse.java), [`PartnerCompanyPrivateResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/PartnerCompanyPrivateResponse.java), [`PartnerCompanyPublicResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/PartnerCompanyPublicResponse.java), [`OpportunityResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/OpportunityResponse.java).
- **Serviços & Controllers:** [`PartnerCompanyService.java`](../src/main/java/com/chama/backend/modules/company/service/PartnerCompanyService.java), [`PartnerOpportunityService.java`](../src/main/java/com/chama/backend/modules/company/service/PartnerOpportunityService.java), [`PartnerCompanyController.java`](../src/main/java/com/chama/backend/modules/company/controller/PartnerCompanyController.java), [`PartnerOpportunityController.java`](../src/main/java/com/chama/backend/modules/company/controller/PartnerOpportunityController.java).

---

## 7. Módulos de Contato, Conteúdo Institucional, Quizzes e Saúde

- **Contato (`modules/contact/`):** [`ContactMessage.java`](../src/main/java/com/chama/backend/modules/contact/model/ContactMessage.java), [`ContactMessageStatus.java`](../src/main/java/com/chama/backend/modules/contact/model/ContactMessageStatus.java), [`ContactSubject.java`](../src/main/java/com/chama/backend/modules/contact/model/ContactSubject.java), [`ContactMessageRepository.java`](../src/main/java/com/chama/backend/modules/contact/repository/ContactMessageRepository.java), DTOs (`Create*`, `Update*`, `CreatedResponse`, `AdminResponse`), [`ContactMessageService.java`](../src/main/java/com/chama/backend/modules/contact/service/ContactMessageService.java) e [`ContactMessageController.java`](../src/main/java/com/chama/backend/modules/contact/controller/ContactMessageController.java).
- **Conteúdo (`modules/content/`):** 5 entidades ([`Story.java`](../src/main/java/com/chama/backend/modules/content/model/Story.java), [`Partner.java`](../src/main/java/com/chama/backend/modules/content/model/Partner.java), [`SupportResource.java`](../src/main/java/com/chama/backend/modules/content/model/SupportResource.java), [`FaqItem.java`](../src/main/java/com/chama/backend/modules/content/model/FaqItem.java), [`LegalDocument.java`](../src/main/java/com/chama/backend/modules/content/model/LegalDocument.java)), 5 repositórios, 10 DTOs (`Create*Request` e `*Response` + `ImpactMetricsResponse` + `LegalDocumentResponse`), [`ContentService.java`](../src/main/java/com/chama/backend/modules/content/service/ContentService.java) e [`ContentController.java`](../src/main/java/com/chama/backend/modules/content/controller/ContentController.java).
- **Quizzes (`modules/quiz/`):** 6 modelos ([`Quiz.java`](../src/main/java/com/chama/backend/modules/quiz/model/Quiz.java), [`QuizMode.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizMode.java), [`QuizTrack.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizTrack.java), [`QuizQuestion.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizQuestion.java), [`QuizOption.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizOption.java), [`QuizAttempt.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizAttempt.java)), 5 repositórios, 5 DTOs, [`QuizService.java`](../src/main/java/com/chama/backend/modules/quiz/service/QuizService.java) (ocultação de gabarito + lock anti-XP-farming) e [`QuizController.java`](../src/main/java/com/chama/backend/modules/quiz/controller/QuizController.java).
- **Saúde (`modules/health/`):** [`HealthController.java`](../src/main/java/com/chama/backend/modules/health/controller/HealthController.java) (`/health/live`, `/health/ready`, `/api/health`).

---

## 8. Migrações Flyway (`V1`–`V9`), Rollbacks (`U1`–`U9`) e Suítes de Teste

| Versão | Migração | Rollback | Resumo |
| :--- | :--- | :--- | :--- |
| **V1 / U1** | [`V1__init_auth_and_users_schema.sql`](../src/main/resources/db/migration/V1__init_auth_and_users_schema.sql) | [`U1`](../docs/db/rollback/U1__rollback_init_auth_and_users_schema.sql) | `users`, `student_profiles`, `refresh_tokens`. |
| **V2 / U2** | [`V2__create_events_schema.sql`](../src/main/resources/db/migration/V2__create_events_schema.sql) | [`U2`](../docs/db/rollback/U2__rollback_create_events_schema.sql) | Tabela `events`, constraints e índices. |
| **V3 / U3** | [`V3__create_event_registrations.sql`](../src/main/resources/db/migration/V3__create_event_registrations.sql) | [`U3`](../docs/db/rollback/U3__rollback_create_event_registrations.sql) | `event_registrations` com `UNIQUE (event_id, user_id)`. |
| **V4 / U4** | [`V4__add_user_profile_fields.sql`](../src/main/resources/db/migration/V4__add_user_profile_fields.sql) | [`U4`](../docs/db/rollback/U4__rollback_add_user_profile_fields.sql) | `full_name`, `bio`, `city`, `state_uf`, `xp_total`, `email_verified_at` em `users`. |
| **V5 / U5** | [`V5__security_and_integrity_hardening.sql`](../src/main/resources/db/migration/V5__security_and_integrity_hardening.sql) | [`U5`](../docs/db/rollback/U5__rollback_security_and_integrity_hardening.sql) | Hardening de constraints/índices em `events`, `event_registrations` e `users`. |
| **V6 / U6** | [`V6__add_frontend_pages_schema.sql`](../src/main/resources/db/migration/V6__add_frontend_pages_schema.sql) | [`U6`](../docs/db/rollback/U6__rollback_add_frontend_pages_schema.sql) | `contact_messages`, `quizzes/*`, `stories`, `partners`, `support_resources`, `faq_items`, `legal_documents`, `avatar_url`, `cover_image_url`, `IDEATHON`. |
| **V7 / U7** | [`V7__seed_initial_chama_content.sql`](../src/main/resources/db/migration/V7__seed_initial_chama_content.sql) | [`U7`](../docs/db/rollback/U7__rollback_seed_initial_chama_content.sql) | Seed inicial de conteúdo institucional, documento legal `2026-11` e quizzes `knowledge-v1`/`career-v1`. |
| **V8 / U8** | [`V8__create_partner_companies_and_opportunities.sql`](../src/main/resources/db/migration/V8__create_partner_companies_and_opportunities.sql) | [`U8`](../docs/db/rollback/U8__rollback_create_partner_companies_and_opportunities.sql) | `partner_companies` (AES-256-GCM + HMAC blind index) e `partner_opportunities`. |
| **V9 / U9** | [`V9__add_repository_collaborators_admin_access.sql`](../src/main/resources/db/migration/V9__add_repository_collaborators_admin_access.sql) | [`U9`](../docs/db/rollback/U9__rollback_add_repository_collaborators_admin_access.sql) | Allowlist `repository_collaborators` e flags de colaborador oficial em `users`. |

### Suítes de Testes (`src/test/java/com/chama/backend/`)
- **Core:** `ChamaBackendApplicationTests`, `OpenApiDocumentationIntegrationTest`, `SensitiveDataCryptoAndCnpjTest`, `SafeHttpUrlAndConstraintUtilsTest`.
- **Auth & User:** `AuthServiceTest`, `AuthIntegrationTest`, `UserServiceTest`, `UserIntegrationTest`, `UserProfileIntegrationTest`, `RepositoryCollaboratorAdminIntegrationTest`.
- **Events:** `EventServiceTest`, `EventRegistrationServiceTest`, `EventIntegrationTest`, `EventPublishIntegrationTest`, `EventQueryAndManageIntegrationTest`, `EventRegistrationIntegrationTest`.
- **Company, Content, Contact, Quiz & Health:** `PartnerCompanyAndOpportunityIntegrationTest`, `ContentIntegrationTest`, `ContactMessageServiceTest`, `ContactMessageIntegrationTest`, `QuizServiceTest`, `QuizIntegrationTest`, `HealthControllerTest`.
