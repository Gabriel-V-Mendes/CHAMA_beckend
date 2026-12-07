# 07 — Guia Rápido do Setup Antigravity no CHAMA_beckend

Este repositório já inclui a estrutura de **Regras Globais, Agentes, Skills, Specs e modelos de MCP** em `.antigravityrules`, `.antigravity/` e `docs/specs/` para acelerar o trabalho com o **Antigravity CLI**.

---

## 1. Segurança Local (Para Cada Colaborador)

Verifique se o `.gitignore` ignora arquivos `.env*` locais e chaves privadas (mantendo apenas `*.example`):
```gitignore
.env
.env.local
.env.*.local
.env.mcp
.antigravity/mcp/settings.local.json
```

### Configurar Servidores MCP (Opcional)
1. Copie os servidores desejados de [`.antigravity/mcp/settings.example.json`](../.antigravity/mcp/settings.example.json) para sua configuração local do Antigravity/Gemini CLI (ex.: `~/.gemini/settings.json`).
2. Para o servidor `chama-postgres-readonly` (`scripts/mcp-postgres.sh`), provisione automaticamente a role somente leitura e o arquivo `.env.mcp` (`chmod 600`):
   ```bash
   sudo ./scripts/setup-postgres-security.sh           # PostgreSQL nativo
   # ou:
   ./scripts/setup-postgres-security.sh --docker       # Container Docker chama-postgres
   ```
   *(Ou copie `.env.mcp.example` da raiz para `.env.mcp`, preencha `DATABASE_READONLY_URL` da role `chama_mcp_readonly` e execute `chmod 600 .env.mcp`.)*
3. Para o servidor `github`, exporte `GITHUB_TOKEN` apenas no seu shell (`~/.bashrc` ou `~/.zshrc`) — **nunca** salve tokens reais no repositório:
   ```bash
   export GITHUB_TOKEN="seu_token_fine_grained"
   ```

---

## 2. Exemplos de Uso no Dia a Dia (Combos)

### Planejar uma nova feature (Tech Lead + Spec-First)
```text
@.antigravity/agents/techlead.md @.antigravity/skills/spec-first.md
Precisamos criar o módulo de cadastro e listagem de oportunidades em Java Spring.
```

### Implementar rápido economizando tokens (Backend + Caveman)
```text
@.antigravity/agents/backend.md @.antigravity/skills/caveman.md
Implemente GET /api/v1/opportunities com paginação seguindo @docs/specs/02-contrato-api.md
```

### Desenvolver guiado por testes (Backend + TDD)
```text
@.antigravity/agents/backend.md @.antigravity/skills/tdd-workflow.md
Crie a validação de inscrição duplicada em applications e valide com ./mvnw test.
```

### Auditoria de Segurança / LGPD antes do PR (Cybersecurity + Sec-Audit)
```text
@.antigravity/agents/cybersecurity.md @.antigravity/skills/sec-audit.md
Audite o módulo de autenticação verificando OWASP API Top 10 e @docs/specs/04-seguranca-lgpd.md
```

### Revisar o diff antes de abrir PR (Tech Lead + PR Review)
```text
@.antigravity/agents/techlead.md @.antigravity/skills/pr-review.md
Revise as alterações do meu branch atual antes de abrir o Pull Request.
```

### Investigar bug difícil (Backend + Root Cause)
```text
@.antigravity/agents/backend.md @.antigravity/skills/debug-root-cause.md
Investigue por que a validação de data de nascimento estava falhando entre 21h e 23h59 BRT antes da correção para America/Sao_Paulo.
```
