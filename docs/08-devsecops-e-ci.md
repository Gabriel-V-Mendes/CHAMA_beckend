# 08 — Fluxo DevSecOps, CI Inicial e Conexões Seguras com Banco de Dados

Este guia documenta o fluxo de trabalho **DevSecOps**, a esteira de **Integração Contínua (CI)** no GitHub Actions e as **duas formas seguras de conexão ao PostgreSQL** (direta no código por chaves e via MCP somente leitura).

---

## 1. Visão Geral do Fluxo DevSecOps (Shift-Left → CI → Merge)

```mermaid
flowchart LR
    A["1. Código Local<br/>(.env / .env.mcp chmod 600)"] --> B["2. Pre-commit Hook<br/>devsecops-check.sh --quick"]
    B --> C["3. Pull Request<br/>Template + CODEOWNERS"]
    C --> D["4. CI: Build & Testes<br/>Java 25 + Flyway + H2"]
    C --> E["5. CI: Security Checks<br/>Gitleaks + Trivy SCA/IaC"]
    D --> F["6. CI: Docker Build<br/>Compose + Multi-stage"]
    E --> G["7. Revisão & Merge<br/>main protegida"]
    F --> G
```

---

## 2. Esteira de CI Inicial ([`.github/workflows/ci.yml`](../.github/workflows/ci.yml))

Dispara automaticamente em `push` e `pull_request` nas branches `main` e `develop`, usando `permissions: contents: read` (menor privilégio):

1. **`build-and-test`**: configura JDK 25 (Temurin) com cache Maven e executa `./mvnw clean verify -B` (compilação, testes unitários/integração, validação de migrações Flyway `V1`–`V9` e Hibernate `ddl-auto=validate`). Em caso de falha, publica os relatórios Surefire como artefato.
2. **`security-checks`**:
   - Verifica se nenhum arquivo sensível (`.env`, `.env.*` exceto `*.example`, `.pem`, `.key`, `.p12`, `.jks`, `settings*.json`) foi versionado no Git.
   - **ShellCheck** sobre todos os scripts em `scripts/*.sh`.
   - **Gitleaks** (com [`.gitleaks.toml`](../.gitleaks.toml)) para detectar vazamento de senhas, tokens e chaves em commits.
   - **Trivy** (`vuln,misconfig`) sobre `pom.xml`, `Dockerfile` e `docker-compose.yml`, falhando em vulnerabilidades `HIGH`/`CRITICAL` corrigíveis.
3. **`docker-build`** *(depende de `build-and-test`)*: valida `docker compose config -q`, executa `docker build` da imagem multi-stage Alpine (com `apk upgrade --no-cache` no estágio `runtime`) e roda **Trivy image scan** na imagem construída (`exit-code: 1` em `HIGH`/`CRITICAL` corrigíveis).

### Governança Adicional (`.github/` e raiz)
- [`.github/PULL_REQUEST_TEMPLATE.md`](../.github/PULL_REQUEST_TEMPLATE.md) — Checklist obrigatório de Spec-First, LGPD, OWASP, Flyway/rollback e testes.
- [`.github/CODEOWNERS`](../.github/CODEOWNERS) — Revisão obrigatória em rotas críticas (`core/security/`, `db/migration/`, `.github/`, `Dockerfile`).
- [`.github/dependabot.yml`](../.github/dependabot.yml) — Atualizações semanais automáticas de dependências Maven, GitHub Actions e Docker.
- [`SECURITY.md`](../SECURITY.md) — Política de segurança e canal privado para reporte de vulnerabilidades.

### Shift-Left Local (Antes do Commit)
Cada colaborador deve instalar o hook `pre-commit` uma única vez ao clonar o repositório:
```bash
./scripts/install-git-hooks.sh
```
E rodar a validação completa antes de abrir PR:
```bash
./scripts/devsecops-check.sh
```

---

## 3. Conexões Seguras ao PostgreSQL (2 Formas, Zero Segredos no Git)

### Forma 1 — Conexão Direta no Código via Chaves (`.env`)
O [`application.properties`](../src/main/resources/application.properties) **nunca armazena senhas reais**. Ele importa automaticamente o arquivo local `.env` (ignorado pelo `.gitignore` e protegido com `chmod 600`) via:
```properties
spring.config.import=optional:file:.env[.properties]
spring.datasource.url=${SPRING_DATASOURCE_URL:${DB_URL:jdbc:postgresql://localhost:5432/postgres}}
spring.datasource.username=${SPRING_DATASOURCE_USERNAME:${DB_USERNAME:chama_app}}
spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:${DB_PASSWORD:chama_dev_local_2026}}
```
*(Em produção no Railway/Render, injete `SPRING_DATASOURCE_URL` com `?sslmode=require`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `FRONTEND_URL` e as 3 chaves criptográficas distintas pelo painel de segredos — nunca use os defaults de desenvolvimento local.)*
1. Copie [`.env.example`](../.env.example) para `.env` e preencha suas credenciais locais.
2. Proteja o arquivo: `chmod 600 .env`.
3. Provisione a role da aplicação (sem `SUPERUSER`) e a role MCP:
   ```bash
   # PostgreSQL nativo (localhost:5432)
   sudo ./scripts/setup-postgres-security.sh

   # Ou no container Docker chama-postgres
   ./scripts/setup-postgres-security.sh --docker chama-postgres
   ```

### Forma 2 — Conexão via MCP com Menor Privilégio (`chama_mcp_readonly`)
Para consultas via Antigravity / agente de IA sem risco de alteração de dados ou vazamento de credenciais:
- O script [`scripts/setup-postgres-security.sh`](../scripts/setup-postgres-security.sh) cria a role `chama_mcp_readonly` com:
  - `default_transaction_read_only = on` (escrita/remoção bloqueadas no motor PostgreSQL);
  - `statement_timeout = 5s` (proteção anti-DoS);
  - **Column-Level Security (V1–V9):** revoga `PUBLIC` de todas as tabelas; em `users`, bloqueia `password_hash` e PII direto (`full_name`, `email`, `bio`, `avatar_url`); bloqueia totalmente `refresh_tokens`; oculta PII de menores em `student_profiles` (`full_name`, `birth_date`, `neighborhood`, `guardian_consent_at`); oculta PII de `contact_messages` (`full_name`, `contact`, `message`); e bloqueia `cnpj_encrypted`, `cnpj_hash` e `corporate_email_encrypted` em `partner_companies`.
- O wrapper [`scripts/mcp-postgres.sh`](../scripts/mcp-postgres.sh) lê `DATABASE_READONLY_URL` exclusivamente do `.env.mcp` (`chmod 600`, ignorado pelo Git), mantendo a configuração local do cliente MCP (ex.: `~/.gemini/settings.json`) **sem nenhuma senha em texto claro**.
- Após a primeira subida do Spring Boot (que aplica as migrações Flyway `V1`–`V9`), reexecute `setup-postgres-security.sh` para aplicar o *Column-Level Security* sobre todas as tabelas recém-criadas.
