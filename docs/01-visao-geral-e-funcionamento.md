# 01 — Visão Geral e Como Funciona o Projeto

## 1. Propósito do CHAMA
O **CHAMA** é uma iniciativa social e educacional voltada a conectar jovens de escolas públicas e comunidades periféricas a oportunidades em tecnologia e inovação (cursos, mentorias, bolsas, eventos e vagas).

O repositório **`CHAMA_beckend`** é a API REST central da plataforma. Ele entrega a base arquitetural segura, a persistência versionada em PostgreSQL (`V1`–`V9`) e todos os módulos de domínio: **autenticação/sessão (`auth`)**, **usuários/LGPD/colaboradores (`user`)**, **eventos e inscrições (`event`)**, **empresas parceiras e oportunidades (`company`)**, **quizzes (`quiz`)**, **contato (`contact`)**, **conteúdo institucional (`content`)** e **observabilidade (`health`)**.

---

## 2. Stack Tecnológica

| Camada | Tecnologia | Versão / Detalhe |
| :--- | :--- | :--- |
| Linguagem | Java | **25** (Records imutáveis, tipagem forte) |
| Framework Web & DI | Spring Boot | **4.2.0** (`webmvc`, `validation`, `actuator`) |
| Documentação API | SpringDoc OpenAPI 3 | **3.2.1** (`OpenApiConfig`, controlável via `SPRINGDOC_*` com suporte a proxy HTTPS) |
| Segurança | Spring Security + OAuth2 Resource Server | **7.2.0** (JWT HS256 + BCrypt custo >= 12 + AES-256-GCM/HMAC-SHA256) |
| Persistência | Spring Data JPA (Hibernate) | `ddl-auto=validate`, `open-in-view=false` |
| Migrações de Banco | Flyway | Versionamento SQL automático no startup |
| Banco de Dados | PostgreSQL | **16+ / 18** (H2 em modo PostgreSQL nos testes) |
| Build & Testes | Maven Wrapper (`./mvnw`, Maven `3.10.3`) | JUnit 5, Mockito, MockMvc (139 testes automatizados) |
| Container & Deploy | Docker multi-stage Alpine + Railway | `eclipse-temurin:25-jre-alpine` (`apk upgrade`, `JAVA_OPTS` 75% RAM) em `https://projeto-chama.up.railway.app` |

---

## 3. Arquitetura Monolítica Modular

O código em `src/main/java/com/chama/backend/` é dividido em **duas camadas principais** (conforme `ADR-001`):

1. **`core/` (Infraestrutura Transversal):**
   - Configurações globais validadas na subida e conversores de enum (`core/config/`).
   - DTOs compartilhados de paginação `{items, meta}` (`core/dto/`).
   - Cadeia de segurança HTTP, filtros, JWT, criptografia em repouso AES-256-GCM e índice cego HMAC-SHA256 (`core/security/`).
   - Tratamento centralizado de erros no padrão RFC 7807 simplificado e inspeção de constraints (`core/exception/`).
   - Validadores customizados (`@MaxUtf8Bytes`, `@SafeHttpUrl`, `@ValidCnpj`) em `core/validation/`.
   - **Regra:** o `core/` não deve conter regras de negócio de domínio específico.

2. **`modules/` (Domínios de Negócio Isolados):**
   - Os 8 domínios ativos (`auth`, `company`, `contact`, `content`, `event`, `health`, `quiz`, `user`) seguem subpacotes claros:
     - `controller/` — Recebe HTTP, valida entrada (`@Valid`) e delega ao service.
     - `dto/` — Contratos imutáveis (`record`) de entrada e saída em `snake_case`.
     - `mapper/` — Conversores e normalizadores específicos do domínio (ex.: `EventMapper`).
     - `service/` — Regras de negócio, validações de domínio e fronteiras transacionais (`@Transactional`).
     - `repository/` — Interfaces Spring Data JPA para acesso ao banco.
     - `model/` — Entidades JPA e enums de domínio.

---

## 4. Caminho de uma Requisição HTTP

Toda requisição passa por um pipeline determinístico de segurança e observabilidade antes de chegar às regras de negócio:

```mermaid
flowchart LR
    C["Cliente (Web / Mobile)"] --> R["RequestIdFilter (X-Request-Id + MDC)"]
    R --> RL["AuthRateLimitFilter (Rotas POST sensíveis)"]
    RL --> SEC["SecurityFilterChain (CORS + Headers OWASP + JWT Bearer)"]
    SEC --> CTRL["Controller (@Valid + Jackson snake_case estrito)"]
    CTRL --> SVC["Service (@Transactional + Regras LGPD/Domínio)"]
    SVC --> REPO["Repository (Spring Data JPA)"]
    REPO --> DB["PostgreSQL (Schema gerenciado via Flyway)"]
    CTRL -.->|"Exceções"| EX["GlobalExceptionHandler (RFC 7807 sem PII)"]
```

### Por que esse pipeline protege a aplicação?
- **Rastreabilidade sem PII:** `RequestIdFilter` gera ou sanitiza `X-Request-Id` no início da chamada e limpa o `MDC` no `finally`.
- **Proteção contra força bruta e spam:** `AuthRateLimitFilter` limita tentativas por IP com `Retry-After` dinâmico em uma lista fechada de rotas `POST` sensíveis (`/api/v1/auth/*`, `/api/v1/users`, `/api/v1/contact-messages`, `/api/v1/partner-companies/register`, `/api/v1/admin/collaborators/activate`, `/api/v1/quizzes/*/attempts` e `/api/v1/events/*/registrations`).
- **Anti-Mass Assignment:** Jackson está configurado com `fail-on-unknown-properties=true`, rejeitando imediatamente qualquer campo inesperado no JSON antes mesmo de chegar ao `Service`.
- **Schema previsível:** `spring.jpa.hibernate.ddl-auto=validate` impede que o Hibernate altere tabelas por conta própria; apenas o Flyway modifica o banco.
