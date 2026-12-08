# Spec 01 — Arquitetura do Sistema (CHAMA_beckend)

## 1. Contexto do Produto
O **CHAMA** é uma iniciativa social e educacional voltada a conectar jovens de escolas públicas e comunidades periféricas a oportunidades em tecnologia e inovação. O backend (`CHAMA_beckend`) centraliza autenticação, gestão de perfis, escolas/parceiros, oportunidades/trilhas e acompanhamento de inscrições.

## 2. Stack Tecnológica
- **Linguagem / Runtime:** Java 25
- **Framework:** Spring Boot 4.2.0 (`webmvc`, `validation`, `actuator`, `data-jpa`, `security`, `oauth2-resource-server`)
- **Banco de Dados:** PostgreSQL 16+ / 18
- **ORM / Migrações:** Spring Data JPA (Hibernate) + Flyway (`V1`–`V9`)
- **Documentação API:** SpringDoc OpenAPI 3 (`springdoc-openapi-starter-webmvc-ui` 3.2.1 + `OpenApiConfig`, ativo apenas em `dev`)
- **Segurança:** Spring Security 7 (JWT HS256 via OAuth2 Resource Server + BCrypt custo >= 12 + AES-256-GCM/HMAC-SHA256)
- **Build:** Apache Maven (`./mvnw`)
- **Observabilidade:** Logs estruturados com correlação `request_id`, Healthchecks (`/health/live`, `/health/ready`, `/actuator/health`)

## 3. Estrutura de Camadas (Monolito Modular)
```text
src/main/java/com/chama/backend/
├── ChamaBackendApplication.java
├── core/                  # Infraestrutura transversal (config, dto, exception, security, validation)
│   ├── config/            # Properties tipadas (AppSecurityProperties), OpenApiConfig e conversores de enum
│   ├── dto/               # PageResponse e PaginationParams ({items, meta})
│   ├── exception/         # AppException, DatabaseConstraintUtils e GlobalExceptionHandler (RFC 7807)
│   ├── security/          # RequestIdFilter, AuthRateLimitFilter, JWT, AES-256-GCM/HMAC e SecurityConfig
│   └── validation/        # @MaxUtf8Bytes, @SafeHttpUrl e @ValidCnpj
└── modules/               # Módulos por domínio (auth, company, contact, content, event, health, quiz, user)
    └── <dominio>/
        ├── controller/    # Camada HTTP REST e validação de entrada
        ├── dto/           # Records imutáveis de request/response
        ├── mapper/        # Conversores específicos de domínio (opcional, ex.: EventMapper)
        ├── service/       # Regras de negócio, RBAC/BOLA e transações
        ├── repository/    # Interfaces Spring Data JPA
        └── model/         # Entidades JPA e enums de domínio
```

## 4. Requisitos Não-Funcionais
- **Disponibilidade:** Resposta rápida em redes móveis (payloads enxutos e paginados).
- **Segurança:** Conformidade estrita com LGPD e OWASP API Top 10.
- **Testabilidade:** Serviços desacoplados para testes unitários rápidos (Mockito) e testes de integração isolados (MockMvc + H2 em modo PostgreSQL + Flyway).

## 5. Registro de Decisões Arquiteturais (ADRs)
| ID | Data | Decisão | Motivo | Status |
| :--- | :--- | :--- | :--- | :--- |
| ADR-001 | 2026-11 | Arquitetura monolítica modular por domínio | Facilita entrega rápida, manutenção por time enxuto e evolução futura | Aprovado |
| ADR-002 | 2026-11 | PostgreSQL como banco relacional principal | Integridade referencial forte para usuários, escolas, empresas e inscrições | Aprovado |
| ADR-003 | 2026-11 | Autenticação Stateless JWT HS256 curta (15 min) + Refresh Token opaco rotacionável (hash SHA-256 em banco) | Evita sessões em servidor, permite revogação imediata e detecta reuso de refresh tokens | Aprovado |
| ADR-004 | 2026-11 | Criptografia em repouso AES-256-GCM + índice cego HMAC-SHA256 + separação de chaves (NIST SP 800-57) | Protege CNPJ e dados corporativos sensíveis em caso de vazamento do banco/backup (Spec 07) | Aprovado |
| ADR-005 | 2026-12 | Allowlist explícita de colaboradores oficiais do repositório (`repository_collaborators`, V9) | Impede escalação de privilégio para `ADMIN` sem versionar senhas ou e-mails no Git | Aprovado |
