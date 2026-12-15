# Política de Segurança — CHAMA Backend

O projeto **CHAMA** trata dados de jovens e menores de idade sob a **LGPD (Lei nº 13.709/2018)** e segue os controles do **OWASP API Security Top 10**.

## Camadas de Segurança Adotadas
- **Gestão de Segredos:** Nenhuma credencial real em código versionado. Segredos ficam apenas em variáveis de ambiente ou arquivos locais ignorados (`.env`, `.env.mcp`, `chmod 600`), com validação no startup de entropia mínima (≥ 256 bits) e separação criptográfica NIST SP 800-57 entre `JWT_SECRET`, `DATA_ENCRYPTION_KEY`, `DATA_HASH_PEPPER` e `COLLABORATOR_BOOTSTRAP_TOKEN`.
- **Autenticação, Criptografia e Senhas:** JWT stateless (`HS256`, TTL curto), refresh tokens opacos armazenados apenas como hash `SHA-256` com rotação sob lock pessimista e detecção de reuso, senhas com **BCrypt (custo >= 12)**, e dados corporativos sensíveis (`partner_companies`) cifrados em repouso com **AES-256-GCM** + índice cego **HMAC-SHA256**.
- **Banco de Dados (Menor Privilégio):** Role da aplicação sem `SUPERUSER` (inclusive em Docker via script de inicialização) e role dedicada `chama_mcp_readonly` somente leitura com *Column-Level Security* (V1–V9) bloqueando `password_hash`, `refresh_tokens`, PII de estudantes/menores, PII de `contact_messages` e colunas cifradas/hash de `partner_companies`.
- **Esteira DevSecOps (CI) e Container:** Validação automática de segredos (Gitleaks), ShellCheck em `scripts/*.sh`, vulnerabilidades em dependências, misconfigs e imagem Docker (Trivy com `exit-code: 1` em `HIGH`/`CRITICAL`), runtime Alpine mínimo com `apk upgrade --no-cache` e usuário não-root (`10001:10001`), CORS restrito a origens explícitas via `FRONTEND_URL` (bloqueando qualquer wildcard `*`) e suíte completa de testes em todo PR.

## Como Reportar uma Vulnerabilidade
Não abra issues públicas para falhas de segurança. Reporte diretamente aos mantenedores via **GitHub Security Advisories** (aba *Security* do repositório) com descrição do impacto e passos mínimos para reprodução.
