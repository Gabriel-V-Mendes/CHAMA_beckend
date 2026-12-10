# Spec 07 — Empresas Parceiras, Oportunidades e Hardening de Dados (CHAMA_beckend)

> Complementa as Specs [02 — Contrato de API](./02-contrato-api.md), [03 — Modelo de Dados](./03-modelo-dados.md) e [04 — Segurança e LGPD](./04-seguranca-lgpd.md).

## 1. Objetivo do Módulo (`modules/company`)
Permitir que empresas parceiras se cadastrem com conta corporativa própria (`UserRole.PARTNER`), gerenciem seu perfil institucional (logo, descrição de quem são e o que fazem, ramo de atuação, cidade/UF e redes sociais: site, LinkedIn, Instagram e YouTube) e publiquem oportunidades para jovens de escolas públicas e comunidades em três categorias:
- `curso` (`COURSE`)
- `evento` (`EVENT`)
- `vaga_trabalho` (`JOB`)

## 2. Camadas de Segurança e Conformidade LGPD (Defense-in-Depth)

### 2.1 Proteção de Dados Sensíveis no Banco de Dados (Em Repouso)
- **AES-256-GCM (`SensitiveDataCryptoService`):** CNPJ (`cnpj_encrypted`) e cópia do e-mail corporativo (`corporate_email_encrypted`) são cifrados na camada de aplicação com IV aleatório único de 96 bits (`SecureRandom`), tag de integridade de 128 bits e formato versionado (`v1:<base64>`), protegendo contra exposição em caso de dump ou backup vazado do banco.
- **Blind Index HMAC-SHA256 com Pepper (`cnpj_hash`):** unicidade e consulta de CNPJ usam `HMAC-SHA256` com chave dedicada (`DATA_HASH_PEPPER`), impedindo ataques de *rainbow table* ou força bruta sobre o espaço limitado de 14 dígitos do CNPJ.
- **Separação de Chaves (NIST SP 800-57):** `AppSecurityProperties` valida no startup que `JWT_SECRET`, `DATA_ENCRYPTION_KEY` e `DATA_HASH_PEPPER` tenham ≥ 32 bytes úteis (256 bits) e sejam **distintas entre si**, carregadas exclusivamente via variáveis de ambiente.
- **Minimização na Exibição:** a vitrine pública (`GET /api/v1/partner-companies`) **nunca** retorna CNPJ, e-mail corporativo ou `owner_user_id`. Mesmo na área privada da empresa (`GET /api/v1/partner-companies/me`), o CNPJ é exibido apenas mascarado (`**.***.***/**XX-XX`).

### 2.2 Autenticação, Senhas, APIs e Governança
- **Senhas:** política forte validada na borda (8–72 bytes UTF-8, maiúscula, minúscula, número e símbolo) + hash BCrypt com custo ≥ 12 (`users.password_hash`).
- **Validação Oficial de CNPJ (Numérico e Alfanumérico — IN RFB nº 2.229/2024):** `@ValidCnpj` aceita tanto CNPJs numéricos quanto alfanuméricos no padrão `[0-9A-Z]{12}[0-9]{2}` (normalizando pontuação padrão `. / -` e caixa alta antes da persistência/HMAC), bloqueia sequências repetidas e valida matematicamente ambos os dígitos verificadores da Receita Federal (módulo 11 com conversão `ASCII - 48`).
- **Moderação Anti-Spam / Anti-Phishing:** toda empresa recém-cadastrada nasce como `pending_review`. Apenas empresas `approved` pela equipe `ADMIN` aparecem na vitrine pública e podem publicar oportunidades (`POST /api/v1/opportunities/{id}/publish`).
- **Proteção contra BOLA/IDOR e Mass Assignment:**
  - `fail-on-unknown-properties=true` bloqueia campos privilegiados (`role`, `verification_status`, `status`, `owner_user_id`, `cnpj` em PATCH).
  - Toda operação por ID valida titularidade no banco (`owner_user_id == caller_id` ou `role == ADMIN`), retornando `404` quando pertence a outra empresa sem revelar existência.
- **Proteção XSS / SSRF:** todas as URLs (`logo_url`, `website_url`, `linkedin_url`, `instagram_url`, `youtube_url`, `application_url`) passam por `@SafeHttpUrl` (bloqueia `javascript:`, `data:`, `file:`, `localhost`, loopback e IPs privados/metadata).
- **Rate Limiting & Headers OWASP:** `POST /api/v1/partner-companies/register` protegido por limite por IP em `AuthRateLimitFilter`; headers `HSTS`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `CSP: default-src 'none'`, `Referrer-Policy: no-referrer` e `Permissions-Policy`.
- **LGPD (Art. 18 e Logs):** aceite explícito de termos (`terms_accepted = true`, `terms_version`, `terms_accepted_at`), zero PII em logs (apenas UUIDs e enums) e exclusão/anonimização definitiva via `DELETE /api/v1/partner-companies/me` (anonimiza empresa, arquiva oportunidades, anonimiza conta `users` e revoga todos os refresh tokens).

## 3. Modelo de Dados (Migração V8 / Rollback U8)
- **`partner_companies`:** `id`, `owner_user_id` (FK UNIQUE -> `users`), `company_name`, `slug` (UNIQUE), `cnpj_encrypted`, `cnpj_hash` (UNIQUE), `cnpj_last4`, `corporate_email_encrypted`, `logo_url`, `description`, `what_we_do`, `industry`, `city`, `state_uf`, `website_url`, `linkedin_url`, `instagram_url`, `youtube_url`, `verification_status` (`PENDING_REVIEW`, `APPROVED`, `SUSPENDED`), `verified_at`, `created_at`, `updated_at`, `deleted_at`.
- **`partner_opportunities`:** `id`, `company_id` (FK -> `partner_companies`), `type` (`COURSE`, `EVENT`, `JOB`), `title`, `description`, `modality` (`PRESENCIAL`, `ONLINE`, `HIBRIDO`), `city`, `state_uf`, `application_url`, `starts_at`, `expires_at`, `status` (`DRAFT`, `PUBLISHED`, `CLOSED`, `ARCHIVED`), `created_at`, `updated_at`, `deleted_at`.

## 4. Contrato de API

### Empresas Parceiras (`/api/v1/partner-companies`)
- `POST /api/v1/partner-companies/register` (`201 Created`, público com rate limit por IP) — Cadastra conta `PARTNER` + perfil da empresa (`pending_review`) e retorna tokens de sessão + perfil privado com CNPJ mascarado.
- `GET /api/v1/partner-companies` (`200 OK`, público, paginado) — Vitrine de empresas `approved` com filtros `?industry=`, `?state_uf=`, `?city=`, `?q=`.
- `GET /api/v1/partner-companies/{slug}` (`200 OK`, público) — Detalhes públicos de empresa `approved`.
- `GET /api/v1/partner-companies/{slug}/opportunities` (`200 OK`, público, paginado) — Oportunidades publicadas da empresa (`?type=curso|evento|vaga_trabalho`).
- `GET /api/v1/partner-companies/me` (`200 OK`, exclusivo `PARTNER`) — Perfil privado da própria empresa (`ADMIN` recebe `403 FORBIDDEN`).
- `PATCH /api/v1/partner-companies/me` (`200 OK`, exclusivo `PARTNER`) — Atualiza perfil editável da empresa.
- `DELETE /api/v1/partner-companies/me` (`204 No Content`, exclusivo `PARTNER`) — Exclusão e anonimização definitiva (LGPD Art. 18).
- `GET /api/v1/partner-companies/admin` (`200 OK`, `ADMIN`, paginado) — Moderação com filtro `?status=`.
- `POST /api/v1/partner-companies/{company_id}/approve` (`200 OK`, `ADMIN`) — Aprova empresa.
- `POST /api/v1/partner-companies/{company_id}/suspend` (`200 OK`, `ADMIN`) — Suspende empresa.

### Oportunidades (`/api/v1/opportunities`)
- `GET /api/v1/opportunities` (`200 OK`, público, paginado) — Oportunidades publicadas de empresas aprovadas (`?type=curso|evento|vaga_trabalho`, `?modality=`, `?industry=`, `?state_uf=`, `?city=`, `?company_slug=`).
- `GET /api/v1/opportunities/managed` (`200 OK`, `PARTNER`/`ADMIN`, paginado) — Fila da própria empresa (ou todas se `ADMIN`).
- `GET /api/v1/opportunities/{opportunity_id}` (`200 OK`, público se publicada + empresa aprovada; senão BOLA/IDOR `404`).
- `POST /api/v1/opportunities` (`201 Created`, exclusivo `PARTNER`) — Cria oportunidade em `draft` vinculada à empresa do titular autenticado (`ADMIN` recebe `403 FORBIDDEN` na criação e mantém acesso total de gestão/moderação nas demais operações).
- `PATCH /api/v1/opportunities/{opportunity_id}` (`200 OK`, dono ou `ADMIN`) — Atualiza oportunidade.
- `POST /api/v1/opportunities/{opportunity_id}/publish` (`200 OK`, dono ou `ADMIN`) — Publica oportunidade (exige empresa `approved`).
- `POST /api/v1/opportunities/{opportunity_id}/close` (`200 OK`, dono ou `ADMIN`) — Encerra oportunidade publicada.
- `DELETE /api/v1/opportunities/{opportunity_id}` (`204 No Content`, dono ou `ADMIN`) — Soft delete (`archived`).
