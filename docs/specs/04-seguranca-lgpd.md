# Spec 04 — Segurança da Informação & Conformidade LGPD

## 1. Princípios Inegociáveis
O projeto CHAMA lida com dados de jovens e estudantes (muitos deles menores de 18 anos). Segurança e privacidade são requisitos funcionais de primeira classe.

## 2. Conformidade LGPD
- **Minimização de Dados:** Coletar apenas o estritamente necessário para conectar o jovem às oportunidades. Não pedir documentos sensíveis (CPF, RG) se não houver necessidade legal real.
- **Proteção a Menores (Art. 14 da LGPD):** Fluxos envolvendo menores devem prever linguagem clara e registro auditável de consentimento de responsável (idade calculada no fuso `America/Sao_Paulo`, bloqueando menores sem `guardian_consent = true` com `422 GUARDIAN_CONSENT_REQUIRED`).
- **Direitos do Titular (Art. 18 da LGPD):** Disponibilizar exportação portátil de dados (`GET /api/v1/users/me/export`) e exclusão/anonimização definitiva (`DELETE /api/v1/users/me` e `DELETE /api/v1/partner-companies/me`, anonimizando `users`, `student_profiles` incluindo `birth_date`, `partner_companies` e revogando todas as sessões).
- **Base Legal e Retenção:** Registrar timestamp e versão vigente dos Termos de Uso e Política de Privacidade validada contra `legal_documents`, e manter rotina agendada de expurgo de `refresh_tokens` expirados/revogados antigos.

## 3. Autenticação, Senhas, Criptografia e Sessões
- **Hash de Senhas:** Usar exclusivamente `Argon2id` (preferencial) ou `bcrypt` (custo >= 12), com validação `@MaxUtf8Bytes(72)` para evitar truncamento/exceção no Spring Security 7. Nunca usar MD5/SHA para senhas.
- **JWT e Refresh Tokens:** Access token com expiração curta (15 min, `HS256`, validação de `iss`/`exp`) e Refresh token opaco (256 bits) armazenado apenas como hash `SHA-256`, rotacionado sob lock `SELECT ... FOR UPDATE` com detecção de reuso.
- **Criptografia em Repouso e Separação de Chaves (NIST SP 800-57):** Dados corporativos sensíveis (`partner_companies`) cifrados com `AES-256-GCM` + blind index `HMAC-SHA256` (`DATA_ENCRYPTION_KEY`, `DATA_HASH_PEPPER`, `JWT_SECRET` e `COLLABORATOR_BOOTSTRAP_TOKEN` devem ter ≥ 256 bits e ser distintos entre si).
- **Provisionamento de Administradores (Colaboradores do Repositório):** Nunca versionar senhas, hashes de senhas conhecidas ou e-mails pessoais no Git. Apenas colaboradores registrados na tabela allowlist `repository_collaborators` podem receber `is_repo_collaborator = true` e `role = ADMIN`, ativados mediante `COLLABORATOR_BOOTSTRAP_TOKEN` (fail-closed quando vazio, comparação em tempo constante e proteção por rate limit) ou vínculo por outro colaborador já ativo.

## 4. Proteção de API (OWASP API Top 10)
- **BOLA / IDOR:** Em toda rota com `/:id`, validar no service/repository que o recurso pertence ao `current_user.id` ou que o usuário possui role `admin` (retornando `404` sem vazar existência).
- **Rate Limiting:** Aplicar limite restrito por IP com cap *fail-closed* e `Retry-After` dinâmico em rotas `POST` sensíveis (`/api/v1/auth/*`, `/api/v1/users`, `/api/v1/contact-messages`, `/api/v1/partner-companies/register`, `/api/v1/admin/collaborators/activate`, `/api/v1/quizzes/*/attempts`, `/api/v1/events/*/registrations`).
- **Anti-SSRF e Stored XSS:** Validar URLs externas com `@SafeHttpUrl` (bloqueando esquemas não HTTP(S), credenciais embutidas, `localhost`, RFC 1918, CGNAT, link-local e IPv4-mapped IPv6).
- **CORS:** Permitir apenas origens explícitas resultantes da união entre `FRONTEND_URL` e `CORS_ALLOWED_ORIGINS` (em produção apenas domínios HTTPS oficiais como `https://projeto-chama.vercel.app`, sem `localhost`), com normalização de barra final, deduplicação, `allowCredentials = false` e validação no startup bloqueando qualquer origem contendo `*`.
- **Headers de Segurança:** Configurar `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Strict-Transport-Security`, `Referrer-Policy: no-referrer`, `Permissions-Policy` e `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`.
- **Banco de Dados & MCP Read-Only:** Role de aplicação `NOSUPERUSER` e role `chama_mcp_readonly` com `default_transaction_read_only = on`, `statement_timeout = 5s` e *Column-Level Security* (V1–V9) bloqueando `password_hash`, `refresh_tokens`, PII de estudantes/menores, PII de `contact_messages` e colunas cifradas/hash de `partner_companies`.

## 5. Logs e Observabilidade Segura
- **Mascaramento:** Nunca logar `Authorization`, cookies, senhas, tokens, e-mails completos ou datas de nascimento.
- **Rastreabilidade:** Incluir `request_id` em todos os logs para correlação sem expor dados pessoais.
