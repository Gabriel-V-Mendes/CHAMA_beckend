# Spec 02 — Contrato de API (CHAMA_beckend)

## 1. Convenções Gerais
- **Base URL:** `/api/v1`
- **Formato:** `application/json; charset=utf-8`
- **Nomenclatura de rotas:** plural, lowercase e `kebab-case` (ex.: `/api/v1/opportunities`, `/api/v1/school-partners`).
- **Nomenclatura de campos JSON:** `snake_case` em todo o projeto (deserialização estrita rejeitando campos desconhecidos).
- **Datas e Horários:** ISO-8601 em UTC (`2026-11-24T18:30:00Z`).
- **IDs:** UUID v4 (evita enumeração sequencial de recursos).

## 2. Autenticação e Autorização
- Header padrão: `Authorization: Bearer <access_token>`
- Perfis (RBAC) previstos:
  - `student` (jovem/estudante)
  - `partner` (escola/instituição/empresa parceira)
  - `admin` (equipe gestora CHAMA)

### Endpoints de Usuários (`/api/v1/users`)
- `GET /api/v1/users` (`200 OK`, autenticado — `ADMIN`, paginado, filtro opcional `?role=`) — Lista usuários ativos para gestão administrativa.
- `POST /api/v1/users` (`204 No Content`, autenticado — `ADMIN`, com rate limit por IP) — Criação administrativa de contas `student` ou `partner` (ex.: escolas/instituições parceiras).
  - Request: `{ "full_name", "email", "password", "bio?", "city?", "state_uf?", "role" }`
  - Regras:
    - Exige autenticação com papel `ADMIN` validado no banco (autocadastro público deve usar `POST /api/v1/auth/register` com LGPD Art. 14 para estudantes ou `POST /api/v1/partner-companies/register` com moderação para empresas parceiras).
    - Senha validada com política forte e persistida apenas como hash BCrypt (custo >= 12).
    - `xp_total` inicializado automaticamente em `0`; `email_verified_at` inicia nulo; `created_at` e `updated_at` gravados com o mesmo timestamp.
    - Apenas os perfis `student` e `partner` podem ser criados neste endpoint (`admin` é rejeitado pois exige vínculo na allowlist `repository_collaborators` da V9).
  - Response: vazio (`204 No Content`).
  - Erros de negócio: `401 UNAUTHORIZED`, `403 FORBIDDEN`, `422 INVALID_USER_ROLE` (tentativa de criar `admin`), `409 EMAIL_ALREADY_EXISTS`, `422 VALIDATION_ERROR` (inclui UF inválida ou senha > 72 bytes UTF-8), `400 MALFORMED_REQUEST` (campos desconhecidos / Mass Assignment), `429 RATE_LIMIT_EXCEEDED`.
- `GET /api/v1/users/me` (`200 OK`, autenticado) — Retorna perfil completo seguro do titular para a página `/usuario` (`id`, `full_name`, `email`, `bio`, `city`, `state_uf`, `neighborhood`, `avatar_url`, `role`, `is_repo_collaborator`, `github_username`, `xp_total`, `email_verified_at`, `created_at`).
- `GET /api/v1/users/me/export` (`200 OK`, autenticado) — Exportação portátil em JSON dos dados pessoais do titular mantidos na plataforma (LGPD Art. 18, V): perfil, inscrições em eventos, tentativas de quizzes e, se aplicável, perfil mascarado de empresa parceira.
- `PATCH /api/v1/users/me` (`200 OK`, autenticado) — Atualiza dados editáveis do próprio perfil (`full_name`, `bio?`, `city?`, `state_uf?`, `neighborhood?`, `avatar_url?` validado por `@SafeHttpUrl`). Rejeita campos privilegiados (`role`, `xp_total`, `is_active`) com `400 MALFORMED_REQUEST`.
- `DELETE /api/v1/users/me` (`204 No Content`, autenticado) — Exclusão/anonimização definitiva da conta do titular (LGPD Art. 14 e Art. 18): anonimiza `users` (incluindo inutilização de `password_hash`), anonimiza `student_profiles` (incluindo `birth_date` e `guardian_consent_at`), anonimiza `partner_companies` e arquiva `partner_opportunities` (quando aplicável), desvincula `repository_collaborators` e revoga todos os refresh tokens ativos.
- `GET /api/v1/users/me/registrations` (`200 OK`, autenticado, paginado) — Lista inscrições em eventos do usuário autenticado ("Meus eventos" em `/usuario`).
- `GET /api/v1/users/me/quiz-attempts` (`200 OK`, autenticado, paginado) — Histórico de tentativas de quizzes do usuário autenticado (`/usuario`).

### Endpoints de Autenticação (`/api/v1/auth`)
- `POST /api/v1/auth/register` (`201 Created`) — Cadastro de novo estudante + criação do perfil inicial e emissão de tokens.
  - Request: `{ "email", "password", "full_name", "birth_date", "city", "neighborhood?", "terms_accepted": true, "terms_version", "guardian_consent?" }`
  - Response: `{ "access_token", "refresh_token", "token_type": "Bearer", "expires_in", "user": { "id", "email", "full_name", "role", "city" } }`
  - Erros de negócio: `409 EMAIL_ALREADY_EXISTS`, `422 GUARDIAN_CONSENT_REQUIRED`, `422 VALIDATION_ERROR`, `429 RATE_LIMIT_EXCEEDED`.
- `POST /api/v1/auth/login` (`200 OK`) — Autenticação de usuário existente.
  - Request: `{ "email", "password" }`
  - Response: `{ "access_token", "refresh_token", "token_type": "Bearer", "expires_in", "user": { ... } }`
  - Erros de negócio: `401 INVALID_CREDENTIALS`, `429 RATE_LIMIT_EXCEEDED`.
- `POST /api/v1/auth/refresh` (`200 OK`) — Rotaciona o refresh token sob lock pessimista (`SELECT ... FOR UPDATE`) e emite novo par de tokens.
  - Request: `{ "refresh_token" }`
  - Erros de negócio: `401 INVALID_TOKEN` (inválido, expirado, conta inativa ou reuso detectado), `429 RATE_LIMIT_EXCEEDED`.
- `POST /api/v1/auth/logout` (`204 No Content`) — Revoga o refresh token informado.
  - Request: `{ "refresh_token" }`
- `GET /api/v1/auth/me` (`200 OK`, autenticado) — Retorna resumo do usuário logado (`UserSummaryResponse`). Erros: `401 UNAUTHORIZED` / `401 INVALID_TOKEN`.

### Endpoints de Eventos (`/api/v1/events`, Spec 06)
- `GET /api/v1/events` (`200 OK`, público, paginado) — Lista eventos publicados (`status = published`, `deleted_at IS NULL`) para a página `/eventos`, com filtros opcionais: `category`, `modality`, `state_uf`, `city`, `starts_from`, `starts_to`, `page`, `page_size`. Inclui `confirmed_registrations`, `spots_available` e `is_registration_open`.
- `GET /api/v1/events/managed` (`200 OK`, autenticado — `PARTNER` ou `ADMIN`, paginado) — Lista rascunhos e publicados do organizador (ou todos, se `ADMIN`) para a página `/painel`.
- `GET /api/v1/events/{event_id}` (`200 OK`, público para `published`; rascunho/cancelado visível apenas ao dono `PARTNER` ou `ADMIN`, caso contrário `404 EVENT_NOT_FOUND` — BOLA/IDOR).
- `POST /api/v1/events` (`201 Created`, autenticado — `PARTNER` ou `ADMIN`) — Cria um novo evento com
  status inicial `draft`.
  - Request: `{ "title", "description", "category", "modality", "city?", "state_uf?", "address?",
    "online_url?", "starts_at", "ends_at", "registration_closes_at?", "capacity?" }` — `city`/
    `state_uf` obrigatórios salvo `modality = "online"`; `online_url` obrigatório salvo
    `modality = "presencial"`.
  - Response: `{ "id", "organizer_id", "title", "description", "category", "modality", "city",
    "state_uf", "address", "online_url", "cover_image_url?", "starts_at", "ends_at",
    "registration_closes_at", "capacity", "status", "created_at" }`
  - Erros de negócio: `422 EVENT_LOCATION_REQUIRED`, `422 EVENT_ONLINE_URL_REQUIRED`,
    `422 EVENT_INVALID_DATE_RANGE`, `403 FORBIDDEN` (papel sem permissão de organizar eventos).
- `PATCH /api/v1/events/{event_id}` (`200 OK`, autenticado — `PARTNER` dono ou `ADMIN`) — Atualiza dados de um evento ainda em `draft` (inclui `cover_image_url?`). Erros: `404 EVENT_NOT_FOUND`, `422 EVENT_NOT_EDITABLE`.
- `POST /api/v1/events/{event_id}/publish` (`200 OK`, autenticado — `PARTNER` dono do evento ou
  `ADMIN`) — Muda o status de `draft` para `published`, abrindo o evento para inscrições. Sem corpo.
  - Response: mesmo formato de `POST /api/v1/events`, com `"status": "published"`.
  - Erros de negócio: `404 EVENT_NOT_FOUND` (inexistente, removido ou de outro organizador — BOLA/IDOR,
    sem revelar que o rascunho existe), `403 COMPANY_NOT_APPROVED` (parceiro corporativo ainda `pending_review` ou `suspended`), `422 EVENT_INVALID_STATUS_TRANSITION` (evento não está em
    `draft`), `422 EVENT_ALREADY_STARTED` (`starts_at` já passou), `400 INVALID_PARAMETER` (`event_id` não é UUID), `403 FORBIDDEN` (papel diferente de `partner`/`admin` no banco).
- `POST /api/v1/events/{event_id}/cancel` (`200 OK`, autenticado — `PARTNER` dono ou `ADMIN`) — Cancela um evento em `draft` ou `published` e cancela em lote as inscrições `confirmed` associadas. Erros: `404 EVENT_NOT_FOUND`, `422 EVENT_INVALID_STATUS_TRANSITION`.
- `POST /api/v1/events/{event_id}/registrations` (`201 Created`, autenticado — `STUDENT` ou `ADMIN`, com rate limit por IP) — Inscreve o
  usuário autenticado no evento. Sem corpo: o `user_id` vem sempre do token (nunca do payload).
  - Response: `{ "id", "event_id", "status", "registered_at" }` — `status` sempre `confirmed`.
  - Regras: evento precisa estar `published`, não removido, e dentro do prazo
    (`registration_closes_at`, ou `starts_at` se nulo). Inscrição cancelada anteriormente é reativada.
    Unicidade por `(event_id, user_id)` e capacidade validadas sob lock da linha do evento + constraint `UNIQUE` no banco (sem duplicidade nem overbooking em concorrência).
  - Erros de negócio: `404 EVENT_NOT_FOUND` (inexistente, removido ou `draft`),
    `422 EVENT_REGISTRATION_CLOSED` (prazo encerrado ou evento `cancelled`/`completed`),
    `409 ALREADY_REGISTERED`, `409 EVENT_FULL`, `400 INVALID_PARAMETER` (`event_id` não é UUID),
    `403 FORBIDDEN` (papel diferente de `student`/`admin`), `429 RATE_LIMIT_EXCEEDED`.
- `DELETE /api/v1/events/{event_id}/registrations/{registration_id}` (`204 No Content`, autenticado —
  dono da inscrição, `PARTNER` organizador do evento ou `ADMIN`) — Cancela a inscrição, liberando a
  vaga. A linha é mantida com `status = cancelled` e `cancelled_at` preenchido; uma nova inscrição do
  mesmo usuário reativa essa mesma linha. Sem corpo.
  - Regras: evento precisa estar `published`, não removido, e ainda não iniciado (`starts_at` no
    futuro). Executado sob lock da linha do evento, como a inscrição.
  - Erros de negócio: `404 REGISTRATION_NOT_FOUND` (inexistente, de outro evento, ou de outro usuário
    sem ser organizador/admin — BOLA/IDOR, sem revelar a existência), `409 REGISTRATION_ALREADY_CANCELLED`,
    `422 REGISTRATION_CANCELLATION_CLOSED` (evento já começou ou está `cancelled`/`completed`),
    `400 INVALID_PARAMETER` (id não é UUID).

### Endpoints de Contato (`/api/v1/contact-messages`, página `/contato`)
- `POST /api/v1/contact-messages` (`201 Created`, público com rate limit por IP) — Registra mensagem de contato.
  - Request: `{ "full_name", "contact", "subject": "duvida|escola|mentoria|parceria", "message", "privacy_accepted": true }`
  - Response: `{ "id", "subject", "status": "new", "created_at" }` (sem ecoar PII).
- `GET /api/v1/contact-messages` (`200 OK`, autenticado — `ADMIN`, paginado) — Lista mensagens com filtros opcionais `?status=` e `?subject=`.
- `PATCH /api/v1/contact-messages/{message_id}/status` (`200 OK`, autenticado — `ADMIN`) — Atualiza status de triagem (`new`, `in_review`, `resolved`, `archived`).

### Endpoints de Quizzes (`/api/v1/quizzes`, página `/quizzes`)
- `GET /api/v1/quizzes` (`200 OK`, público, paginado) — Lista quizzes publicados com contagem de perguntas.
- `GET /api/v1/quizzes/{slug}` (`200 OK`, público) — Retorna perguntas e alternativas sem expor gabarito (`is_correct`), explicações ou códigos de trilha antes da submissão.
- `POST /api/v1/quizzes/{slug}/attempts` (`201 Created`, público ou autenticado via JWT opcional, com rate limit por IP) — Avalia tentativa completa (`answers: [{ question_id, option_id }]`). Quando autenticado, grava histórico e concede XP uma única vez por quiz (anti-XP-farming). Sem token, funciona anonimamente conforme LGPD.

### Endpoints de Conteúdo Institucional (páginas `/`, `/apoio`, `/faq`, `/privacidade`)
- `GET /api/v1/impact-metrics` (`200 OK`, público) — Métricas de impacto da Home e indicadores reais (estudantes ativos, eventos publicados, inscrições confirmadas).
- `GET /api/v1/stories` (`200 OK`, público, paginado) / `POST /api/v1/stories` (`201`, `ADMIN`) / `DELETE /api/v1/stories/{story_id}` (`204`, `ADMIN`) — Depoimentos da Home.
- `GET /api/v1/partners` (`200 OK`, público, paginado) / `POST /api/v1/partners` (`201`, `ADMIN`) / `DELETE /api/v1/partners/{partner_id}` (`204`, `ADMIN`) — Parceiros institucionais.
- `GET /api/v1/support-resources` (`200 OK`, público, paginado) / `POST /api/v1/support-resources` (`201`, `ADMIN`) / `DELETE /api/v1/support-resources/{resource_id}` (`204`, `ADMIN`) — Guias rápidos de `/apoio`.
- `GET /api/v1/faqs` (`200 OK`, público, paginado, filtro `?category=`) / `POST /api/v1/faqs` (`201`, `ADMIN`) / `DELETE /api/v1/faqs/{faq_id}` (`204`, `ADMIN`) — Perguntas frequentes de `/faq`.
- `GET /api/v1/legal-documents/current` (`200 OK`, público) — Versão vigente dos Termos de Compromisso e Política de Privacidade (`/privacidade` e `/termos`).

### Endpoints de Empresas Parceiras e Oportunidades (Spec 07)
- Contrato detalhado em [Spec 07 — Empresas Parceiras, Oportunidades e Hardening de Dados](./07-empresas-parceiras-e-oportunidades.md) cobrindo `/api/v1/partner-companies/**` e `/api/v1/opportunities/**`.

### Endpoints Administrativos e Colaboradores Oficiais do Repositório (V9)
- `POST /api/v1/admin/collaborators/activate` (`201 Created`, público com rate limit + token `COLLABORATOR_BOOTSTRAP_TOKEN` validado em tempo constante) — Ativa a conta `ADMIN` (com `is_repo_collaborator = true`) estritamente para um colaborador registrado na allowlist `repository_collaborators` (`Gabriel-V-Mendes`, `Montews`, `akaMaverick`, `Galmreis`). Usuários fora da allowlist recebem `403 NOT_REPOSITORY_COLLABORATOR`.
- `GET /api/v1/admin/collaborators` (`200 OK`, `ADMIN`) — Lista os colaboradores oficiais registrados no repositório e o status de ativação de cada conta.
- `POST /api/v1/admin/collaborators/{github_username}/link-user` (`200 OK`, `ADMIN` com `is_repo_collaborator = true`) — Promove e vincula uma conta já cadastrada (informando exatamente um identificador: `{ "user_id" }` ou `{ "email" }`) a `ADMIN` exclusivamente para um colaborador oficial da allowlist ainda não ativado.
- `GET /api/v1/users` (`200 OK`, `ADMIN`, paginado, filtro opcional `?role=student|partner|admin`) — Lista usuários ativos da plataforma sem expor credenciais.

## 3. Paginação Padrão (Listagens)
Query params: `?page=1&page_size=20` (máximo permitido: `page_size=100`).

```json
{
  "items": [],
  "meta": {
    "page": 1,
    "page_size": 20,
    "total_items": 142,
    "total_pages": 8
  }
}
```

## 4. Formato Padrão de Erros (RFC 7807 Simplificado)
Nunca retornar stack traces ou mensagens cruas de banco de dados.

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Os dados enviados são inválidos.",
    "details": [
      { "field": "email", "issue": "Formato de e-mail inválido" }
    ],
    "request_id": "req_9f8e7d6c"
  }
}
```

## 5. Códigos HTTP
- `200 OK` — Leitura ou atualização com sucesso
- `201 Created` — Recurso criado com sucesso
- `204 No Content` — Remoção ou ação sem corpo de resposta
- `400 Bad Request` / `422 Unprocessable Entity` — Erro de validação ou JSON malformado/campos inválidos
- `401 Unauthorized` — Token ausente, inválido, expirado ou credenciais inválidas
- `403 Forbidden` — Autenticado, mas sem permissão para o recurso
- `404 Not Found` — Recurso inexistente (ou ocultado por segurança)
- `409 Conflict` — Violação de unicidade (ex.: e-mail já cadastrado)
- `429 Too Many Requests` — Limite de requisições excedido
- `500 Internal Server Error` — Erro inesperado tratado e logado com `request_id`

## 6. Healthchecks
- `GET /health/live` — Verifica se o processo está de pé.
- `GET /health/ready` — Verifica conectividade com banco de dados e dependências críticas.
- `GET /actuator/health` — Probe Actuator com detalhes ocultos (`show-details=never`).
- `GET /api/health` — Endpoint legado mantido por retrocompatibilidade.

## 7. Documentação Interativa (OpenAPI 3 / Swagger UI)
- Todos os controllers REST são documentados com `@Tag`, `@Operation(summary, description)` e `@SecurityRequirement` (SpringDoc OpenAPI 3).
- **Controle por ambiente (`SPRINGDOC_*`):** controlada via `SPRINGDOC_API_DOCS_ENABLED` e `SPRINGDOC_SWAGGER_UI_ENABLED` (padrão `true`; defina como `false` para desabilitar a cadeia HTTP dedicada em modo *fail-closed*).
- **Proxy reverso HTTPS:** `server.forward-headers-strategy=framework` garante que `/v3/api-docs` e `/swagger-ui/index.html` respeitem `X-Forwarded-Proto`/`X-Forwarded-Host` em produção (ex.: `https://projeto-chama.up.railway.app/swagger-ui/index.html`).
- **Segurança da cadeia OpenAPI (`@Order(1)`):** libera apenas `GET` e `HEAD` em `/v3/api-docs/**`, `/swagger-ui.html` e `/swagger-ui/**`, com headers OWASP e CSP dedicada.
