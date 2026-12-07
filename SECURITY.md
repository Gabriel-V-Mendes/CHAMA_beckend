# Política de Segurança — CHAMA Backend

O projeto **CHAMA** trata dados de jovens e menores de idade sob a **LGPD (Lei nº 13.709/2018)** e segue os controles do **OWASP API Security Top 10**.

## Camadas de Segurança Adotadas
- **Gestão de Segredos:** Nenhuma credencial real em código versionado. Segredos ficam apenas em variáveis de ambiente ou arquivos locais ignorados (`.env`, `.env.mcp`, `chmod 600`).
- **Autenticação e Senhas:** JWT stateless (`HS256`, TTL curto), refresh tokens opacos armazenados apenas como hash `SHA-256` com rotação e detecção de reuso, e senhas com **BCrypt (custo >= 12)**.
- **Banco de Dados (Menor Privilégio):** Role da aplicação sem `SUPERUSER` e role dedicada `chama_mcp_readonly` somente leitura com *Column-Level Security* bloqueando `password_hash`, `refresh_tokens` e dados sensíveis de menores.
- **Esteira DevSecOps (CI):** Validação automática de segredos (Gitleaks), vulnerabilidades em dependências e misconfigs (Trivy), build Docker e suíte completa de testes em todo PR.

## Como Reportar uma Vulnerabilidade
Não abra issues públicas para falhas de segurança. Reporte diretamente aos mantenedores via **GitHub Security Advisories** (aba *Security* do repositório) com descrição do impacto e passos mínimos para reprodução.
