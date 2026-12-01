# 03 — Mapa do Código (O Que Cada Arquivo Faz)

Este guia resume o papel de cada arquivo do repositório para acelerar o onboarding de novos colaboradores.

---

## 1. Raiz, Build e Configurações

| Arquivo | O que faz |
| :--- | :--- |
| [`pom.xml`](../pom.xml) | Define Java 25, Spring Boot 4.2.0 e dependências (`webmvc`, `validation`, `actuator`, `data-jpa`, `flyway`, `postgresql`, `security`, `oauth2-resource-server`, `h2` para testes). |
| [`ChamaBackendApplication.java`](../src/main/java/com/chama/backend/ChamaBackendApplication.java) | Classe principal `@SpringBootApplication` com `@ConfigurationPropertiesScan` para carregar configurações tipadas. |
| [`application.properties`](../src/main/resources/application.properties) | Configuração base: datasource PostgreSQL via env vars, `ddl-auto=validate`, Flyway, Jackson `SNAKE_CASE` + `fail-on-unknown-properties=true`, parâmetros `app.security.*` e Actuator restrito. |
| [`application-dev.properties`](../src/main/resources/application-dev.properties) | Defaults locais apenas para perfil `dev` (não usar chaves locais em produção). |
| [`application-test.properties`](../src/main/resources/application-test.properties) | Configura banco em memória H2 no modo PostgreSQL + Flyway para testes rápidos e isolados. |
| [`.env.example`](../.env.example) | Modelo seguro das variáveis de ambiente necessárias (nunca commitar `.env`). |
| [`Dockerfile`](../Dockerfile) | Build multi-stage com JDK 25 / JRE 25, usuário não-root e healthcheck HTTP para reprodutibilidade do backend. |
| [`.dockerignore`](../.dockerignore) | Exclui `.git`, `.env`, `target/` e arquivos locais do contexto de build Docker. |
| [`docker-compose.yml`](../docker-compose.yml) | Orquestra o PostgreSQL 17 persistente (`postgres`) e o backend Spring Boot (`app`) prontos para qualquer colaborador subir com `docker compose up --build`. |
| [`scripts/setup-fedora.sh`](../scripts/setup-fedora.sh) | Script idempotente para instalar JDK 25, Maven e inicializar PostgreSQL 18 com `scram-sha-256` no Fedora. |

---

## 2. Núcleo Transversal (`src/main/java/com/chama/backend/core/`)

### `core/config/`
- [`AppSecurityProperties.java`](../src/main/java/com/chama/backend/core/config/AppSecurityProperties.java) — `record` `@ConfigurationProperties("app.security")` que valida na subida da aplicação o tamanho mínimo da chave JWT (`>= 32` chars), força do BCrypt (`>= 12`), TTLs dos tokens, CORS e limite de rate limit.

### `core/security/`
- [`RequestIdFilter.java`](../src/main/java/com/chama/backend/core/security/RequestIdFilter.java) — Filtro de mais alta precedência (`Ordered.HIGHEST_PRECEDENCE`) que lê/sanitiza `X-Request-Id` ou gera um ID `req_xxxxxxxx`, grava no `MDC` para logs e devolve no header de resposta.
- [`AuthRateLimitFilter.java`](../src/main/java/com/chama/backend/core/security/AuthRateLimitFilter.java) — Filtro aplicado à lista explícita de rotas públicas sensíveis (`POST /api/v1/users` e `/api/v1/auth/*`) com cap de 10k chaves, contagem atômica e `Retry-After` dinâmico (`429 RATE_LIMIT_EXCEEDED`).
- [`JwtTokenService.java`](../src/main/java/com/chama/backend/core/security/JwtTokenService.java) — Emite Access Tokens JWT assinados com `HS256`, gera Refresh Tokens opacos com `SecureRandom` e calcula seu hash `SHA-256` hexadecimal.
- [`JwtSubjectExtractor.java`](../src/main/java/com/chama/backend/core/security/JwtSubjectExtractor.java) — Extrai e valida o UUID do `sub` do JWT, convertendo tokens malformados em `401 INVALID_TOKEN`.
- [`SecurityConfig.java`](../src/main/java/com/chama/backend/core/security/SecurityConfig.java) — Configura `SecurityFilterChain` stateless, rotas públicas vs autenticadas, CORS, headers OWASP, handlers JSON para `401`/`403`, `BCryptPasswordEncoder`, `JwtEncoder`, `JwtDecoder` (validando assinatura, expiração e claim `iss`) e conversão da claim `role` para `ROLE_*`.

### `core/validation/`
- [`MaxUtf8Bytes.java`](../src/main/java/com/chama/backend/core/validation/MaxUtf8Bytes.java) e [`MaxUtf8BytesValidator.java`](../src/main/java/com/chama/backend/core/validation/MaxUtf8BytesValidator.java) — Valida o limite de 72 bytes UTF-8 do BCrypt no Spring Security 7 (evitando erro `500` em senhas longas com acentos/emojis).
- [`SafeHttpUrl.java`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrl.java) e [`SafeHttpUrlValidator.java`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrlValidator.java) — Garante URLs `http`/`https` com host público válido, bloqueando Stored XSS (`javascript:`, `data:`) e SSRF (`localhost`, faixas privadas/link-local).

### `core/exception/`
- [`ApiErrorResponse.java`](../src/main/java/com/chama/backend/core/exception/ApiErrorResponse.java) — Records imutáveis do envelope padrão de erro (`error.code`, `message`, `details`, `request_id`).
- [`AppException.java`](../src/main/java/com/chama/backend/core/exception/AppException.java) — Exceção base de domínio (`serialVersionUID = 1L`) com métodos fábrica (`conflict`, `unauthorized`, `forbidden`, `unprocessable`, `notFound`, `tooManyRequests`).
- [`DatabaseConstraintUtils.java`](../src/main/java/com/chama/backend/core/exception/DatabaseConstraintUtils.java) — Inspeciona SQLState `23505` / nome de constraint para mapear apenas violações reais de unicidade para `409`.
- [`GlobalExceptionHandler.java`](../src/main/java/com/chama/backend/core/exception/GlobalExceptionHandler.java) — `@RestControllerAdvice` que converte erros de validação (`422`), JSON inválido/campos extras (`400`), `404`/`405`/`415`, `AppException`, `AccessDeniedException` (`403`) e exceções inesperadas (`500`) para `ApiErrorResponse` sem expor stack traces ou PII.

---

## 3. Módulo de Usuários (`src/main/java/com/chama/backend/modules/user/`)

- [`UserRole.java`](../src/main/java/com/chama/backend/modules/user/model/UserRole.java) — Enum dos papéis (`STUDENT`, `PARTNER`, `ADMIN`) serializado em minúsculas (`student`, `partner`, `admin`).
- [`User.java`](../src/main/java/com/chama/backend/modules/user/model/User.java) — Entidade JPA da tabela `users` (nome, e-mail, hash BCrypt, bio, cidade, UF, papel, `xp_total`, `email_verified_at`, flag `is_active`, aceite legal `terms_version` / `terms_accepted_at`, timestamps de auditoria e `deleted_at`).
- [`StudentProfile.java`](../src/main/java/com/chama/backend/modules/user/model/StudentProfile.java) — Entidade JPA da tabela `student_profiles` vinculada 1:1 a `User` (`full_name`, `birth_date`, `city`, `neighborhood`, `guardian_consent_at`).
- [`UserRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/UserRepository.java) e [`StudentProfileRepository.java`](../src/main/java/com/chama/backend/modules/user/repository/StudentProfileRepository.java) — Interfaces `JpaRepository` para consultas de usuários e perfis.
- [`CreateUserRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/CreateUserRequest.java) — DTO de entrada de `POST /api/v1/users` com Bean Validation e normalização de e-mail, texto e UF.
- [`UserService.java`](../src/main/java/com/chama/backend/modules/user/service/UserService.java) — Regras de criação de usuário: bloqueio de `ADMIN` no cadastro público, unicidade de e-mail, hash BCrypt e inicialização de `xp_total = 0`.
- [`UserController.java`](../src/main/java/com/chama/backend/modules/user/controller/UserController.java) — Expõe `POST /api/v1/users` retornando `204 No Content`.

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
  tabela `events`; `city`/`state_uf` são colunas de texto simples (sem tabelas de localidade — Spec 06).
- [`EventRepository.java`](../src/main/java/com/chama/backend/modules/event/repository/EventRepository.java)
  — Interface `JpaRepository` de eventos; `findActiveByIdForUpdate` trava a linha (`FOR UPDATE`) para
  o controle de capacidade.
- [`RegistrationStatus.java`](../src/main/java/com/chama/backend/modules/event/model/RegistrationStatus.java)
  e [`EventRegistration.java`](../src/main/java/com/chama/backend/modules/event/model/EventRegistration.java)
  — Enum (`CONFIRMED`/`CANCELLED`) e entidade JPA da tabela `event_registrations`.
- [`EventRegistrationRepository.java`](../src/main/java/com/chama/backend/modules/event/repository/EventRegistrationRepository.java)
  — Busca inscrição por (evento, usuário) ou por (id, evento) e conta confirmadas por evento.
- [`EventRegistrationResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventRegistrationResponse.java)
  — DTO de saída da inscrição.
- [`EventRegistrationService.java`](../src/main/java/com/chama/backend/modules/event/service/EventRegistrationService.java)
  — Implementa `register`: valida usuário ativo, evento publicado e no prazo, duplicidade e capacidade,
  tudo numa transação com a linha do evento travada; e `cancel`: verifica posse (dono, organizador ou
  ADMIN), status e início do evento, e marca a inscrição como cancelada sob o mesmo lock.
- [`CreateEventRequest.java`](../src/main/java/com/chama/backend/modules/event/dto/CreateEventRequest.java)
  — DTO de entrada da criação de evento, com normalização de texto e UF na borda.
- [`EventResponse.java`](../src/main/java/com/chama/backend/modules/event/dto/EventResponse.java) — DTO
  de saída pública de um evento.
- [`EventMapper.java`](../src/main/java/com/chama/backend/modules/event/mapper/EventMapper.java) —
  Converte `CreateEventRequest` -> `Event` e `Event` -> `EventResponse`, isolando o `EventService` da
  montagem de objetos (SRP).
- [`EventService.java`](../src/main/java/com/chama/backend/modules/event/service/EventService.java) —
  Implementa `createEvent`, validando organizador ativo e consistência de localidade/link online por
  modalidade e intervalo de datas. Implementa também `publishEvent` (`DRAFT` -> `PUBLISHED`, só dono ou `ADMIN`).
- [`EventController.java`](../src/main/java/com/chama/backend/modules/event/controller/EventController.java)
  — Expõe `POST /api/v1/events` e `POST /api/v1/events/{event_id}/publish` (`PARTNER`/`ADMIN`) e
  `POST /api/v1/events/{event_id}/registrations` (`STUDENT`) via `@PreAuthorize` e
  `DELETE /api/v1/events/{event_id}/registrations/{registration_id}` (cancelamento; posse checada no serviço).

---

## 6. Módulo de Saúde (`src/main/java/com/chama/backend/modules/health/`)

- [`HealthController.java`](../src/main/java/com/chama/backend/modules/health/controller/HealthController.java) — Expõe `GET /health/live` (processo ativo), `GET /health/ready` (testa conexão real JDBC com PostgreSQL) e `GET /api/health` (retrocompatibilidade).

---

## 7. Migrações SQL e Testes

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
- [`ChamaBackendApplicationTests.java`](../src/test/java/com/chama/backend/ChamaBackendApplicationTests.java) — Smoke test de carga completa do contexto Spring + Flyway + JPA + Security.
- [`HealthControllerTest.java`](../src/test/java/com/chama/backend/modules/health/controller/HealthControllerTest.java) — Testa `/health/live`, `/health/ready` e `/api/health`.
- [`UserServiceTest.java`](../src/test/java/com/chama/backend/modules/user/service/UserServiceTest.java) — Testes unitários (Mockito + BCrypt real) da criação de usuários (`STUDENT`/`PARTNER`, bloqueio de `ADMIN`, unicidade, `xp_total = 0`).
- [`UserIntegrationTest.java`](../src/test/java/com/chama/backend/modules/user/controller/UserIntegrationTest.java) — Testes end-to-end de `POST /api/v1/users` (`204 No Content`), login subsequente em `/api/v1/auth/login`, `/me`, bloqueio de `ADMIN` (`422`), duplicidade (`409`), Mass Assignment (`400`) e rate limit (`429`).
- [`AuthServiceTest.java`](../src/test/java/com/chama/backend/modules/auth/service/AuthServiceTest.java) — Testes unitários (Mockito + BCrypt real) de regras LGPD, menor de idade, e-mail duplicado e hash dummy.
- [`AuthIntegrationTest.java`](../src/test/java/com/chama/backend/modules/auth/controller/AuthIntegrationTest.java) — Testes end-to-end HTTP via `MockMvc` cobrindo cadastro, login, `/me`, rotação e reuso de refresh token, logout, Mass Assignment (`400`), validação (`422`), falta de token (`401`) e rate limit (`429`).
- [`EventServiceTest.java`](../src/test/java/com/chama/backend/modules/event/service/EventServiceTest.java) — Testes unitários (Mockito) de consistência localidade/modalidade, intervalo de datas e organizador inativo.
- [`EventRegistrationServiceTest.java`](../src/test/java/com/chama/backend/modules/event/service/EventRegistrationServiceTest.java) — Testes unitários (Mockito) de capacidade, reativação de inscrição cancelada, evento cancelado, usuário inativo e cancelamento (dono, IDOR, duplicado, evento iniciado).
- [`EventPublishIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventPublishIntegrationTest.java) — Testes end-to-end da publicação: fluxo criar -> publicar -> inscrever, `ADMIN` publica qualquer evento, regressão BOLA/IDOR entre parceiros (`404`), transição inválida e evento já iniciado (`422`), RBAC (`403`), falta de token (`401`) e cancelamento (dono/organizador/admin, IDOR `404`, duplicado `409`, vaga liberada e reinscrição).
- [`EventRegistrationIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventRegistrationIntegrationTest.java) — Testes end-to-end da inscrição: sucesso, duplicidade (`409`), lotação (`409`), concorrência sem overbooking, prazo (`422`), rascunho/inexistente (`404`), id inválido (`400`), RBAC (`403`) e falta de token (`401`).
- [`EventIntegrationTest.java`](../src/test/java/com/chama/backend/modules/event/controller/EventIntegrationTest.java) — Testes end-to-end HTTP cobrindo criação por `PARTNER`/`ADMIN`, bloqueio de `STUDENT` (`403`), falta de token (`401`), validação (`422`) e Mass Assignment (`400`).
