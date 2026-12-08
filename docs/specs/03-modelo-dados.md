# Spec 03 — Modelo de Dados (CHAMA_beckend)

## 1. Convenções de Banco de Dados
- **Chaves Primárias:** `id` do tipo `UUID` (gerado via aplicação ou `gen_random_uuid()`).
- **Auditoria Obrigatória:** Toda tabela de domínio deve conter `created_at` (`TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP`) e `updated_at` (`TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP`).
- **Soft Delete (quando aplicável):** `deleted_at` (`TIMESTAMPTZ NULL`) para entidades que exigem histórico ou retenção controlada.
- **Nomenclatura:** `snake_case`, tabelas no plural (`users`, `student_profiles`, `refresh_tokens`, `events`, `event_registrations`, `contact_messages`, `quizzes`, `quiz_tracks`, `quiz_questions`, `quiz_options`, `quiz_attempts`, `stories`, `partners`, `support_resources`, `faq_items`, `legal_documents`, `partner_companies`, `partner_opportunities`, `repository_collaborators`).

> Para o detalhamento completo das tabelas de eventos/inscrições e de empresas parceiras/oportunidades, consulte a [Spec 06 — Modelo de Dados: Eventos](./06-modelo-dados-eventos.md) e a [Spec 07 — Empresas Parceiras e Oportunidades](./07-empresas-parceiras-e-oportunidades.md).

## 2. Entidades Principais (Domínio Inicial)

### `users`
Armazena credenciais, dados básicos de perfil, gamificação, papel de acesso e aceite legal (LGPD).
- `id` (UUID, PK)
- `full_name` (VARCHAR(150), NOT NULL) — *nome completo do usuário (V4)*
- `email` (VARCHAR(254), UNIQUE, NOT NULL)
- `password_hash` (TEXT, NOT NULL)
- `bio` (TEXT, NULLABLE) — *biografia opcional do usuário (V4)*
- `city` (VARCHAR(100), NULLABLE) — *cidade opcional do usuário (V4)*
- `state_uf` (VARCHAR(2), NULLABLE) — *sigla UF de 2 letras opcional (V4)*
- `avatar_url` (VARCHAR(500), NULLABLE) — *URL pública do avatar do usuário (V6)*
- `role` (VARCHAR(20), CHECK IN `STUDENT`, `PARTNER`, `ADMIN`)
- `is_repo_collaborator` (BOOLEAN, NOT NULL, DEFAULT FALSE) — *flag que identifica exclusivamente colaboradores oficiais do repositório com acesso ADMIN total (V9)*
- `github_user_id` (BIGINT, UNIQUE, NULLABLE, FK -> `repository_collaborators.github_user_id`) — *ID numérico imutável do colaborador no GitHub (V9)*
- `github_username` (VARCHAR(39), UNIQUE, NULLABLE) — *login do colaborador no GitHub (V9)*
- `xp_total` (BIGINT, NOT NULL, DEFAULT 0, CHECK >= 0) — *pontuação acumulada de gamificação (V4)*
- `email_verified_at` (TIMESTAMPTZ, NULLABLE) — *timestamp de verificação do e-mail (V4)*
- `is_active` (BOOLEAN, DEFAULT true)
- `terms_version` (VARCHAR(32), NULLABLE) — *versão dos Termos de Uso/Privacidade aceitos (obrigatório em `/auth/register`)*
- `terms_accepted_at` (TIMESTAMPTZ, NULLABLE) — *timestamp do aceite legal (obrigatório em `/auth/register`)*
- `created_at`, `updated_at`, `deleted_at` (*na criação, `updated_at` é gravado igual a `created_at`*)

### `student_profiles`
Dados do jovem conectado à plataforma (minimização de dados pela LGPD).
- `id` (UUID, PK)
- `user_id` (UUID, FK -> `users.id`, UNIQUE)
- `full_name` (VARCHAR(150), NOT NULL)
- `birth_date` (DATE, NOT NULL) — *necessário para verificar regra de menor de idade (LGPD Art. 14)*
- `neighborhood` (VARCHAR(100), NULLABLE)
- `city` (VARCHAR(100), NOT NULL)
- `guardian_consent_at` (TIMESTAMPTZ, NULLABLE) — *registro de consentimento do responsável para menores de 18 anos*
- `created_at`, `updated_at`

### `refresh_tokens`
Armazena exclusivamente o hash SHA-256 dos refresh tokens emitidos para suporte a rotação e revogação.
- `id` (UUID, PK)
- `user_id` (UUID, FK -> `users.id`)
- `token_hash` (VARCHAR(64), UNIQUE, NOT NULL)
- `expires_at` (TIMESTAMPTZ, NOT NULL)
- `revoked_at` (TIMESTAMPTZ, NULLABLE)
- `created_at` (TIMESTAMPTZ, NOT NULL)

### Entidades das Páginas do Front-end (V6 & V7)
- `contact_messages` — Mensagens enviadas pelo formulário público da página `/contato`, com aceite de privacidade obrigatório (`privacy_accepted = TRUE`) e fluxo de triagem (`NEW`, `IN_REVIEW`, `RESOLVED`, `ARCHIVED`).
- `quizzes`, `quiz_tracks`, `quiz_questions`, `quiz_options`, `quiz_attempts` — Catálogo de quizzes interativos (`KNOWLEDGE` e `CAREER`) da página `/quizzes`, com suporte a tentativas anônimas (LGPD) ou autenticadas com recompensa única de XP.
- `stories` — Depoimentos publicados na página inicial `/` (soft delete via `deleted_at`).
- `partners` — Parceiros institucionais exibidos no rodapé da Home `/` (soft delete via `deleted_at`).
- `support_resources` — Guias rápidos e materiais de apoio da página `/apoio` (soft delete via `deleted_at`).
- `faq_items` — Perguntas frequentes publicadas na página `/faq` com categorização (soft delete via `deleted_at`).
- `legal_documents` — Versões dos Termos de Compromisso e Política de Privacidade (`/privacidade` e `/termos`), alinhadas a `users.terms_version`.

### Entidades de Empresas Parceiras e Oportunidades (V8 — Spec 07)
- `partner_companies` — Perfil de empresas parceiras com CNPJ cifrado em AES-256-GCM (`cnpj_encrypted`), índice cego HMAC-SHA256 (`cnpj_hash`), e-mail corporativo cifrado, logo, descrições, ramo, redes sociais e status de moderação (`PENDING_REVIEW`, `APPROVED`, `SUSPENDED`).
- `partner_opportunities` — Oportunidades promovidas por empresas parceiras nos tipos `COURSE` (`curso`), `EVENT` (`evento`) e `JOB` (`vaga_trabalho`).

### Allowlist de Colaboradores Oficiais do Repositório (V9)
- `repository_collaborators` — Allowlist estrita no banco com os 4 colaboradores ativos do repositório `Gabriel-V-Mendes/CHAMA_beckend` (`github_user_id` PK, `github_username` UNIQUE, `display_name`, `github_permission`, flags `is_repo_collaborator = TRUE`, `is_platform_admin = TRUE`, `is_active`, e vínculo opcional `user_id` FK -> `users.id`). A constraint `chk_users_repo_collaborator_integrity` + FK `fk_users_repository_collaborator` em `users` impede no nível do banco que qualquer usuário fora dessa allowlist receba a flag `is_repo_collaborator = TRUE`.

### Entidades Futuras Planejadas
- `schools` — Escolas públicas e instituições comunitárias parceiras.
- `applications` — Candidaturas/interesses registrados na plataforma para oportunidades.

## 3. Índices e Migrações
- Criar índices explícitos em todas as chaves estrangeiras (`FK`) e colunas usadas em filtros (`role`, `city`, `expires_at`).
- Toda alteração de schema deve ser versionada via **Flyway** em `src/main/resources/db/migration/V{N}__{descricao}.sql`, com script de reversão manual correspondente documentado em `docs/db/rollback/U{N}__rollback_{descricao}.sql`.
