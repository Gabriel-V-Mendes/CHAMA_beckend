# Spec 04 — Segurança da Informação & Conformidade LGPD

## 1. Princípios Inegociáveis
O projeto CHAMA lida com dados de jovens e estudantes (muitos deles menores de 18 anos). Segurança e privacidade são requisitos funcionais de primeira classe.

## 2. Conformidade LGPD
- **Minimização de Dados:** Coletar apenas o estritamente necessário para conectar o jovem às oportunidades. Não pedir documentos sensíveis (CPF, RG) se não houver necessidade legal real.
- **Proteção a Menores (Art. 14 da LGPD):** Fluxos envolvendo menores devem prever linguagem clara e registro auditável de consentimento de responsável quando exigido.
- **Direitos do Titular:** Prever endpoints/rotinas para exportação de dados do usuário e exclusão/anonimização definitiva de conta.
- **Base Legal e Logs:** Registrar timestamp e versão dos Termos de Uso e Política de Privacidade aceitos.

## 3. Autenticação, Senhas e Sessões
- **Hash de Senhas:** Usar exclusivamente `Argon2id` (preferencial) ou `bcrypt` (custo >= 12). Nunca usar MD5/SHA para senhas.
- **JWT:** Access token com expiração curta (ex.: 15 min) e Refresh token rotacionável com revogação em banco/cache.
- **Segredos:** Assinar tokens (`JWT_SECRET`) e cifrar/hashear dados sensíveis (`DATA_ENCRYPTION_KEY`, `DATA_HASH_PEPPER`) com chaves fortes e distintas entre si (mín. 256 bits / 32 bytes úteis cada), carregadas exclusivamente via variáveis de ambiente.
- **Dados Sensíveis em Repouso:** Documentos e contatos corporativos sensíveis (ex.: CNPJ e cópia do e-mail corporativo em `partner_companies`) usam `AES-256-GCM` + blind index `HMAC-SHA256` com pepper (`SensitiveDataCryptoService`).

## 4. Proteção de API (OWASP API Top 10)
- **BOLA / IDOR:** Em toda rota com `/:id`, validar no service/repository que o recurso pertence ao `current_user.id` ou que o usuário possui role `admin`.
- **Rate Limiting:** Aplicar limite restrito por IP em rotas `POST` sensíveis ou sujeitas a abuso (`/api/v1/users`, `/api/v1/auth/register`, `/api/v1/auth/login`, `/api/v1/auth/refresh`, `/api/v1/auth/logout`, `/api/v1/contact-messages`, `/api/v1/partner-companies/register`, `/api/v1/quizzes/*/attempts` e `/api/v1/events/*/registrations`).
- **CORS:** Permitir apenas origens explícitas (domínios oficiais do frontend). Nunca usar `*` com `allow_credentials=True`.
- **Headers de Segurança:** Configurar `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Strict-Transport-Security` (em HTTPS), `Content-Security-Policy`, `Referrer-Policy: no-referrer` e `Permissions-Policy`.

## 5. Logs e Observabilidade Segura
- **Mascaramento:** Nunca logar `Authorization`, cookies, senhas, tokens, e-mails completos ou datas de nascimento.
- **Rastreabilidade:** Incluir `request_id` em todos os logs para correlação sem expor dados pessoais.
