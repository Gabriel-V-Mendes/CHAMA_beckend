# 09 — Auditoria 100% do Código, Correções e Decisões de Engenharia (O Quê & Por Quê)

Este documento registra, de forma transparente e didática, **tudo o que foi construído, auditado e corrigido** no repositório **`CHAMA_beckend`** — explicando não apenas **o que** mudou, mas **por que** cada decisão técnica e camada de segurança foi adotada à luz de **OWASP API Security Top 10**, **LGPD (Lei nº 13.709/2018)** e engenharia de software sustentável.

---

## 1. Visão Geral da Arquitetura de Defesa em Profundidade

```mermaid
flowchart TD
    A["Cliente / Frontend"] --> B["RequestIdFilter<br/>(X-Request-Id + MDC em todos os logs)"]
    B --> C["AuthRateLimitFilter<br/>(Lista explícita de rotas, cap 10k chaves, Retry-After dinâmico)"]
    C --> D["Spring Security 7<br/>(JWT HS256 + validação de iss + RBAC + Headers OWASP)"]
    D --> E["Validação na Borda (DTOs record)<br/>(@MaxUtf8Bytes, @SafeHttpUrl, 27 UFs IBGE, fail-on-unknown)"]
    E --> F["Camada de Serviço (@Transactional)<br/>(Validação de papel no banco, locks FOR UPDATE, fuso America/Sao_Paulo)"]
    F --> G["PostgreSQL 17/18 + Flyway V1–V9<br/>(Constraints CHECK, índices otimizados, roles de menor privilégio)"]
    G -.-> H["MCP Read-Only (chama_mcp_readonly)<br/>(default_transaction_read_only + Column-Level Security V1–V9 + .env.mcp chmod 600)"]
```

---

## 2. Cadastro de Usuários (`POST /api/v1/users` — Tarefa 1) e Evolução do Schema (`V4` e `V5`)

### O que foi feito
- **Migração [`V4__add_user_profile_fields.sql`](../src/main/resources/db/migration/V4__add_user_profile_fields.sql)** + rollback [`U4__rollback_add_user_profile_fields.sql`](../docs/db/rollback/U4__rollback_add_user_profile_fields.sql): adicionou `full_name`, `bio`, `city`, `state_uf`, `xp_total` (default `0`, `CHECK >= 0`) e `email_verified_at` à tabela `users`.
- **Endpoint `POST /api/v1/users`** ([`UserController.java`](../src/main/java/com/chama/backend/modules/user/controller/UserController.java), [`UserService.java`](../src/main/java/com/chama/backend/modules/user/service/UserService.java), [`CreateUserRequest.java`](../src/main/java/com/chama/backend/modules/user/dto/CreateUserRequest.java)):
  - Persiste senha exclusivamente como **hash BCrypt custo >= 12**.
  - Inicializa `xp_total = 0`, `email_verified_at = null` e grava `updated_at` idêntico ao `created_at` na criação.
  - Retorna **`204 No Content`** em caso de sucesso e integra-se imediatamente ao fluxo de `POST /api/v1/auth/login` e `GET /api/v1/auth/me`.
  - Bloqueia a criação do perfil **`ADMIN`** no cadastro público (`422 INVALID_USER_ROLE`).
- **Migração [`V5__security_and_integrity_hardening.sql`](../src/main/resources/db/migration/V5__security_and_integrity_hardening.sql)** + rollback [`U5__rollback_security_and_integrity_hardening.sql`](../docs/db/rollback/U5__rollback_security_and_integrity_hardening.sql): adicionou constraints e índices descobertos na revisão 100% do código sem alterar migrações anteriores (preservando os checksums do Flyway).

### Por que foi feito assim
- **Bloqueio de `ADMIN` na borda de negócio:** impedir escalação vertical de privilégio (OWASP API5: Broken Function Level Authorization) em rota pública.
- **Migração `V5` em vez de editar `V1`–`V4`:** no Flyway, alterar um script SQL já aplicado quebra o checksum do histórico (`flyway_schema_history`) em qualquer banco existente. Toda evolução de schema é sempre aditiva (`V{N+1}`) acompanhada de seu rollback manual (`U{N+1}`).
- **Restauração completa no rollback `U4` e pré-requisitos em `U1`/`U2`:** durante a auditoria percebemos que `U4` não restaurava `SET NOT NULL` em `terms_version`/`terms_accepted_at` e `U1`/`U2` não documentavam a ordem de dependência de chaves estrangeiras (`U5 -> U4 -> U3 -> U2 -> U1`). Corrigimos todos os rollbacks para garantir reversão previsível em emergências.

---

## 3. Revisão 100% do Código — Falhas Encontradas e Por Que Cada Uma Foi Corrigida

A auditoria cobriu **100% das classes Java (`core`, `auth`, `user`, `event`, `health`), testes, migrações SQL, scripts shell, Docker, `.github/workflows/ci.yml` e especificações**. Abaixo estão todas as falhas críticas, altas e médias corrigidas e sua motivação técnica:

### 3.1 Segurança de Autenticação, Sessão e Proteção contra DoS

| Severidade | Falha Encontrada | Correção Aplicada | Por que era perigosa |
| :--- | :--- | :--- | :--- |
| **CRÍTICA** | **OOM + amplificação de CPU O(N²) no `AuthRateLimitFilter`:** o filtro aceitava qualquer path com prefixo `/api/v1/auth/` e indexava `ip:path` sem teto de memória; acima de 1.000 chaves varria o mapa inteiro a cada requisição. | Lista fechada `PROTECTED_POST_PATHS`, teto máximo de 10.000 chaves (*fail-closed*), limpeza cadenciada a cada 30s, contagem atômica dentro do `compute()` e header `Retry-After` dinâmico ([`AuthRateLimitFilter.java`](../src/main/java/com/chama/backend/core/security/AuthRateLimitFilter.java)). | Um atacante enviando `POST /api/v1/auth/<aleatorio>` conseguia derrubar a JVM por falta de memória (*OutOfMemoryError*) ou travar a CPU (OWASP API4). |
| **CRÍTICA** | **Condição de corrida (TOCTOU) na rotação de Refresh Token:** `findByTokenHash()` sem lock permitia que dois `POST /api/v1/auth/refresh` simultâneos com o mesmo token fossem ambos aceitos, emitindo dois pares de tokens válidos. | Criado `findByTokenHashForUpdate` com `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`) e `@Modifying(clearAutomatically = true, flushAutomatically = true)` ([`RefreshTokenRepository.java`](../src/main/java/com/chama/backend/modules/auth/repository/RefreshTokenRepository.java), [`AuthService.java`](../src/main/java/com/chama/backend/modules/auth/service/AuthService.java)). | Em concorrência real no PostgreSQL (`READ COMMITTED`), um invasor com token vazado poderia clonar sessões sem disparar a detecção de reuso (OWASP API2). |
| **ALTA** | **Ausência de validação do emissor (`iss`) no `JwtDecoder`:** `JwtTokenService` gravava `iss`, mas `SecurityConfig.jwtDecoder()` validava apenas assinatura e expiração. | Configurado `JwtValidators.createDefaultWithIssuer(properties.jwtIssuer())` ([`SecurityConfig.java`](../src/main/java/com/chama/backend/core/security/SecurityConfig.java)). | Impede que tokens emitidos por outro serviço/ambiente que porventura compartilhe segredo ou algoritmo sejam aceitos pela API. |
| **ALTA** | **Crash `500` com senhas UTF-8 multi-byte > 72 bytes:** Spring Security 7 lança `IllegalArgumentException` no `BCrypt` quando a senha ultrapassa 72 bytes UTF-8, mas `@Size(max = 72)` conta apenas caracteres UTF-16 (acentos/emojis ocupam 2–4 bytes). | Criada anotação [`@MaxUtf8Bytes(72)`](../src/main/java/com/chama/backend/core/validation/MaxUtf8Bytes.java) aplicada em `RegisterRequest` e `CreateUserRequest`, e guarda constante em `AuthService.login()` retornando `401` após comparação dummy. | Usuários brasileiros com senhas longas acentuadas recebiam `500 INTERNAL_ERROR` em vez de validação clara (`422`) ou credencial inválida (`401`). |
| **ALTA** | **Erros HTTP padrão do cliente viravam `500`:** `GlobalExceptionHandler` caía no fallback `Exception.class` para rotas inexistentes (`404`), método inválido (`405`), `Content-Type` inválido (`415`) e parâmetros ausentes (`400`). | Adicionados handlers dedicados em [`GlobalExceptionHandler.java`](../src/main/java/com/chama/backend/core/exception/GlobalExceptionHandler.java) para `404`, `405`, `415`, `400`, `422` (`ConstraintViolationException` + `globalErrors`), com log de origem sanitizado (sem `ex.getMessage()`). | Evita falsos alarmes de `500` na monitoração e mantém o contrato RFC 7807 consistente em todas as respostas. |
| **MÉDIA** | **Bug de fuso horário e minimização LGPD na verificação de menor de idade:** `LocalDate.now(ZoneOffset.UTC)` tratava jovens de 17 anos como maiores de 18 entre 21h e 23h59 BRT; adultos que enviassem `guardian_consent: true` gravavam timestamp desnecessário. | `AuthService.resolveGuardianConsent()` agora deriva a data de `now` no fuso oficial `America/Sao_Paulo` e grava `null` para adultos (>= 18). | Garante conformidade estrita com o **Art. 14 da LGPD** (proteção a menores no fuso brasileiro) e com o princípio da minimização de dados. |
| **MÉDIA** | **Logs sem `request_id` e sem auditoria de falhas de login:** `RequestIdFilter` populava o MDC, mas `application.properties` não configurava o padrão de correlação nos logs; falhas de login e 429 não eram registrados. | Adicionado `logging.pattern.correlation=[%X{request_id:-no_req}] ` em [`application.properties`](../src/main/resources/application.properties) e logs `WARN` sem PII em `AuthService` e `AuthRateLimitFilter`. | Atende às Specs 01 e 04: permite rastrear tentativas de força bruta e correlacionar incidentes sem jamais logar senhas, e-mails ou tokens. |

### 3.2 Segurança e Integridade do Módulo de Eventos (`/api/v1/events`)

| Severidade | Falha Encontrada | Correção Aplicada | Por que era perigosa |
| :--- | :--- | :--- | :--- |
| **ALTA** | **Papel (RBAC) não revalidado no banco dentro dos serviços:** `EventService.createEvent()`, `publishEvent()` e `EventRegistrationService.register()` confiavam apenas na claim `role` do JWT (válida por até 15 min). | Validação explícita do papel atual no banco (`PARTNER`/`ADMIN` em criação/publicação e `STUDENT` em inscrição), lançando `403 FORBIDDEN` via `AppException.forbidden` ([`EventService.java`](../src/main/java/com/chama/backend/modules/event/service/EventService.java), [`EventRegistrationService.java`](../src/main/java/com/chama/backend/modules/event/service/EventRegistrationService.java)). | Se um parceiro fosse rebaixado para estudante, ainda conseguiria criar ou publicar eventos até o JWT expirar — violando a Spec 06. |
| **ALTA** | **`registration_closes_at` sem validação:** permitia prazo no passado ou posterior ao início/fim do evento, deixando estudantes se inscreverem em eventos já encerrados. | Validação em `EventService.validateDateRange()`, defesa em profundidade em `Event.getRegistrationDeadline()`/`EventRegistrationService` e `CHECK` no banco na migração [`V5`](../src/main/resources/db/migration/V5__security_and_integrity_hardening.sql). | Evita inconsistência de negócio e inscrições em eventos já iniciados/finalizados. |
| **ALTA** | **`online_url` aceitava esquemas perigosos e alvos internos:** apenas `@Size(max = 500)` era verificado, aceitando `javascript:alert(1)`, `file:///etc/passwd` ou `http://169.254.169.254/...`. | Criada validação [`@SafeHttpUrl`](../src/main/java/com/chama/backend/core/validation/SafeHttpUrl.java) exigindo `http`/`https`, host público válido, sem credenciais embutidas e bloqueando `localhost`/faixas privadas/link-local. | Como o CHAMA atende jovens/menores, links maliciosos causam **Stored XSS/phishing** no frontend e **SSRF** caso previews de URL sejam adicionados no futuro. |
| **ALTA** | **Log Injection (CWE-117):** `EventService.createEvent()` registrava `request.title()` cru nos logs. | Removido o texto livre do log, registrando apenas `organizer_id`, `category` e `modality`. | Impede falsificação de linhas de log com quebras de linha (`\r\n`) em agregadores/SIEMs. |
| **MÉDIA** | **Descrição sem limite máximo, UF aceitando siglas inexistentes (`XX`), `city` sem normalização e `catch` amplo de `DataIntegrityViolationException`:** | Adicionado `@Size(max = 10000)` em `description`, regex oficial das 27 UFs do IBGE em `CreateEventRequest`/`CreateUserRequest`, normalização em Title Case pt-BR em [`EventMapper.java`](../src/main/java/com/chama/backend/modules/event/mapper/EventMapper.java) (Spec 06) e filtro específico por SQLState `23505` em [`DatabaseConstraintUtils.java`](../src/main/java/com/chama/backend/core/exception/DatabaseConstraintUtils.java). | Evita DoS por payloads gigantes (OWASP API4), padroniza buscas por cidade sem tabela auxiliar e impede que erros reais de integridade sejam mascarados como `409`. |
| **BAIXA** | **`UUID.fromString(jwt.getSubject())` sem guarda, testes com data fixa `2027-03-10` e `HealthController` retornando `Map`:** | Criado [`JwtSubjectExtractor.java`](../src/main/java/com/chama/backend/core/security/JwtSubjectExtractor.java) (`401 INVALID_TOKEN` em vez de `500`), datas relativas `Instant.now().plus(30, DAYS)` nos testes, limpeza `@AfterEach` e DTOs `record` + log seguro no [`HealthController.java`](../src/main/java/com/chama/backend/modules/health/controller/HealthController.java). | Elimina testes "bomba-relógio" que quebrariam em março/2027, garante isolamento total entre suites e cumpre a Spec 05. |

### 3.3 Banco de Dados, Docker, MCP e Esteira DevSecOps/CI

| Severidade | Falha Encontrada | Correção Aplicada | Por que era perigosa |
| :--- | :--- | :--- | :--- |
| **CRÍTICA** | **SQL Injection nos scripts de provisionamento PostgreSQL:** `setup-postgres-security.sh` e `setup-fedora.sh` interpolavam senhas diretamente dentro de strings SQL executadas como superuser. | Senhas agora trafegam exclusivamente por variáveis parametrizadas do `psql` (`-v db_password=...` + `set_config` / `current_setting` + `format('%L')`) em [`setup-postgres-security.sh`](../scripts/setup-postgres-security.sh) e [`setup-fedora.sh`](../scripts/setup-fedora.sh). | Uma senha forte contendo apóstrofo (`'`) ou `$$` quebraria o script ou permitiria injeção de SQL privilegiado. |
| **CRÍTICA** | **Incompatibilidade de porta do MCP (`5432` vs `5433`) e janela TOCTOU no `.env.mcp`:** ao rodar `--docker chama-postgres`, o script gravava `.env.mcp` com `DB_PORT=5432` (Postgres nativo) em vez da porta publicada (`5433`) e criava o arquivo antes do `chmod 600`. | `setup-postgres-security.sh` agora detecta automaticamente a porta publicada via `docker port`, grava `.env.mcp` dentro de `(umask 077; ...)`, revoga privilégios de `PUBLIC` nas tabelas sensíveis e aplica `ALTER DEFAULT PRIVILEGES FOR ROLE`. | Garante que o servidor MCP `chama-postgres-readonly` conecte exatamente na instância provisionada, sem janela de leitura indevida do arquivo de credenciais. |
| **CRÍTICA** | **Armadilhas no CI (`.github/workflows/ci.yml`):** `gitleaks-action@v2` em PR precisava de `pull-requests: read`; Trivy `fs` com scanner `secret` poderia falhar em arquivos `.example` (Trivy ignora `.gitleaks.toml`); imagem Docker construída não era escaneada. | Adicionado `pull-requests: read`, etapa `shellcheck scripts/*.sh`, Trivy `fs` (`vuln,misconfig`), Trivy `image` na imagem `chama-backend:ci-check` e sincronização das regras de arquivos sensíveis ([`ci.yml`](../.github/workflows/ci.yml), [`.gitleaks.toml`](../.gitleaks.toml)). | Garante CI verde e confiável em todo Pull Request com cobertura real de SCA, IaC, Secrets, ShellCheck e vulnerabilidades da imagem final. |
| **ALTA** | **`scripts/mcp-postgres.sh` não verificava permissões `600`/`400`**, **`devsecops-check.sh` varria working tree em vez do staging (`--cached`)** e continha fragmento de senha no regex. | Adicionada verificação *fail-closed* com `stat -c '%a'` em [`mcp-postgres.sh`](../scripts/mcp-postgres.sh); `devsecops-check.sh --quick` agora usa `git grep --cached` (e `gitleaks protect --staged` quando disponível) sem nenhum fragmento de senha no código. | Cumpre o contrato *fail-closed* documentado e impede que um segredo em `git add` passe pelo hook `pre-commit`. |
| **MÉDIA** | **Hardening de Container (`Dockerfile` e `docker-compose.yml`):** JAR pertencia ao próprio usuário runtime `chama` (permitindo sobrescrita em caso de RCE) e portas ficavam expostas em `0.0.0.0`. | `Dockerfile` agora define `--chown=root:chama` + `chmod 440 /app/app.jar`; `docker-compose.yml` vincula portas apenas em `127.0.0.1`, usa `security_opt: [no-new-privileges:true]` e `cap_drop: [ALL]`, e avalia `$$POSTGRES_USER`/`$$POSTGRES_DB` dentro do container. | Reduz superfície de ataque local e em caso de comprometimento do processo Java dentro do container. |

---

## 4. Segunda Auditoria Completa (V6–V9) — Correções de Segurança, LGPD, Infraestrutura e Documentação

Na auditoria completa pós-expansão (`company`, `contact`, `content`, `quiz` e `V9`), foram aplicadas as seguintes correções adicionais:

| Prioridade | Correção Aplicada | Arquivos Principais |
| :--- | :--- | :--- |
| **CRÍTICA** | `POST /api/v1/users` restrito exclusivamente a `ADMIN` (elimina bypass do Art. 14 da LGPD e auto-cadastro `PARTNER` sem moderação). | `SecurityConfig`, `UserController`, `UserService` |
| **CRÍTICA** | `@SafeHttpUrl` corrigido contra falso positivo em domínios `fc*`/`fd*` e bypass SSRF via IPv4-mapped IPv6 (`::ffff:127.0.0.1`), CGNAT e notações IPv4 ofuscadas. | `SafeHttpUrlValidator` |
| **ALTA** | Moderação corporativa unificada em `EventService.publishEvent()` (`403 COMPANY_NOT_APPROVED` para empresas `PENDING_REVIEW`/`SUSPENDED`) + cancelamento em lote de inscrições confirmadas ao cancelar evento. | `EventService`, `EventRegistrationRepository` |
| **ALTA** | Anonimização LGPD Art. 18 completa: `StudentProfile.anonymize()` agora anonimiza `birth_date` (data sentinela) e `guardian_consent_at`; `User.anonymizeAndDeactivate()` inutiliza `password_hash`; `DELETE /users/me` anonimiza `PartnerCompany` e arquiva oportunidades quando aplicável. | `StudentProfile`, `User`, `UserProfileService` |
| **ALTA** | `DatabaseConstraintUtils` exige correspondência com `expectedConstraintName` mesmo em `SQLState 23505`; `QuizService.submitAttempt()` usa lock pessimista `findActiveByIdForUpdate` (elimina TOCTOU anti-XP-farming); `EventRegistrationService.canManage()` exige `UserRole.PARTNER` para organizador. | `DatabaseConstraintUtils`, `QuizService`, `UserRepository`, `EventRegistrationService` |
| **ALTA** | `scripts/setup-postgres-security.sh` atualizado para V1–V9 removendo PII (`email`, `full_name`, `bio`) do MCP, eliminando senhas em CLI (`psql -v`), devolvendo `chown` do `.env.mcp`; `docker-compose.yml` separa superuser de `chama_app` (`NOSUPERUSER`) e adiciona `read_only`. | `scripts/setup-postgres-security.sh`, `scripts/postgres-init-app-role.sh`, `docker-compose.yml`, `application.properties` |
| **MÉDIA** | Exportação portátil LGPD (`GET /api/v1/users/me/export`), rotina agendada de expurgo de `refresh_tokens`, validação de `terms_version` vigente, correção de duplo `INNER JOIN` e `expiresAt` em `PartnerOpportunityService`, escape de wildcards `LIKE`, comentários PT-BR em 100% dos arquivos e sincronização da documentação/diagramas/rollbacks. | `UserProfileService`, `RefreshTokenCleanupJob`, `PartnerOpportunityService`, `PartnerCompanyService`, `docs/*` |

### 4.1 Hardening de Deploy em Produção (Railway × Vercel, Docker Alpine e CORS)

Para a publicação oficial em **`https://projeto-chama.up.railway.app`** integrada ao front-end **`https://projeto-chama.vercel.app`**, foram aplicadas e validadas as seguintes melhorias:
- **Externalização de ambiente e proxy reverso HTTPS (`61e4bb9`):** suporte nativo às variáveis padrão `SPRING_DATASOURCE_*`, `FRONTEND_URL`, `SPRINGDOC_*` e `server.forward-headers-strategy=framework`, garantindo que o OpenAPI `/v3/api-docs` e o Swagger UI exponham a URL `https://projeto-chama.up.railway.app` corretamente atrás do proxy TLS do Railway.
- **Container multi-stage Alpine com baixa pegada de RAM (`16667e8`):** migração do `Dockerfile` para `eclipse-temurin:25-jdk-alpine` → `eclipse-temurin:25-jre-alpine`, usuário numérico `10001:10001`, `ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"` (validado em 272 MiB sob limite de 512 MiB), healthcheck nativo com `wget` e ampliação do `.dockerignore`.
- **Fechamento de CORS e bloqueio de wildcard (`6d83c56`):** atualização dos defaults para `https://projeto-chama.vercel.app`, normalização de barras finais em `AppSecurityProperties.normalizedCorsAllowedOrigins()`, reforço de `isCorsExplicitOriginsOnly()` para rejeitar qualquer origem contendo `*` (ex.: `*` ou `https://*.vercel.app`) e validação ao vivo via `curl` nos 6 métodos (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`) com bloqueio `403` de origens externas.
- **Zero CVEs `HIGH`/`CRITICAL` na imagem final (`88bb664`):** adição de `apk upgrade --no-cache` no estágio `runtime` do `Dockerfile` para corrigir 9 alertas `HIGH` do Trivy em pacotes base do Alpine (`busybox` e `openssl`), deixando o CI `CI & DevSecOps` 100% verde.

---

## 5. Backlog Técnico de Próxima Fase

1. **Rotação Progressiva de Chaves Criptográficas:** evoluir `SensitiveDataCryptoService` e `JwtDecoder` para suportar múltiplas versões de chave (`v1`/`v2` e `kid`) com re-cifragem sem downtime.
2. **Escalabilidade sob Alta Carga:** mover `passwordEncoder.encode()/matches()` para fora de `@Transactional` e migrar `AuthRateLimitFilter` para Redis/Bucket4j em deploy multi-réplica.
3. **Verificação de E-mail e Retenção de `contact_messages`:** implementar envio transacional para `email_verified_at` e política automática de expurgo de mensagens de contato arquivadas.
