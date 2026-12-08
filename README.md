# CHAMA Backend

API REST oficial do projeto **CHAMA**, construída em **Java 25**, **Spring Boot 4.2.0** e **PostgreSQL**, com arquitetura monolítica modular, controles rigorosos de cibersegurança (**OWASP API Top 10**) e conformidade com a **LGPD**.

---

## Stack Principal

- **Linguagem:** Java 25
- **Framework:** Spring Boot 4.2.0 (`webmvc`, `validation`, `actuator`, `data-jpa`, `flyway`, `security`, `oauth2-resource-server`)
- **Documentação OpenAPI:** `springdoc-openapi-starter-webmvc-ui` 3.2.1 (`OpenApiConfig`)
- **Banco de Dados:** PostgreSQL 16+ / 18 (migrações versionadas via **Flyway** `V1`–`V8`)
- **Criptografia & Segurança:** JWT (`HS256`), BCrypt (custo >= 12), AES-256-GCM + HMAC-SHA256 (`SensitiveDataCryptoService`)
- **Build & Testes:** Apache Maven (`./mvnw`) + JUnit 5 + Mockito + MockMvc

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
- [Especificações Técnicas (Fonte da Verdade)](./docs/specs/README.md)
  - [Spec 07 — Empresas Parceiras, Oportunidades e Hardening de Dados](./docs/specs/07-empresas-parceiras-e-oportunidades.md)

---

## Quickstart com Docker (Recomendado para Colaboradores)

Com apenas **Docker** instalado, qualquer colaborador sobe o **PostgreSQL 17 persistente + Backend Java 25** com todas as migrações Flyway aplicadas automaticamente:

```bash
docker compose up --build -d
```

- Liveness: `GET http://localhost:8080/health/live`
- Readiness (testa o PostgreSQL): `GET http://localhost:8080/health/ready`
- Banco PostgreSQL acessível localmente em `localhost:5432` (padrão database `postgres`, usuário `Mendes`, senha `chama_dev_local_2026`, ou conforme definido no seu `.env`).
- Para rodar apenas o banco no Docker e a API na sua IDE: `docker compose up -d postgres`.

## Quickstart Local (Sem Docker)

1. **Copie o arquivo de variáveis de ambiente:**
   ```bash
   cp .env.example .env
   ```
   *(Em produção, defina `JWT_SECRET`, `DATA_ENCRYPTION_KEY` e `DATA_HASH_PEPPER` com chaves distintas de no mínimo 32 caracteres cada.)*
2. **Prepare Java 25 e PostgreSQL** (no Fedora, há um script pronto; para outros sistemas ou Docker, veja o [Guia de Ambiente](./docs/05-ambiente-de-desenvolvimento.md)):
   ```bash
   sudo ./scripts/setup-fedora.sh
   ```
3. **Inicie a aplicação no perfil `dev`:**
   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```
4. **Verifique os healthchecks e a documentação interativa (perfil `dev`):**
   - `GET http://localhost:8080/health/live`
   - `GET http://localhost:8080/health/ready`
   - Swagger UI (apenas `dev`): `http://localhost:8080/swagger-ui.html` | OpenAPI JSON: `http://localhost:8080/v3/api-docs`

---

## Endpoints Disponíveis

### Autenticação e Usuários (`/api/v1/auth`, `/api/v1/users`)

| Método | Rota | Descrição | Autenticação |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/users` | Cadastra usuário (`student` ou `partner`) e retorna `204 No Content` | Pública (Rate Limit) |
| `GET` | `/api/v1/users/me` | Perfil completo do usuário autenticado (`/usuario`) | `Bearer <access_token>` |
| `PATCH` | `/api/v1/users/me` | Atualiza perfil editável do próprio titular | `Bearer <access_token>` |
| `DELETE` | `/api/v1/users/me` | Exclui/anonimiza conta e revoga tokens (LGPD Art. 18) | `Bearer <access_token>` |
| `GET` | `/api/v1/users/me/registrations` | Lista inscrições em eventos do usuário (paginado) | `Bearer <access_token>` |
| `GET` | `/api/v1/users/me/quiz-attempts` | Histórico de tentativas de quizzes do usuário (paginado) | `Bearer <access_token>` |
| `POST` | `/api/v1/auth/register` | Autocadastro de estudante (LGPD Art. 14) com tokens | Pública (Rate Limit) |
| `POST` | `/api/v1/auth/login` | Autentica usuário existente | Pública (Rate Limit) |
| `POST` | `/api/v1/auth/refresh` | Rotaciona `refresh_token` e renova sessão | Pública (Rate Limit) |
| `POST` | `/api/v1/auth/logout` | Revoga `refresh_token` (`204 No Content`) | Pública (Rate Limit) |
| `GET` | `/api/v1/auth/me` | Retorna perfil resumido do usuário logado | `Bearer <access_token>` |

### Eventos e Inscrições (`/api/v1/events`)

| Método | Rota | Descrição | Autenticação / RBAC |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/events` | Lista eventos publicados com filtros e paginação | Pública |
| `GET` | `/api/v1/events/managed` | Lista rascunhos/publicados do organizador ou todos (`ADMIN`) | `PARTNER` / `ADMIN` |
| `GET` | `/api/v1/events/{eventId}` | Detalhes de evento publicado (ou rascunho/cancelado do dono/`ADMIN`) | Pública / `Bearer` |
| `POST` | `/api/v1/events` | Cria evento em status `draft` | `PARTNER` / `ADMIN` |
| `PATCH` | `/api/v1/events/{eventId}` | Atualiza rascunho de evento | Dono (`PARTNER`) / `ADMIN` |
| `POST` | `/api/v1/events/{eventId}/publish` | Publica evento (`draft` -> `published`) | Dono (`PARTNER`) / `ADMIN` |
| `POST` | `/api/v1/events/{eventId}/cancel` | Cancela evento (`draft`/`published` -> `cancelled`) | Dono (`PARTNER`) / `ADMIN` |
| `POST` | `/api/v1/events/{eventId}/registrations` | Inscreve estudante em evento publicado | `STUDENT` (Rate Limit) |
| `DELETE` | `/api/v1/events/{eventId}/registrations/{registrationId}` | Cancela inscrição liberando vaga | Dono / Organizador / `ADMIN` |

### Empresas Parceiras e Oportunidades (`/api/v1/partner-companies`, `/api/v1/opportunities`)

| Método | Rota | Descrição | Autenticação / RBAC |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/partner-companies/register` | Cadastra empresa parceira (`CNPJ` cifrado) e emite tokens | Pública (Rate Limit) |
| `GET` | `/api/v1/partner-companies` | Vitrine pública de empresas aprovadas (paginada) | Pública |
| `GET` | `/api/v1/partner-companies/{slug}` | Detalhes públicos de empresa aprovada | Pública |
| `GET` | `/api/v1/partner-companies/{slug}/opportunities` | Oportunidades publicadas da empresa (paginado) | Pública |
| `GET` | `/api/v1/partner-companies/me` | Perfil privado da própria empresa (CNPJ mascarado) | `PARTNER` / `ADMIN` |
| `PATCH` | `/api/v1/partner-companies/me` | Atualiza perfil institucional da empresa | `PARTNER` / `ADMIN` |
| `DELETE` | `/api/v1/partner-companies/me` | Anonimiza empresa, arquiva vagas e revoga tokens (LGPD Art. 18) | `PARTNER` / `ADMIN` |
| `GET` | `/api/v1/partner-companies/admin` | Lista empresas para moderação (`?status=`) | `ADMIN` |
| `POST` | `/api/v1/partner-companies/{companyId}/approve` | Aprova empresa parceira | `ADMIN` |
| `POST` | `/api/v1/partner-companies/{companyId}/suspend` | Suspende empresa parceira | `ADMIN` |
| `GET` | `/api/v1/opportunities` | Lista oportunidades publicadas (`curso`, `evento`, `vaga_trabalho`) | Pública |
| `GET` | `/api/v1/opportunities/managed` | Lista oportunidades da empresa ou todas (`ADMIN`) | `PARTNER` / `ADMIN` |
| `GET` | `/api/v1/opportunities/{opportunityId}` | Detalhes de oportunidade pública (ou rascunho do dono/`ADMIN`) | Pública / `Bearer` |
| `POST` | `/api/v1/opportunities` | Cria oportunidade em rascunho vinculada à empresa | `PARTNER` |
| `PATCH` | `/api/v1/opportunities/{opportunityId}` | Atualiza oportunidade | Dono / `ADMIN` |
| `POST` | `/api/v1/opportunities/{opportunityId}/publish` | Publica oportunidade (exige empresa `approved`) | Dono / `ADMIN` |
| `POST` | `/api/v1/opportunities/{opportunityId}/close` | Encerra oportunidade publicada | Dono / `ADMIN` |
| `DELETE` | `/api/v1/opportunities/{opportunityId}` | Arquiva oportunidade (soft delete) | Dono / `ADMIN` |

### Quizzes, Contato, Conteúdo Institucional e Saúde

| Método | Rota | Descrição | Autenticação / RBAC |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/quizzes` | Lista quizzes publicados (paginado) | Pública |
| `GET` | `/api/v1/quizzes/{slug}` | Retorna perguntas/alternativas sem gabarito | Pública |
| `POST` | `/api/v1/quizzes/{slug}/attempts` | Avalia tentativa anônima ou autenticada (XP único) | Pública / `Bearer` (Rate Limit) |
| `POST` | `/api/v1/contact-messages` | Envia mensagem pelo formulário `/contato` | Pública (Rate Limit) |
| `GET` | `/api/v1/contact-messages` | Lista mensagens para triagem (paginado) | `ADMIN` |
| `PATCH` | `/api/v1/contact-messages/{messageId}/status` | Atualiza status de triagem da mensagem | `ADMIN` |
| `GET` | `/api/v1/impact-metrics` | Métricas institucionais e indicadores da Home | Pública |
| `GET` / `POST` / `DELETE` | `/api/v1/stories`, `/partners`, `/support-resources`, `/faqs` | Leitura pública (paginada) e gestão administrativa de conteúdo | `GET` pública / `POST`,`DELETE` `ADMIN` |
| `GET` | `/api/v1/legal-documents/current` | Termos de Compromisso e Política de Privacidade vigentes | Pública |
| `GET` | `/health/live` | Verifica se o processo está ativo | Pública |
| `GET` | `/health/ready` | Verifica conectividade real com PostgreSQL | Pública |
| `GET` | `/api/health` | Endpoint legado de healthcheck | Pública |

Consulte exemplos de payloads e contratos completos em [`docs/04-fluxos-do-sistema.md`](./docs/04-fluxos-do-sistema.md), [`docs/specs/02-contrato-api.md`](./docs/specs/02-contrato-api.md) e [`docs/specs/07-empresas-parceiras-e-oportunidades.md`](./docs/specs/07-empresas-parceiras-e-oportunidades.md).

---

## Testes Automatizados

```bash
./mvnw clean test
```

---

## Como Contribuir em Equipe

1. Atualize sua `main` local (`git checkout main && git pull --rebase origin main`).
2. Crie uma branch para sua tarefa (`git checkout -b feat/nome-da-feature`).
3. Leia as specs em `docs/specs/` antes de alterar contratos ou tabelas (coordene a numeração sequencial de migrações Flyway — atualmente `V1`–`V8`, próxima `V9` — com o time).
4. Rode `./mvnw clean test` e verifique que nenhum segredo (`.env`) ou PII entrou no código/logs.
5. Faça commits no padrão **Conventional Commits** e abra um **Pull Request** para revisão.

Leia as instruções completas em [`docs/06-guia-de-contribuicao.md`](./docs/06-guia-de-contribuicao.md).
