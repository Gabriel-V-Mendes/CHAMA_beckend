#!/usr/bin/env bash
# ==============================================================================
# Provisionamento seguro de roles e permissões PostgreSQL (CHAMA Backend)
# - Cria/atualiza a role da aplicação sem privilégios de superuser (em modo nativo)
# - Cria/atualiza a role dedicada de MCP ("chama_mcp_readonly") com:
#     * default_transaction_read_only = on
#     * statement_timeout = 5s (anti-DoS)
#     * Column-Level Security: bloqueia password_hash, refresh_tokens e dados
#       sensíveis de menores (birth_date/neighborhood) no próprio PostgreSQL.
# - Passa senhas via variáveis parametrizadas do psql (-v / set_config) evitando SQL injection.
# - Em modo --docker, detecta automaticamente a porta publicada do container para o .env.mcp.
#
# Uso:
#   sudo ./scripts/setup-postgres-security.sh              # PostgreSQL nativo (localhost:5432)
#   ./scripts/setup-postgres-security.sh --docker          # Container Docker chama-postgres
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_FILE="${REPO_ROOT}/.env"
ENV_MCP_FILE="${REPO_ROOT}/.env.mcp"

MODE="native"
DOCKER_CONTAINER="${DOCKER_CONTAINER:-chama-postgres}"
if [[ "${1:-}" == "--docker" ]]; then
  MODE="docker"
  if [[ -n "${2:-}" ]]; then
    DOCKER_CONTAINER="$2"
  fi
fi

# Carrega chaves do .env local se existir (sem expor segredos em logs)
if [[ -f "${ENV_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a
fi

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-postgres}"
DB_USERNAME="${DB_USERNAME:-Mendes}"
DB_PASSWORD="${DB_PASSWORD:?Defina DB_PASSWORD no arquivo .env antes de executar este script.}"

MCP_DB_USER="${MCP_DB_USER:-chama_mcp_readonly}"
if [[ -f "${ENV_MCP_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_MCP_FILE}"
  set +a
fi

if [[ -z "${MCP_DB_PASSWORD:-}" ]]; then
  if [[ -n "${DATABASE_READONLY_URL:-}" ]]; then
    MCP_DB_PASSWORD="$(printf '%s' "${DATABASE_READONLY_URL}" | sed -nE 's|^postgres(ql)?://[^:]+:([^@]+)@.*|\2|p')"
  fi
  if [[ -z "${MCP_DB_PASSWORD:-}" ]]; then
    MCP_DB_PASSWORD="$(openssl rand -hex 24)"
  fi
fi

# Valida identificadores estritamente para prevenir SQL injection em nomes de banco/roles
if [[ ! "${DB_NAME}" =~ ^[A-Za-z0-9_]+$ ]] || [[ ! "${DB_USERNAME}" =~ ^[A-Za-z0-9_]+$ ]] || [[ ! "${MCP_DB_USER}" =~ ^[A-Za-z0-9_]+$ ]]; then
  echo "Erro: DB_NAME, DB_USERNAME e MCP_DB_USER devem conter apenas letras, números e underscore." >&2
  exit 1
fi

MCP_TARGET_PORT="${DB_PORT}"
if [[ "${MODE}" == "docker" ]]; then
  DETECTED_PORT="$(docker port "${DOCKER_CONTAINER}" 5432/tcp 2>/dev/null | head -n 1 | awk -F: '{print $NF}' || true)"
  if [[ "${DETECTED_PORT}" =~ ^[0-9]+$ ]]; then
    MCP_TARGET_PORT="${DETECTED_PORT}"
  fi
fi

SQL_PAYLOAD="$(cat <<SQL
-- Carrega senhas em configuração parametrizada sem imprimir o valor em stdout
SELECT 'ok' AS app_pass_loaded FROM (SELECT set_config('chama.app_password', :'db_password', false)) AS _a;
SELECT 'ok' AS mcp_pass_loaded FROM (SELECT set_config('chama.mcp_password', :'mcp_password', false)) AS _m;

-- 1. Role da aplicação (menor privilégio: sem SUPERUSER em modo nativo; preserva superuser se for bootstrap do container)
DO \$\$
DECLARE
  v_app_pass text := current_setting('chama.app_password');
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = '${DB_USERNAME}') THEN
    EXECUTE format('CREATE ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', '${DB_USERNAME}', v_app_pass);
  ELSIF current_user <> '${DB_USERNAME}' THEN
    EXECUTE format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', '${DB_USERNAME}', v_app_pass);
  ELSE
    EXECUTE format('ALTER ROLE %I WITH LOGIN PASSWORD %L', '${DB_USERNAME}', v_app_pass);
  END IF;
END
\$\$;

-- 2. Role dedicada ao MCP (somente leitura estrita + timeout anti-DoS)
DO \$\$
DECLARE
  v_mcp_pass text := current_setting('chama.mcp_password');
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = '${MCP_DB_USER}') THEN
    EXECUTE format('CREATE ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT PASSWORD %L', '${MCP_DB_USER}', v_mcp_pass);
  ELSE
    EXECUTE format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT PASSWORD %L', '${MCP_DB_USER}', v_mcp_pass);
  END IF;
END
\$\$;

ALTER ROLE "${MCP_DB_USER}" SET default_transaction_read_only = on;
ALTER ROLE "${MCP_DB_USER}" SET statement_timeout = '5000';

-- 3. Hardening do schema public (remove criação aberta para PUBLIC) e permissões da role da aplicação
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE "${DB_NAME}" TO "${DB_USERNAME}";
GRANT USAGE, CREATE ON SCHEMA public TO "${DB_USERNAME}";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO "${DB_USERNAME}";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO "${DB_USERNAME}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${DB_USERNAME}" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO "${DB_USERNAME}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${DB_USERNAME}" IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO "${DB_USERNAME}";

-- 4. Permissões mínimas da role MCP (revoga tudo primeiro e libera apenas o que é seguro)
REVOKE ALL ON DATABASE "${DB_NAME}" FROM "${MCP_DB_USER}";
REVOKE ALL ON SCHEMA public FROM "${MCP_DB_USER}";
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM "${MCP_DB_USER}";

GRANT CONNECT ON DATABASE "${DB_NAME}" TO "${MCP_DB_USER}";
GRANT USAGE ON SCHEMA public TO "${MCP_DB_USER}";

-- 5. Column-Level Security (LGPD / OWASP): aplica quando as tabelas já existem (pós-Flyway)
DO \$\$
BEGIN
  -- Tabela users: revoga PUBLIC e libera apenas colunas NÃO sensíveis (password_hash NUNCA acessível ao MCP)
  IF to_regclass('public.users') IS NOT NULL THEN
    EXECUTE 'REVOKE ALL ON TABLE public.users FROM PUBLIC';
    EXECUTE format('REVOKE ALL ON TABLE public.users FROM %I', '${MCP_DB_USER}');
    EXECUTE format(
      'GRANT SELECT (id, full_name, email, bio, city, state_uf, role, xp_total, email_verified_at, is_active, created_at, updated_at, deleted_at) ON TABLE public.users TO %I',
      '${MCP_DB_USER}'
    );
  END IF;

  -- Tabela student_profiles: revoga PUBLIC e oculta birth_date e neighborhood (proteção de menores - LGPD Art. 14)
  IF to_regclass('public.student_profiles') IS NOT NULL THEN
    EXECUTE 'REVOKE ALL ON TABLE public.student_profiles FROM PUBLIC';
    EXECUTE format('REVOKE ALL ON TABLE public.student_profiles FROM %I', '${MCP_DB_USER}');
    EXECUTE format(
      'GRANT SELECT (id, user_id, full_name, city, created_at, updated_at) ON TABLE public.student_profiles TO %I',
      '${MCP_DB_USER}'
    );
  END IF;

  -- Tabela refresh_tokens: BLOQUEIO TOTAL para PUBLIC e para o MCP (nunca expor hashes de sessão)
  IF to_regclass('public.refresh_tokens') IS NOT NULL THEN
    EXECUTE 'REVOKE ALL ON TABLE public.refresh_tokens FROM PUBLIC';
    EXECUTE format('REVOKE ALL ON TABLE public.refresh_tokens FROM %I', '${MCP_DB_USER}');
  END IF;

  -- Tabelas de eventos e histórico Flyway: somente leitura
  IF to_regclass('public.events') IS NOT NULL THEN
    EXECUTE format('GRANT SELECT ON TABLE public.events TO %I', '${MCP_DB_USER}');
  END IF;
  IF to_regclass('public.event_registrations') IS NOT NULL THEN
    EXECUTE format('GRANT SELECT ON TABLE public.event_registrations TO %I', '${MCP_DB_USER}');
  END IF;
  IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
    EXECUTE format('GRANT SELECT ON TABLE public.flyway_schema_history TO %I', '${MCP_DB_USER}');
  END IF;
END
\$\$;
SQL
)"

if [[ "${MODE}" == "docker" ]]; then
  echo "[PostgreSQL Security] Aplicando roles e Column-Level Security no container '${DOCKER_CONTAINER}' (banco '${DB_NAME}', porta host ${MCP_TARGET_PORT})..."
  printf '%s\n' "${SQL_PAYLOAD}" | docker exec -i "${DOCKER_CONTAINER}" \
    psql -v ON_ERROR_STOP=1 \
      -v "db_password=${DB_PASSWORD}" \
      -v "mcp_password=${MCP_DB_PASSWORD}" \
      -U "${POSTGRES_SUPERUSER:-${DB_USERNAME}}" \
      -d "${DB_NAME}"
else
  echo "[PostgreSQL Security] Aplicando roles e Column-Level Security no PostgreSQL nativo (banco '${DB_NAME}', porta ${MCP_TARGET_PORT})..."
  if [[ "${EUID}" -eq 0 ]]; then
    printf '%s\n' "${SQL_PAYLOAD}" | runuser -u postgres -- \
      psql -v ON_ERROR_STOP=1 \
        -v "db_password=${DB_PASSWORD}" \
        -v "mcp_password=${MCP_DB_PASSWORD}" \
        -d "${DB_NAME}"
  else
    printf '%s\n' "${SQL_PAYLOAD}" | sudo -u postgres \
      psql -v ON_ERROR_STOP=1 \
        -v "db_password=${DB_PASSWORD}" \
        -v "mcp_password=${MCP_DB_PASSWORD}" \
        -d "${DB_NAME}"
  fi
fi

# Grava .env.mcp atomicamente com umask 077 (sem janela TOCTOU de leitura por outros usuários)
(
  umask 077
  cat > "${ENV_MCP_FILE}" <<EOF
# Arquivo local de credenciais SOMENTE LEITURA para o servidor MCP (NUNCA COMMITAR)
MCP_DB_USER=${MCP_DB_USER}
MCP_DB_PASSWORD=${MCP_DB_PASSWORD}
DATABASE_READONLY_URL=postgresql://${MCP_DB_USER}:${MCP_DB_PASSWORD}@${DB_HOST}:${MCP_TARGET_PORT}/${DB_NAME}
EOF
)
chmod 600 "${ENV_MCP_FILE}"

echo "[PostgreSQL Security] Concluído! Role app='${DB_USERNAME}' e role MCP read-only='${MCP_DB_USER}' configuradas."
echo "[PostgreSQL Security] Credencial MCP gravada com chmod 600 em .env.mcp (alvo: ${DB_HOST}:${MCP_TARGET_PORT}/${DB_NAME})."
