# CHAMA Backend

API REST oficial do projeto **CHAMA**, construída em **Java 25**, **Spring Boot 4.2.0** e **PostgreSQL**, com arquitetura monolítica modular, controles rigorosos de cibersegurança (**OWASP API Top 10**) e conformidade com a **LGPD**.

---

## Stack Principal

- **Linguagem:** Java 25
- **Framework:** Spring Boot 4.2.0 (`webmvc`, `validation`, `actuator`, `data-jpa`, `flyway`, `security`, `oauth2-resource-server`)
- **Documentação API:** SpringDoc OpenAPI 3 (`springdoc-openapi-starter-webmvc-ui` 3.2.1, controlável via `SPRINGDOC_*`)
- **Banco de Dados:** PostgreSQL 16+ / 18 (migrações versionadas via **Flyway** `V1`–`V9`)
- **Build & Testes:** Apache Maven (`./mvnw`) + JUnit 5 + Mockito + MockMvc

---

## Ambientes Publicados

| Serviço / Recurso | URL |
| :--- | :--- |
| **API (Produção — Railway)** | `https://projeto-chama.up.railway.app` |
| **Swagger UI (Produção)** | `https://projeto-chama.up.railway.app/swagger-ui/index.html` |
| **OpenAPI 3 JSON (Produção)** | `https://projeto-chama.up.railway.app/v3/api-docs` |
| **Healthcheck Readiness** | `https://projeto-chama.up.railway.app/health/ready` |
| **Front-End (Produção — Vercel)** | `https://projeto-chama.vercel.app` |

---

## Documentação Completa (`docs/`)

Toda a documentação do projeto foi centralizada na pasta [`docs/`](./docs/README.md):

- [Índice Central da Documentação](./docs/README.md)
- [01 — Visão Geral e Como Funciona o Projeto](./docs/01-visao-geral-e-funcionamento.md)
- [02 — Regras de Negócio, Segurança e LGPD](./docs/02-regras-de-negocio.md)
- [03 — Mapa do Código (O que cada arquivo faz)](./docs/03-mapa-do-codigo.md)
- [04 — Fluxos do Sistema (Diagramas)](./docs/04-fluxos-do-sistema.md)
- [05 — Como Desenvolver Nesse Ambiente](./docs/05-ambiente-de-desenvolvimento.md)
- [06 — Guia de Contribuição para Colaboradores](./docs/06-guia-de-contribuicao.md)
- [07 — Guia do Setup Antigravity CLI](./docs/07-guia-antigravity.md)
- [08 — Fluxo DevSecOps, CI e Conexões Seguras](./docs/08-devsecops-e-ci.md)
- [09 — Auditoria 100%, Correções e Decisões (O Quê & Por Quê)](./docs/09-auditoria-revisao-e-decisoes.md)
- [10 — Guia de Integração Front-End × Back-End](./docs/10-guia-integracao-frontend.md)
- [Especificações Técnicas (Fonte da Verdade)](./docs/specs/README.md)

---

## Quickstart com Docker (Recomendado para Colaboradores)

Com apenas **Docker** instalado, qualquer colaborador sobe o **PostgreSQL 17 persistente + Backend Java 25** com todas as migrações Flyway aplicadas automaticamente:

```bash
docker compose up --build -d
```

- Liveness: `GET http://localhost:8080/health/live`
- Readiness (testa o PostgreSQL): `GET http://localhost:8080/health/ready`
- Banco PostgreSQL acessível localmente em `localhost:5432` (database padrão `postgres`, role da aplicação `chama_app` sem superuser, ou conforme definido no seu `.env`).
- Para rodar apenas o banco no Docker e a API na sua IDE: `docker compose up -d postgres`.

## Quickstart Local (Sem Docker)

1. **Copie o arquivo de variáveis de ambiente:**
   ```bash
   cp .env.example .env
   ```
2. **Prepare Java 25 e PostgreSQL** (no Fedora, há um script pronto; para outros sistemas ou Docker, veja o [Guia de Ambiente](./docs/05-ambiente-de-desenvolvimento.md)):
   ```bash
   sudo ./scripts/setup-fedora.sh
   ```
3. **Inicie a aplicação no perfil `dev`:**
   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```
4. **Verifique os healthchecks e o Swagger UI (perfil `dev`):**
   - `GET http://localhost:8080/health/live`
   - `GET http://localhost:8080/health/ready`
   - Swagger UI: `http://localhost:8080/swagger-ui/index.html` | OpenAPI JSON: `http://localhost:8080/v3/api-docs`

---

## Endpoints Disponíveis (Resumo por Domínio)

| Domínio | Base / Rotas Principais | Acesso |
| :--- | :--- | :--- |
| **Saúde** | `GET /health/live`, `GET /health/ready`, `GET /api/health` | Público |
| **Autenticação** | `POST /api/v1/auth/{register,login,refresh,logout}`, `GET /api/v1/auth/me` | Público (Rate Limit) / `Bearer` (`/me`) |
| **Usuários & LGPD** | `GET/POST /api/v1/users` (`ADMIN`), `GET/PATCH/DELETE /api/v1/users/me`, `GET /api/v1/users/me/{export,registrations,quiz-attempts}` | `Bearer` (`ADMIN` em `/users`) |
| **Eventos & Inscrições** | `GET /api/v1/events[/{id}]`, `GET /events/managed`, `POST/PATCH /events[/{id}]`, `POST /events/{id}/{publish,cancel}`, `POST/DELETE /events/{id}/registrations[/{reg_id}]` | Público (`GET`) / `STUDENT` / `PARTNER` / `ADMIN` |
| **Empresas & Oportunidades** | `POST /api/v1/partner-companies/register`, `GET /partner-companies[/{slug}]`, `GET/PATCH/DELETE /partner-companies/me`, `GET /partner-companies/admin`, `POST /{id}/{approve,suspend}`, `/api/v1/opportunities/**` | Público (vitrine) / `PARTNER` / `ADMIN` |
| **Quizzes** | `GET /api/v1/quizzes[/{slug}]`, `POST /api/v1/quizzes/{slug}/attempts` | Público ou `Bearer` opcional (Rate Limit) |
| **Contato** | `POST /api/v1/contact-messages` (público + Rate Limit), `GET/PATCH /api/v1/contact-messages[/{id}/status]` (`ADMIN`) | Público / `ADMIN` |
| **Conteúdo Institucional** | `GET /api/v1/{impact-metrics,legal-documents/current}`, `GET/POST/DELETE /api/v1/{stories,partners,support-resources,faqs}` | Público (`GET`) / `ADMIN` (`POST`/`DELETE`) |
| **Colaboradores Oficiais** | `POST /api/v1/admin/collaborators/activate`, `GET /api/v1/admin/collaborators`, `POST /api/v1/admin/collaborators/{github_username}/link-user` | Bootstrap allowlist / `ADMIN` |

Consulte todos os ~60 endpoints, payloads, códigos de erro e diagramas em [`docs/specs/02-contrato-api.md`](./docs/specs/02-contrato-api.md), [`docs/specs/07-empresas-parceiras-e-oportunidades.md`](./docs/specs/07-empresas-parceiras-e-oportunidades.md) e [`docs/04-fluxos-do-sistema.md`](./docs/04-fluxos-do-sistema.md).

---

## Testes Automatizados

```bash
./mvnw clean test
```

---

## Como Contribuir em Equipe

1. Atualize sua `main` local (`git checkout main && git pull --rebase origin main`).
2. Crie uma branch para sua tarefa (`git checkout -b feat/nome-da-feature`).
3. Leia as specs em `docs/specs/` antes de alterar contratos ou tabelas (coordene numeração de migrações Flyway — atualmente `V9`, próxima `V10` — com o time).
4. Rode `./scripts/devsecops-check.sh` (ou `./mvnw clean verify`) e verifique que nenhum segredo (`.env`) ou PII entrou no código/logs.
5. Faça commits no padrão **Conventional Commits** e abra um **Pull Request** para revisão.

Leia as instruções completas em [`docs/06-guia-de-contribuicao.md`](./docs/06-guia-de-contribuicao.md).
