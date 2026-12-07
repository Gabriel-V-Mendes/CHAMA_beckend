# 03 — Mapa do Código (O Que Cada Arquivo Faz)

Este guia resume o papel de cada arquivo do repositório para acelerar o onboarding de novos colaboradores.

---

## 1. Raiz, Build e Configurações

| Arquivo | O que faz |
| :--- | :--- |
| [`pom.xml`](../pom.xml) | Define Java 25, Spring Boot 4.2.0 e dependências (`webmvc`, `validation`, `actuator`, `data-jpa`, `flyway`, `postgresql`, `security`, `oauth2-resource-server`, `springdoc-openapi-starter-webmvc-ui`, `h2` para testes). |
| [`ChamaBackendApplication.java`](../src/main/java/com/chama/backend/ChamaBackendApplication.java) | Classe principal `@SpringBootApplication` com `@ConfigurationPropertiesScan` para carregar configurações tipadas. |
| [`application.properties`](../src/main/resources/application.properties) | Configuração base: datasource PostgreSQL via env vars, `ddl-auto=validate`, Flyway, Jackson `SNAKE_CASE` + `fail-on-unknown-properties=true`, parâmetros `app.security.*` (`JWT_SECRET`, `DATA_ENCRYPTION_KEY`, `DATA_HASH_PEPPER`), Actuator restrito e SpringDoc desabilitado por padrão (*fail-closed*). |
| [`application-dev.properties`](../src/main/resources/application-dev.properties) | Defaults locais apenas para perfil `dev` (não usar chaves locais em produção) e habilitação do Swagger UI / OpenAPI (`/swagger-ui.html`, `/v3/api-docs`). |
| [`application-test.properties`](../src/main/resources/application-test.properties) | Configura banco em memória H2 no modo PostgreSQL + Flyway para testes rápidos e isolados. |
| [`.env.example`](../.env.example) | Modelo seguro das variáveis de ambiente necessárias (nunca commitar `.env`). |
| [`Dockerfile`](../Dockerfile) | Build multi-stage com JDK 25 / JRE 25, usuário não-root (`chama`), JAR somente leitura (`440`) e healthcheck HTTP. |
| [`.dockerignore`](../.dockerignore) | Exclui `.git`, `.env`, `target/` e arquivos locais do contexto de build Docker. |
| [`docker-compose.yml`](../docker-compose.yml) | Orquestra o PostgreSQL 17 persistente (`postgres`) e o backend Spring Boot (`app`) em `127.0.0.1` prontos para subir com `docker compose up --build`. |
| [`scripts/setup-fedora.sh`](../scripts/setup-fedora.sh) | Script idempotente para instalar JDK 25, Maven e inicializar PostgreSQL 18 com `scram-sha-256` no Fedora. |

---

## 2. Núcleo Transversal (`src/main/java/com/chama/backend/core/`)

### `core/config/`
- [`AppSecurityProperties.java`](../src/main/java/com/chama/backend/core/config/AppSecurityProperties.java) — `record` `@ConfigurationProperties("app.security")` que valida na subida o tamanho mínimo e separação criptográfica (NIST SP 800-57) entre `JWT_SECRET`, `DATA_ENCRYPTION_KEY` e `DATA_HASH_PEPPER` (>= 32 bytes úteis cada), força do BCrypt (`>= 12`), TTLs, CORS explícito e limite de rate limit.
- [`OpenApiConfig.java`](../src/main/java/com/chama/backend/core/config/OpenApiConfig.java) — Metadados OpenAPI 3 da API CHAMA e esquema de autenticação `bearerAuth` (`JWT`).
- [`WebEnumConverterConfig.java`](../src/main/java/com/chama/backend/core/config/WebEnumConverterConfig.java) — Registra conversores *case-insensitive*/`snake_case` de enums em query params (`EventCategory`, `EventModality`, `ContactSubject`, `ContactMessageStatus`, `OpportunityType`, `OpportunityStatus`, `CompanyVerificationStatus`).

### `core/dto/`
- [`PageResponse.java`](../src/main/java/com/chama/backend/core/dto/PageResponse.java) — Envelope padrão paginado `{ items, meta }` convertendo `Page` base 0 do Spring Data para base 1.
- [`PaginationParams.java`](../src/main/java/com/chama/backend/core/dto/PaginationParams.java) — Valida `page` (>= 1) e `page_size` (1..100, padrão 20) lançando `422 INVALID_PAGINATION`.

### `core/security/`
- [`RequestIdFilter.java`](../src/main/java/com/chama/backend/core/security/RequestIdFilter.java) — Filtro de mais alta precedência (`Ordered.HIGHEST_PRECEDENCE`) que lê/sanitiza `X-Request-Id` ou gera um ID `req_xxxxxxxx`, grava no `MDC` para logs e devolve no header de resposta.
- [`AuthRateLimitFilter.java`](../src/main/java/com/chama/backend/core/security/AuthRateLimitFilter.java) — Filtro aplicado à lista explícita de rotas `POST` sensíveis (`/api/v1/users`, `/api/v1/auth/*`, `/api/v1/contact-messages`, `/api/v1/partner-companies/register`, `/api/v1/quizzes/*/attempts` e `/api/v1/events/*/registrations`) com cap de 10k chaves, contagem atômica e `Retry-After` dinâmico (`429 RATE_LIMIT_EXCEEDED`).
- [`JwtTokenService.java`](../src/main/java/com/chama/backend/core/security/JwtTokenService.java) — Emite Access Tokens JWT assinados com `HS256`, gera Refresh Tokens opacos com `SecureRandom` e calcula seu hash `SHA-256` hexadecimal.
- [`JwtSubjectExtractor.java`](../src/main/java/com/chama/backend/core/security/JwtSubjectExtractor.java) — Extrai e valida o UUID do `sub` do JWT, convertendo tokens malformados em `401 INVALID_TOKEN`.
- [`SensitiveDataCryptoService.java`](../src/main/java/com/chama/backend/core/security/SensitiveDataCryptoService.java) — Criptografia autenticada em repouso (**AES-256-GCM**, IV de 96 bits, prefixo `v1:`), índice cego determinístico (**HMAC-SHA256** com pepper) e mascaramento de CNPJ (`maskCnpjFromLast4`).
- [`SecurityConfig.java`](../src/main/java/com/chama/backend/core/security/SecurityConfig.java) — Configura `SecurityFilterChain` stateless (`@Order(2)`), cadeia opcional `@Order(1)` (`openApiSecurityFilterChain`) ativa apenas com `springdoc.api-docs.enabled=true`, rotas públicas vs autenticadas, CORS, headers OWASP (`nosniff`, `DENY`, `HSTS`, `Referrer-Policy`, `Permissions-Policy`, `CSP`), handlers JSON para `401`/`403`, `BCryptPasswordEncoder`, `JwtEncoder`, `JwtDecoder` (validando assinatura, expiração e claim `iss`) e conversão da claim `role` para `ROLE_*`.

### `core/validation/`
- [`MaxUtf8Bytes.java`](../src/main/java/com/chama/backend/core/validation/MaxUtf8Bytes.java) e [`MaxUtf8BytesValidator.java`](../src/main/java/com/chama/backend/core/validation/MaxUtf8BytesValidator.java) — Valida o limite de 72 bytes UTF-8 do BCrypt no Spring Security 7 (evitando erro `500` em senhas longas com acentos/emojis).
- [`SafeHttpUrl.java`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrl.java) e [`SafeHttpUrlValidator.java`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrlValidator.java) — Garante URLs `http`/`https` com host público válido, bloqueando Stored XSS (`javascript:`, `data:`) e SSRF (`localhost`, faixas privadas/link-local).
- [`ValidCnpj.java`](../src/main/java/com/chama/backend/core/validation/ValidCnpj.java) e [`ValidCnpjValidator.java`](../src/main/java/com/chama/backend/core/validation/ValidCnpjValidator.java) — Valida CNPJ numérico e alfanumérico (IN RFB nº 2.229/2024: `[0-9A-Z]{12}[0-9]{2}`, módulo 11 com `ASCII - 48`) e normaliza formatação.

### `core/exception/`
- [`ApiErrorResponse.java`](../src/main/java/com/chama/backend/core/exception/ApiErrorResponse.java) — Records imutáveis do envelope padrão de erro (`error.code`, `message`, `details`, `request_id`).
- [`AppException.java`](../src/main/java/com/chama/backend/core/exception/AppException.java) — Exceção base de domínio (`serialVersionUID = 1L`) com métodos fábrica (`conflict`, `unauthorized`, `forbidden`, `unprocessable`, `notFound`, `tooManyRequests`).
- [`DatabaseConstraintUtils.java`](../src/main/java/com/chama/backend/core/exception/DatabaseConstraintUtils.java) — Inspeciona SQLState `23505` / nome de constraint para mapear apenas violações reais de unicidade para `409`.
- [`GlobalExceptionHandler.java`](../src/main/java/com/chama/backend/core/exception/GlobalExceptionHandler.java) — `@RestControllerAdvice` que converte erros de validação (`422`), JSON inválido/campos extras (`400`), `404`/`405`/`415`, `AppException`, `AccessDeniedException` (`403`) e exceções inesperadas (`500`) para `ApiErrorResponse` sem expor stack traces ou PII.

---

## 3. Módulo de Usuários (`src/main/java/com/chama/backend/modules/user/`)

- [`UserRole.java`](../src/main/java/com/chama/backend/modules/user/model/UserRole.java) — Enum dos papéis (`STUDENT`, `PARTNER`, `ADMIN`) serializado em minúsculas (`student`, `partner`, `admin`).
- [`User.java`](../src/main/java/com/chama/backend/modules/user/model/User.java) — Entidade JPA da tabela `users` (nome, e-mail, hash BCrypt, bio, cidade, UF, `avatar_url`, papel, `xp_total`, `email_verified_at`, flag `is_active`, aceite legal `terms_version` / `terms_accepted_at`, timestamps de auditoria e `deleted_at`; inclui `updateProfile`, `addXp` e `anonymizeAndDeactivate`).
- [`StudentProfile.java`](../src/main/java/com/chama/backend/modules/user/model/StudentProfile.java) — Entidade JPA da tabela `student_profiles` vinculada 1:1 a `User` (`full_name`, `birth_date`, `city`, `neighborhood`, `guardian_consent_at`, com suporte a edição e anonimização LGPD).
- [`UserRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/UserRepository.java) e [`StudentProfileRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/StudentProfileRepository.java) — Interfaces `JpaRepository` para consultas de usuários e perfis.
- [`CreateUserRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/CreateUserRequest.java), [`UpdateUserProfileRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/UpdateUserProfileRequest.java) e [`UserProfileResponse.java`](../src/main/java/com/chama/backend/modules/user/dto/UserProfileResponse.java) — DTOs de criação de conta, edição de perfil e resposta completa do titular (`/usuario`).
- [`UserService.java`](../src/main/java/com/chama/backend/modules/user/service/UserService.java) — Regras de criação de usuário: bloqueio de `ADMIN` no cadastro público, unicidade de e-mail, hash BCrypt e inicialização de `xp_total = 0`.
- [`UserProfileService.java`](../src/main/java/com/chama/backend/modules/user/service/UserProfileService.java) — Consulta e atualização de perfil do usuário autenticado, listagem de inscrições em eventos (`/me/registrations`) e exclusão/anonimização definitiva LGPD Art. 18 (`/me`).
- [`UserController.java`](../src/main/java/com/chama/backend/modules/user/controller/UserController.java) — Expõe `POST /api/v1/users`, `GET/PATCH/DELETE /api/v1/users/me`, `GET /api/v1/users/me/registrations` e `GET /api/v1/users/me/quiz-attempts`.

---

## 4. Módulo de Autenticação (`src/main/java/com/chama/backend/modules/auth/`)

- [`RefreshToken.java`](../src/main/java/com/chama/backend/modules/auth/model/RefreshToken.java) — Entidade JPA da tabela `refresh_tokens` armazenando apenas `token_hash`, expiração e timestamp de revogação.
- [`RefreshTokenRepository.java`](../src/main/java/com/chama/backend/modules/auth/repository/RefreshTokenRepository.java) — Busca por `token_hash` e consulta JPQL `@Modifying` para revogar todos os tokens ativos de um usuário.
- [`RegisterRequest.java`](../src/main/java/com/chama/backend/modules/auth/dto/RegisterRequest.java) — DTO de entrada do cadastro com validações estritas e normalização no construtor compacto.
- [`LoginRequest.java`](../src/main/java/com/chama/backend/modules/auth/dto/LoginRequest.java) — DTO de entrada do login com normalização de e-mail (`trim().toLowerCase()`).
- [`RefreshTokenRequest.java`](../src/main/java/com/chama/backend/modules/auth/dto/RefreshTokenRequest.java) — DTO para `/refresh` e `/logout`.
- [`UserSummaryResponse.java`](../src/main/java/com/chama/backend/modules/auth/dto/UserSummaryResponse.java) e [`AuthResponse.java`](../src/main/java/com/chama/backend/modules/auth/dto/AuthResponse.java) — DTOs de saída com tokens e resumo seguro do usuário.
- [`AuthService.java`](../src/main/java/com/chama/backend/modules/auth/service/AuthService.java) — Implementa `register`, `login` (com hash dummy anti-timing), `refresh` (com rotação e detecção de reuso), `logout` e `getCurrentUser`.
- [`AuthController.java`](../src/main/java/com/chama/backend/modules/auth/controller/AuthController.java) — Expõe `/api/v1/auth/register`, `/login`, `/refresh`, `/logout` e `/me`.

---

## 5. Módulo de Eventos (`src/main/java/com/chama/backend/modules/event/`)

- [`EventCategory.java`](../src/main/java/com/chama/backend/modules/event/model/EventCategory.java),
  [`EventModality.java`](../src/main/java/com/chama/backend/modules/event/model/EventModality.java) e
  [`EventStatus.java`](../src/main/java/com/chama/backend/modules/event/model/EventStatus.java) —
  Enums de categoria, modalidade (`PRESENCIAL`/`ONLINE`/`HIBRIDO`) e ciclo de vida do evento.
- [`Event.java`](../src/main/java/com/chama/backend/modules/event/model/Event.java) — Entidade JPA da
  tabela `events` (inclui `cover_image_url`, `updateDetails`, `publish`, `cancel`); `city`/`state_uf` são colunas de texto simples (sem tabelas de localidade — Spec 06).
- [`EventRepository.java`](../src/main/java/com/chama/backend/modules/event/repository/EventRepository.java)
  — Interface `JpaRepository` + `JpaSpecificationExecutor` de eventos; `findActiveByIdForUpdate` trava a linha (`FOR UPDATE`) para
  o controle de capacidade.
- [`RegistrationStatus.java`](../src/main/java/com/chama/backend/modules/event/model/RegistrationStatus.java)
  e [`EventRegistration.java`](../src/main/java/com/chama/backend/modules/event/model/EventRegistration.java)
  — Enum (`CONFIRMED`/`CANCELLED`) e entidade JPA da tabela `event_registrations`.
- [`EventRegistrationRepository.java`](../src/main/java/com/chama/backend/modules/event/repository/EventRegistrationRepository.java)
  — Busca inscrição por (evento, usuário) ou por (id, evento), lista inscrições do usuário e conta confirmadas em lote por evento.
- [`CreateEventRequest.java`](../src/main/java/com/chama/backend/modules/event/dto/CreateEventRequest.java), [`UpdateEventRequest.java`](../src/main/java/com/chama/backend/modules/event/dto/UpdateEventRequest.java), [`EventResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventResponse.java), [`EventPublicResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventPublicResponse.java), [`EventRegistrationResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventRegistrationResponse.java) e [`UserEventRegistrationResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/UserEventRegistrationResponse.java) — DTOs de criação/edição de evento, vitrine pública com vagas disponíveis e inscrições.
- [`EventMapper.java`](../src/main/java/com/chama/backend/modules/event/mapper/EventMapper.java) —
  Converte `CreateEventRequest` -> `Event`, `Event` -> `EventResponse` / `EventPublicResponse` e normaliza nomes de cidades (`normalizeCity`).
- [`EventService.java`](../src/main/java/com/chama/backend/modules/event/service/EventService.java) —
  Implementa `createEvent`, `updateEvent` (apenas rascunhos), `publishEvent` (`DRAFT` -> `PUBLISHED`) e `cancelEvent` (`DRAFT`/`PUBLISHED` -> `CANCELLED`), validando papel no banco, localidade/link e datas.
- [`EventQueryService.java`](../src/main/java/com/chama/backend/modules/event/service/EventQueryService.java) —
  Consultas paginadas de eventos públicos (`listPublicEvents` com filtros), gerenciados (`listManagedEvents` para `/painel`) e detalhes por ID (`getEventById` com proteção BOLA/IDOR).
- [`EventRegistrationService.java`](../src/main/java/com/chama/backend/modules/event/service/EventRegistrationService.java)
  — Implementa `register` (valida usuário ativo, papel `STUDENT` no banco, evento publicado e no prazo, duplicidade e capacidade sob lock `FOR UPDATE`) e `cancel` (verifica posse: dono, organizador ou `ADMIN`).
- [`EventController.java`](../src/main/java/com/chama/backend/modules/event/controller/EventController.java)
  — Expõe `GET /api/v1/events`, `GET /api/v1/events/managed`, `GET /api/v1/events/{event_id}`, `POST /api/v1/events`, `PATCH /api/v1/events/{event_id}`, `POST /api/v1/events/{event_id}/publish`, `POST /api/v1/events/{event_id}/cancel`, `POST /api/v1/events/{event_id}/registrations` e `DELETE /api/v1/events/{event_id}/registrations/{registration_id}`.

---

## 6. Módulo de Empresas Parceiras e Oportunidades (`src/main/java/com/chama/backend/modules/company/`)

- [`CompanyVerificationStatus.java`](../src/main/java/com/chama/backend/modules/company/model/CompanyVerificationStatus.java), [`OpportunityType.java`](../src/main/java/com/chama/backend/modules/company/model/OpportunityType.java) e [`OpportunityStatus.java`](../src/main/java/com/chama/backend/modules/company/model/OpportunityStatus.java) — Enums de moderação (`PENDING_REVIEW`/`APPROVED`/`SUSPENDED`), tipo (`COURSE`/`EVENT`/`JOB`) e ciclo de vida de oportunidades.
- [`PartnerCompany.java`](../src/main/java/com/chama/backend/modules/company/model/PartnerCompany.java) e [`PartnerOpportunity.java`](../src/main/java/com/chama/backend/modules/company/model/PartnerOpportunity.java) — Entidades JPA das tabelas `partner_companies` (CNPJ e e-mail corporativo cifrados + blind index) e `partner_opportunities`.
- [`PartnerCompanyRepository.java`](../src/main/java/com/chama/backend/modules/company/repository/PartnerCompanyRepository.java) e [`PartnerOpportunityRepository.java`](../src/main/java/com/chama/backend/modules/company/repository/PartnerOpportunityRepository.java) — Repositórios JPA + `JpaSpecificationExecutor` e arquivamento em lote de oportunidades.
- DTOs (`dto/`): [`RegisterPartnerCompanyRequest.java`](../src/main/java/com/chama/backend/modules/company/dto/RegisterPartnerCompanyRequest.java), [`UpdatePartnerCompanyProfileRequest.java`](../src/main/java/com/chama/backend/modules/company/dto/UpdatePartnerCompanyProfileRequest.java), [`PartnerCompanyAuthResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/PartnerCompanyAuthResponse.java), [`PartnerCompanyPrivateResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/PartnerCompanyPrivateResponse.java), [`PartnerCompanyPublicResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/PartnerCompanyPublicResponse.java), [`UpsertOpportunityRequest.java`](../src/main/java/com/chama/backend/modules/company/dto/UpsertOpportunityRequest.java) e [`OpportunityResponse.java`](../src/main/java/com/chama/backend/modules/company/dto/OpportunityResponse.java).
- [`PartnerCompanyService.java`](../src/main/java/com/chama/backend/modules/company/service/PartnerCompanyService.java) e [`PartnerOpportunityService.java`](../src/main/java/com/chama/backend/modules/company/service/PartnerOpportunityService.java) — Cadastro com AES-256-GCM + HMAC blind index, vitrine pública, moderação `ADMIN`, exclusão/anonimização LGPD Art. 18 e gestão/publicação de oportunidades com proteção BOLA/IDOR.
- [`PartnerCompanyController.java`](../src/main/java/com/chama/backend/modules/company/controller/PartnerCompanyController.java) e [`PartnerOpportunityController.java`](../src/main/java/com/chama/backend/modules/company/controller/PartnerOpportunityController.java) — Endpoints REST em `/api/v1/partner-companies/**` e `/api/v1/opportunities/**`.

---

## 7. Módulos de Quizzes, Contato e Conteúdo Institucional

### Quizzes (`src/main/java/com/chama/backend/modules/quiz/`)
- Modelos (`model/`): [`Quiz.java`](../src/main/java/com/chama/backend/modules/quiz/model/Quiz.java), [`QuizMode.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizMode.java), [`QuizTrack.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizTrack.java), [`QuizQuestion.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizQuestion.java), [`QuizOption.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizOption.java) e [`QuizAttempt.java`](../src/main/java/com/chama/backend/modules/quiz/model/QuizAttempt.java).
- Repositórios (`repository/`), DTOs (`dto/`), [`QuizService.java`](../src/main/java/com/chama/backend/modules/quiz/service/QuizService.java) e [`QuizController.java`](../src/main/java/com/chama/backend/modules/quiz/controller/QuizController.java) — Listagem, consulta sem gabarito, submissão anônima ou autenticada com recompensa única de XP e histórico do usuário.

### Contato (`src/main/java/com/chama/backend/modules/contact/`)
- Modelos (`model/`): [`ContactMessage.java`](../src/main/java/com/chama/backend/modules/contact/model/ContactMessage.java), [`ContactSubject.java`](../src/main/java/com/chama/backend/modules/contact/model/ContactSubject.java) e [`ContactMessageStatus.java`](../src/main/java/com/chama/backend/modules/contact/model/ContactMessageStatus.java).
- Repositório, DTOs (`dto/`), [`ContactMessageService.java`](../src/main/java/com/chama/backend/modules/contact/service/ContactMessageService.java) e [`ContactMessageController.java`](../src/main/java/com/chama/backend/modules/contact/controller/ContactMessageController.java) — Formulário público `/contato` (com aceite de privacidade e sem ecoar PII) e triagem administrativa.

### Conteúdo Institucional (`src/main/java/com/chama/backend/modules/content/`)
- Modelos (`model/`): [`Story.java`](../src/main/java/com/chama/backend/modules/content/model/Story.java), [`Partner.java`](../src/main/java/com/chama/backend/modules/content/model/Partner.java), [`SupportResource.java`](../src/main/java/com/chama/backend/modules/content/model/SupportResource.java), [`FaqItem.java`](../src/main/java/com/chama/backend/modules/content/model/FaqItem.java) e [`LegalDocument.java`](../src/main/java/com/chama/backend/modules/content/model/LegalDocument.java).
- Repositórios, DTOs (`dto/`), [`ContentService.java`](../src/main/java/com/chama/backend/modules/content/service/ContentService.java) e [`ContentController.java`](../src/main/java/com/chama/backend/modules/content/controller/ContentController.java) — Métricas da Home, depoimentos, parceiros institucionais, guias de apoio, FAQ e documentos legais vigentes.

---

## 8. Módulo de Saúde (`src/main/java/com/chama/backend/modules/health/`)

- [`HealthController.java`](../src/main/java/com/chama/backend/modules/health/controller/HealthController.java) — Expõe `GET /health/live` (processo ativo), `GET /health/ready` (testa conexão real JDBC com PostgreSQL) e `GET /api/health` (retrocompatibilidade).

---

## 9. Migrações SQL e Testes

- [`V1__init_auth_and_users_schema.sql`](../src/main/resources/db/migration/V1__init_auth_and_users_schema.sql) — Cria tabelas `users`, `student_profiles`, `refresh_tokens`, constraints e índices.
- [`U1__rollback_init_auth_and_users_schema.sql`](../docs/db/rollback/U1__rollback_init_auth_and_users_schema.sql) — Script manual de reversão da `V1`.
- [`V2__create_events_schema.sql`](../src/main/resources/db/migration/V2__create_events_schema.sql) —
  Cria a tabela `events` (ainda sem `event_registrations`), com `CHECK`s de categoria, modalidade,
  status, datas e consistência de localidade/link online.
- [`U2__rollback_create_events_schema.sql`](../docs/db/rollback/U2__rollback_create_events_schema.sql) — Script manual de reversão da `V2`.
- [`V3__create_event_registrations.sql`](../src/main/resources/db/migration/V3__create_event_registrations.sql) —
  Cria `event_registrations` com `UNIQUE (event_id, user_id)` e `CHECK` de status.
- [`U3__rollback_create_event_registrations.sql`](../docs/db/rollback/U3__rollback_create_event_registrations.sql) — Script manual de reversão da `V3`.
- [`V4__add_user_profile_fields.sql`](../src/main/resources/db/migration/V4__add_user_profile_fields.sql) — Adiciona `full_name`, `bio`, `city`, `state_uf`, `xp_total` e `email_verified_at` em `users` e torna `terms_*` opcionais para o fluxo `/api/v1/users`.
- [`U4__rollback_add_user_profile_fields.sql`](../docs/db/rollback/U4__rollback_add_user_profile_fields.sql) — Script manual de reversão da `V4`.
- [`V5__security_and_integrity_hardening.sql`](../src/main/resources/db/migration/V5__security_and_integrity_hardening.sql) — Adiciona constraints de prazo de inscrição (`registration_closes_at <= starts_at`) e formato de UF em `events`, índice `idx_users_city` e índice composto `idx_event_registrations_event_status`.
- [`U5__rollback_security_and_integrity_hardening.sql`](../docs/db/rollback/U5__rollback_security_and_integrity_hardening.sql) — Script manual de reversão da `V5`.
- [`V6__add_frontend_pages_schema.sql`](../src/main/resources/db/migration/V6__add_frontend_pages_schema.sql) — Evolui `events` (`IDEATHON`, `cover_image_url`) e `users` (`avatar_url`) e cria `contact_messages`, `quizzes`, `quiz_tracks`, `quiz_questions`, `quiz_options`, `quiz_attempts`, `stories`, `partners`, `support_resources`, `faq_items` e `legal_documents`.
- [`U6__rollback_add_frontend_pages_schema.sql`](../docs/db/rollback/U6__rollback_add_frontend_pages_schema.sql) — Script manual de reversão da `V6`.
- [`V7__seed_initial_chama_content.sql`](../src/main/resources/db/migration/V7__seed_initial_chama_content.sql) — Carga inicial de parceiros, depoimentos, guias de apoio, FAQ, documento legal e quizzes.
- [`U7__rollback_seed_initial_chama_content.sql`](../docs/db/rollback/U7__rollback_seed_initial_chama_content.sql) — Script manual de reversão da `V7`.
- [`V8__create_partner_companies_and_opportunities.sql`](../src/main/resources/db/migration/V8__create_partner_companies_and_opportunities.sql) — Cria `partner_companies` (CNPJ e e-mail corporativo cifrados + blind index HMAC) e `partner_opportunities`.
- [`U8__rollback_create_partner_companies_and_opportunities.sql`](../docs/db/rollback/U8__rollback_create_partner_companies_and_opportunities.sql) — Script manual de reversão da `V8`.
- [`ChamaBackendApplicationTests.java`](../src/test/java/com/chama/backend/ChamaBackendApplicationTests.java) — Smoke test de carga completa do contexto Spring + Flyway + JPA + Security.
- [`OpenApiDocumentationIntegrationTest.java`](../src/test/java/com/chama/backend/core/config/OpenApiDocumentationIntegrationTest.java) — Valida exposição OpenAPI / Swagger UI no perfil apropriado e comportamento *fail-closed* quando desabilitado.
- [`SensitiveDataCryptoAndCnpjTest.java`](../src/test/java/com/chama/backend/core/security/SensitiveDataCryptoAndCnpjTest.java) — Testes unitários de AES-256-GCM, integridade de tag, blind index HMAC e validação de CNPJ numérico/alfanumérico.
- [`HealthControllerTest.java`](../src/test/java/com/chama/backend/modules/health/controller/HealthControllerTest.java) — Testa `/health/live`, `/health/ready` e `/api/health`.
- [`UserServiceTest.java`](../src/test/java/com/chama/backend/modules/user/service/UserServiceTest.java) — Testes unitários (Mockito + BCrypt real) da criação de usuários (`STUDENT`/`PARTNER`, bloqueio de `ADMIN`, unicidade, `xp_total = 0`).
- [`UserIntegrationTest.java`](../src/test/java/com/chama/backend/modules/user/controller/UserIntegrationTest.java) — Testes end-to-end de `POST /api/v1/users` (`204 No Content`), login subsequente em `/api/v1/auth/login`, `/me`, bloqueio de `ADMIN` (`422`), duplicidade (`409`), Mass Assignment (`400`) e rate limit (`429`).
- [`UserProfileIntegrationTest.java`](../src/test/java/com/chama/backend/modules/user/controller/UserProfileIntegrationTest.java) — Testes end-to-end de `GET/PATCH/DELETE /api/v1/users/me`, listagem de inscrições e anonimização LGPD Art. 18.
- [`AuthServiceTest.java`](../src/test/java/com/chama/backend/modules/auth/service/AuthServiceTest.java) — Testes unitários (Mockito + BCrypt real) de regras LGPD, menor de idade, e-mail duplicado e hash dummy.
- [`AuthIntegrationTest.java`](../src/test/java/com/chama/backend/modules/auth/controller/AuthIntegrationTest.java) — Testes end-to-end HTTP via `MockMvc` cobrindo cadastro, login, `/me`, rotação e reuso de refresh token, logout, Mass Assignment (`400`), validação (`422`), falta de token (`401`) e rate limit (`429`).
- [`EventServiceTest.java`](../src/test/java/com/chama/backend/modules/event/service/EventServiceTest.java) — Testes unitários (Mockito) de consistência localidade/modalidade, intervalo de datas e organizador inativo.
- [`EventRegistrationServiceTest.java`](../src/test/java/com/chama/backend/modules/event/service/EventRegistrationServiceTest.java) — Testes unitários (Mockito) de capacidade, reativação de inscrição cancelada, evento cancelado, usuário inativo e cancelamento (dono, IDOR, duplicado, evento iniciado).
- [`EventPublishIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventPublishIntegrationTest.java) — Testes end-to-end da publicação: fluxo criar -> publicar -> inscrever, `ADMIN` publica qualquer evento, regressão BOLA/IDOR entre parceiros (`404`), transição inválida e evento já iniciado (`422`), RBAC (`403`), falta de token (`401`) e cancelamento (dono/organizador/admin, IDOR `404`, duplicado `409`, vaga liberada e reinscrição).
- [`EventQueryAndManageIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventQueryAndManageIntegrationTest.java) — Testes end-to-end de listagem pública filtrada, `/events/managed`, edição (`PATCH`) e cancelamento (`POST /cancel`) de eventos.
- [`EventRegistrationIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventRegistrationIntegrationTest.java) — Testes end-to-end da inscrição: sucesso, duplicidade (`409`), lotação (`409`), concorrência sem overbooking, prazo (`422`), rascunho/inexistente (`404`), id inválido (`400`), RBAC (`403`), falta de token (`401`) e rate limit (`429`).
- [`EventIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventIntegrationTest.java) — Testes end-to-end HTTP cobrindo criação por `PARTNER`/`ADMIN`, bloqueio de `STUDENT` (`403`), falta de token (`401`), validação (`422`) e Mass Assignment (`400`).
- [`PartnerCompanyAndOpportunityIntegrationTest.java`](../src/test/java/com/chama/backend/modules/company/controller/PartnerCompanyAndOpportunityIntegrationTest.java) — Testes end-to-end de empresas parceiras e oportunidades (criptografia, CNPJ alfanumérico, moderação, BOLA/IDOR, Mass Assignment, SSRF e exclusão LGPD).
- [`QuizIntegrationTest.java`](../src/test/java/com/chama/backend/modules/quiz/controller/QuizIntegrationTest.java) — Testes end-to-end de catálogo, consulta sem gabarito, tentativa anônima e autenticada com XP único.
- [`ContactMessageIntegrationTest.java`](../src/test/java/com/chama/backend/modules/contact/controller/ContactMessageIntegrationTest.java) — Testes end-to-end de envio público de contato, rate limit e triagem `ADMIN`.
- [`ContentIntegrationTest.java`](../src/test/java/com/chama/backend/modules/content/controller/ContentIntegrationTest.java) — Testes end-to-end de métricas de impacto, depoimentos, parceiros, guias, FAQ e documentos legais.
