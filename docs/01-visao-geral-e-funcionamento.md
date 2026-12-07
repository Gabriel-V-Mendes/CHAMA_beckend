# 01 — Visão Geral e Como Funciona o Projeto

## 1. Propósito do CHAMA
O **CHAMA** é uma iniciativa social e educacional voltada a conectar jovens de escolas públicas e comunidades periféricas a oportunidades em tecnologia e inovação (cursos, mentorias, bolsas, eventos e vagas).

O repositório **`CHAMA_beckend`** é a API REST central da plataforma. Ele entrega a base arquitetural segura, persistência versionada em PostgreSQL (Flyway `V1`–`V8`), ciclo de **cadastro, autenticação e sessão**, **perfil do usuário e exclusão LGPD**, **eventos e inscrições**, **empresas parceiras e oportunidades** (com criptografia em repouso AES-256-GCM e blind index HMAC-SHA256), **quizzes**, **contato** e **conteúdo institucional**.

---

## 2. Stack Tecnológica

| Camada | Tecnologia | Versão / Detalhe |
| :--- | :--- | :--- |
| Linguagem | Java | **25** (Records imutáveis, tipagem forte) |
| Framework Web & DI | Spring Boot | **4.2.0** (`webmvc`, `validation`, `actuator`) |
| Documentação API | SpringDoc OpenAPI | **3.2.1** (`springdoc-openapi-starter-webmvc-ui`, esquema `bearerAuth`) |
| Segurança | Spring Security + OAuth2 Resource Server | **7.2.0** (JWT HS256, BCrypt custo >= 12, AES-256-GCM + HMAC-SHA256) |
| Persistência | Spring Data JPA (Hibernate) | `ddl-auto=validate`, `open-in-view=false` |
| Migrações de Banco | Flyway | Versionamento SQL automático no startup (`V1`–`V8`) |
| Banco de Dados | PostgreSQL | **16+ / 18** (H2 em modo PostgreSQL nos testes) |
| Build & Testes | Maven Wrapper (`./mvnw`) | JUnit 5, Mockito, MockMvc |

---

## 3. Arquitetura Monolítica Modular

O código em `src/main/java/com/chama/backend/` é dividido em **duas camadas principais** (conforme `ADR-001`):

1. **`core/` (Infraestrutura Transversal):**
   - Configurações globais validadas na subida (`core/config/` — `AppSecurityProperties`, `OpenApiConfig`, `WebEnumConverterConfig`).
   - DTOs compartilhados de paginação (`core/dto/` — `PageResponse`, `PaginationParams`).
   - Cadeia de segurança HTTP, filtros, JWT e criptografia em repouso (`core/security/`).
   - Validações customizadas na borda (`core/validation/` — `@MaxUtf8Bytes`, `@SafeHttpUrl`, `@ValidCnpj`).
   - Tratamento centralizado de erros no padrão RFC 7807 simplificado (`core/exception/`).
   - **Regra:** o `core/` não deve conter regras de negócio de domínio específico.

2. **`modules/` (Domínios de Negócio Isolados):**
   - Cada domínio (`auth`, `user`, `event`, `company`, `quiz`, `contact`, `content`, `health` e futuramente `school`, `application`) possui subpacotes claros:
     - `controller/` — Recebe HTTP, valida entrada (`@Valid`) e delega ao service.
     - `dto/` — Contratos imutáveis (`record`) de entrada e saída em `snake_case`.
     - `mapper/` — *(Opcional, ex.: `event`)* Conversão isolada entre DTOs e entidades.
     - `service/` — Regras de negócio, validações de domínio e fronteiras transacionais (`@Transactional`).
     - `repository/` — Interfaces Spring Data JPA para acesso ao banco.
     - `model/` — Entidades JPA e enums de domínio.

---

## 4. Caminho de uma Requisição HTTP

Toda requisição passa por um pipeline determinístico de segurança e observabilidade antes de chegar às regras de negócio:

```mermaid
flowchart LR
    C["Cliente (Web / Mobile)"] --> R["RequestIdFilter (X-Request-Id + MDC)"]
    R --> RL["AuthRateLimitFilter (POST públicos / sensíveis)"]
    RL --> SEC["SecurityFilterChain (CORS + Headers OWASP + JWT Bearer)"]
    SEC --> CTRL["Controller (@Valid + Jackson snake_case estrito)"]
    CTRL --> SVC["Service (@Transactional + Regras LGPD/Domínio)"]
    SVC --> REPO["Repository (Spring Data JPA)"]
    REPO --> DB["PostgreSQL (Schema gerenciado via Flyway)"]
    CTRL -.->|"Exceções"| EX["GlobalExceptionHandler (RFC 7807 sem PII)"]
```

### Por que esse pipeline protege a aplicação?
- **Rastreabilidade sem PII:** `RequestIdFilter` gera ou sanitiza `X-Request-Id` no início da chamada e limpa o `MDC` no `finally`.
- **Proteção contra força bruta e abuso:** `AuthRateLimitFilter` limita tentativas por IP em rotas `POST` sensíveis (`/api/v1/users`, `/api/v1/auth/*`, `/api/v1/contact-messages`, `/api/v1/partner-companies/register`, `/api/v1/quizzes/*/attempts` e `/api/v1/events/*/registrations`).
- **Anti-Mass Assignment:** Jackson está configurado com `fail-on-unknown-properties=true`, rejeitando imediatamente qualquer campo inesperado no JSON antes mesmo de chegar ao `Service`.
- **Schema previsível:** `spring.jpa.hibernate.ddl-auto=validate` impede que o Hibernate altere tabelas por conta própria; apenas o Flyway modifica o banco.
