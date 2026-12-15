# 05 — Como Desenvolver Nesse Ambiente

Guia prático para configurar sua máquina, rodar a aplicação localmente, executar testes e evoluir módulos e banco de dados.

| Ambiente | Base URL da API | Swagger UI | Healthcheck |
| :--- | :--- | :--- | :--- |
| **Local (`dev`)** | `http://localhost:8080` | `http://localhost:8080/swagger-ui/index.html` | `http://localhost:8080/health/ready` |
| **Produção (Railway)** | `https://projeto-chama.up.railway.app` | `https://projeto-chama.up.railway.app/swagger-ui/index.html` | `https://projeto-chama.up.railway.app/health/ready` |

---

## 1. Pré-requisitos

- **Java JDK 25** (com `javac` disponível; apenas o JRE não compila o projeto)
- **PostgreSQL 16+ ou 18** (nativo ou via Docker)
- **Maven:** opcional ter instalado globalmente, pois o repositório inclui o Maven Wrapper (`./mvnw` / `mvnw.cmd`)
- **Git** configurado com sua conta do GitHub

---

## 2. Setup Inicial por Sistema Operacional

### Opção A — Fedora / RHEL (Automatizado)
O projeto possui um script idempotente que instala `java-25-openjdk-devel`, `maven`, `postgresql-server`, configura `scram-sha-256` no `pg_hba.conf`, inicia o serviço e cria o banco `chama` com usuário `chama_app`:

```bash
sudo ./scripts/setup-fedora.sh
```

### Opção B — Ubuntu / Debian
```bash
# Instale JDK 25 (ou via SDKMAN) e PostgreSQL
sudo apt update && sudo apt install -y postgresql postgresql-contrib
curl -s "https://get.sdkman.io" | bash && source "$HOME/.sdkman/bin/sdkman-init.sh"
sdk install java 25-tem

# Crie usuário e banco locais
sudo -u postgres psql -c "CREATE ROLE chama_app WITH LOGIN PASSWORD 'chama_dev_local_2026';"
sudo -u postgres psql -c "CREATE DATABASE chama OWNER chama_app;"
```

### Opção C — macOS / Windows
- **macOS:** `brew install openjdk@25 postgresql@17` (ou SDKMAN para Java 25) e crie o role `chama_app` + database `chama`.
- **Windows:** instale o JDK 25 (Adoptium/Temurin) e PostgreSQL 16+ pelo instalador oficial ou `winget`, e crie o role `chama_app` + database `chama`. Use `.\mvnw.cmd` no PowerShell.

### Opção D — Ambiente Completo Reprodutível via Docker Compose (Recomendado para Colaboradores)
Qualquer colaborador (Linux, macOS ou Windows com Docker) pode subir o **PostgreSQL 17 persistente + Backend Spring Boot (Java 25)** sem precisar instalar JDK ou PostgreSQL na máquina:

```bash
# Subir banco PostgreSQL + API Spring Boot (compila a imagem na primeira vez)
docker compose up --build -d

# Acompanhar os logs da aplicação (incluindo migrações Flyway)
docker compose logs -f app

# Validar saúde da aplicação e conexão real com o PostgreSQL
curl http://localhost:8080/health/live
curl http://localhost:8080/health/ready

# Derrubar os containers (mantém os dados no volume chama_postgres_data)
docker compose down

# Derrubar e resetar completamente o banco de dados local
docker compose down -v
```

Se preferir rodar o Java localmente pela IDE/Maven e usar apenas o banco PostgreSQL no Docker:
```bash
docker compose up -d postgres
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

> **Conexão no DBeaver / pgAdmin / `psql`:** host `localhost`, porta `5432` (ou `DB_PORT` customizada), database `postgres`, usuário da aplicação `chama_app` (role `NOSUPERUSER` criada automaticamente na inicialização do container; superuser bootstrap `postgres`), senha padrão dev `chama_dev_local_2026` (ou os valores definidos no seu `.env`).
>
> **Conflito de portas no host?** Sobrescreva no comando sem alterar a comunicação interna entre os containers: `DB_PORT=5433 SERVER_PORT=8090 docker compose up --build -d`.

---

## 3. Configurando Variáveis de Ambiente e Rodando

1. Copie o arquivo de exemplo (o `.env` é ignorado pelo Git):
   ```bash
   cp .env.example .env
   ```
2. Para desenvolvimento local rápido, ative o perfil `dev` (que preenche defaults locais caso `DB_PASSWORD`, `JWT_SECRET`, `DATA_ENCRYPTION_KEY`, `DATA_HASH_PEPPER` ou `COLLABORATOR_BOOTSTRAP_TOKEN` não estejam no `.env`/shell):
   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```
   *(Ou carregando o `.env` no shell antes de rodar sem perfil extra.)*

3. Confirme que subiu corretamente:
   - Liveness: `curl http://localhost:8080/health/live`
   - Readiness (testa conexão real no PostgreSQL): `curl http://localhost:8080/health/ready`
   - Swagger UI / OpenAPI: `http://localhost:8080/swagger-ui/index.html` e `http://localhost:8080/v3/api-docs`

---

## 4. Executando os Testes

Os testes usam o perfil `test` (`application-test.properties`) com **H2 em memória no modo PostgreSQL** e **Flyway ativo**, então rodam de forma isolada mesmo sem PostgreSQL ligado:

```bash
./mvnw clean test
```

---

## 5. Como Evoluir o Projeto (Novos Módulos e Migrações)

### Criando um Novo Módulo (ex.: `mentorships`)
1. Consulte primeiro `docs/specs/` (Spec-First).
2. Crie o pacote `src/main/java/com/chama/backend/modules/<dominio>/` com:
   - `model/`, `repository/`, `dto/` (Java `record`), `service/`, `controller/` (e opcionalmente `mapper/`).
3. Adicione rotas públicas ou protegidas em `SecurityConfig.java` quando necessário (padrão seguro: tudo protegido por JWT salvo exceções explícitas).
4. Escreva testes unitários (`*ServiceTest.java`) e de integração (`*IntegrationTest.java`).

### Criando uma Nova Migração Flyway
1. Verifique o último número `V{N}` em `src/main/resources/db/migration/` (atualmente `V9`).
2. Crie `src/main/resources/db/migration/V10__descricao_curta.sql` usando SQL compatível com PostgreSQL (e H2 `MODE=PostgreSQL` para manter a suíte de testes verde).
3. Crie o script correspondente de reversão em `docs/db/rollback/U10__rollback_descricao_curta.sql`.
4. Atualize `docs/specs/03-modelo-dados.md` e `scripts/setup-postgres-security.sh` (caso novas tabelas precisem de *Column-Level Security*).

---

## 6. Solução Rápida de Problemas Comuns

| Sintoma | Causa Provável | Como Resolver |
| :--- | :--- | :--- |
| `Ident authentication failed for user "chama_app"` | `pg_hba.conf` do Linux está usando `ident` em `127.0.0.1/32` | Troque `ident` por `scram-sha-256` em `pg_hba.conf` e execute `sudo systemctl reload postgresql` (ou rode `sudo ./scripts/setup-fedora.sh`). |
| `javac: comando não encontrado` ou erro de release 25 | Apenas o JRE está instalado, sem JDK 25 | Instale `java-25-openjdk-devel` (Fedora) ou JDK 25 completo e confira `javac -version`. |
| Falha na subida por `AppSecurityProperties` | `JWT_SECRET`, `DATA_ENCRYPTION_KEY` ou `DATA_HASH_PEPPER` ausente, < 32 bytes úteis ou repetida entre si | Rode com `-Dspring-boot.run.profiles=dev` ou defina as 3 chaves distintas com ≥ 32 caracteres no `.env`. |
| Porta `8080` já está em uso | Outro serviço rodando na porta | Execute com `SERVER_PORT=8081 ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`. |
