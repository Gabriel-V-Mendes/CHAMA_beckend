## Resumo da Alteração
<!-- Descreva de forma objetiva o que foi feito e qual tarefa/issue está sendo atendida. -->

## Tipo de Mudança
- [ ] Nova funcionalidade (`feat`)
- [ ] Correção de bug (`fix`)
- [ ] Refatoração / melhoria técnica (`refactor`)
- [ ] Segurança / DevSecOps (`security` / `ci`)
- [ ] Banco de dados / Migração Flyway (`db`)
- [ ] Documentação (`docs`)

## Checklist DevSecOps, Arquitetura e LGPD
- [ ] **Spec-First:** `docs/specs/` atualizada caso contratos de API, regras ou tabelas tenham mudado.
- [ ] **Sem Vazamento de Dados:** Nenhum segredo, senha real, `.env`, `.env.mcp` ou PII (e-mail, CPF, senha, tokens) no código ou em logs.
- [ ] **Segurança HTTP / OWASP:** DTOs usam `record` + Bean Validation, sem Mass Assignment, e rotas `/:id` validam posse (BOLA/IDOR) e RBAC.
- [ ] **Banco de Dados:** Alterações de schema possuem migração `V{N}__*.sql` + script de reversão `docs/db/rollback/U{N}__*.sql` compatíveis com PostgreSQL e H2.
- [ ] **Testes:** `./mvnw clean verify -B` e `./scripts/devsecops-check.sh` executados com 100% de sucesso (incluindo testes de regressão para controles de segurança).
