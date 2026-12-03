#!/usr/bin/env bash
# ==============================================================================
# Provisionamento seguro de roles e permissões PostgreSQL (CHAMA Backend)
# - Cria/atualiza a role da aplicação sem privilégios de superuser (menor privilégio)
# - Cria/atualiza a role dedicada de MCP ("chama_mcp_readonly") com:
#     * default_transaction_read_only = on
#     * statement_timeout = 5s (anti-DoS)
#     * Column-Level Security (V1..V9): bloqueia password_hash, refresh_tokens,
#       PII de estudantes/menores (full_name, email, bio, birth_date, neighborhood),
#       PII de contact_messages e campos cifrados/hash de partner_companies.
# - Injeta senhas exclusivamente via stdin com dollar-quote aleatório (nunca via
#   argumentos CLI '-v', evitando exposição em ps aux / /proc/<pid>/cmdline).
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
DB_USERNAME="${DB_USERNAME:-chama_app}"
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

# Tags aleatórias de dollar-quoting garantem passagem segura via stdin sem expor senhas em 'ps aux'
APP_TAG="ap_$(openssl rand -hex 8)"
MCP_TAG="mp_$(openssl rand -hex 8)"

SQL_PAYLOAD="$(cat <<SQL
-- Carrega senhas em configuração da sessão via stdin sem expor argumentos em /proc/<pid>/cmdline
SELECT 'ok' AS app_pass_loaded FROM (SELECT set_config('chama.app_password', \$${APP_TAG}\$${DB_PASSWORD}\$${APP_TAG}\$, false)) AS _a;
SELECT 'ok' AS mcp_pass_loaded FROM (SELECT set_config('chama.mcp_password', \$${MCP_TAG}\$${MCP_DB_PASSWORD}\$${MCP_TAG}\$, false)) AS _m;

-- 1. Role da aplicação (menor privilégio: sem SUPERUSER em modo nativo; preserva superuser se for a própria sessão)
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

-- 4. Permissões mínimas da role MCP (revoga tudo primeiro e libera apenas colunas não-PII/não-sensíveis)
REVOKE ALL ON DATABASE "${DB_NAME}" FROM "${MCP_DB_USER}";
REVOKE ALL ON SCHEMA public FROM "${MCP_DB_USER}";
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM "${MCP_DB_USER}";

GRANT CONNECT ON DATABASE "${DB_NAME}" TO "${MCP_DB_USER}";
GRANT USAGE ON SCHEMA public TO "${MCP_DB_USER}";

-- 5. Column-Level Security (LGPD Art. 14 / OWASP / Spec 04 & 07): cobre todas as tabelas V1..V9
DO \$\$
DECLARE
  v_table text;
BEGIN
  -- Revoga acesso de PUBLIC em todas as tabelas existentes no schema public
  FOR v_table IN
    SELECT tablename FROM pg_catalog.pg_tables WHERE schemaname = 'public'
  LOOP
    EXECUTE format('REVOKE ALL ON TABLE public.%I FROM PUBLIC', v_table);
  END LOOP;

  -- V1/V4/V6/V9 users: bloqueia password_hash e PII direto (full_name, email, bio, avatar_url)
  IF to_regclass('public.users') IS NOT NULL THEN
    EXECUTE format('REVOKE ALL ON TABLE public.users FROM %I', '${MCP_DB_USER}');
    EXECUTE format(
      'GRANT SELECT (id, city, state_uf, role, is_repo_collaborator, xp_total, email_verified_at, is_active, created_at, updated_at, deleted_at) ON TABLE public.users TO %I',
      '${MCP_DB_USER}'
    );
  END IF;

  -- V1 student_profiles: bloqueia PII de menores (full_name, birth_date, neighborhood, guardian_consent_at)
  IF to_regclass('public.student_profiles') IS NOT NULL THEN
    EXECUTE format('REVOKE ALL ON TABLE public.student_profiles FROM %I', '${MCP_DB_USER}');
    EXECUTE format(
      'GRANT SELECT (id, user_id, city, created_at, updated_at) ON TABLE public.student_profiles TO %I',
      '${MCP_DB_USER}'
    );
  END IF;

  -- V1 refresh_tokens: BLOQUEIO TOTAL (nunca expor hashes de sessão)
  IF to_regclass('public.refresh_tokens') IS NOT NULL THEN
    EXECUTE format('REVOKE ALL ON TABLE public.refresh_tokens FROM %I', '${MCP_DB_USER}');
  END IF;

  -- V6 contact_messages: bloqueia PII (full_name, contact, message) — apenas metadados agregáveis
  IF to_regclass('public.contact_messages') IS NOT NULL THEN
    EXECUTE format('REVOKE ALL ON TABLE public.contact_messages FROM %I', '${MCP_DB_USER}');
    EXECUTE format(
      'GRANT SELECT (id, subject, status, privacy_accepted, created_at, updated_at) ON TABLE public.contact_messages TO %I',
      '${MCP_DB_USER}'
    );
  END IF;

  -- V8 partner_companies: bloqueia cnpj_encrypted, cnpj_hash e corporate_email_encrypted
  IF to_regclass('public.partner_companies') IS NOT NULL THEN
    EXECUTE format('REVOKE ALL ON TABLE public.partner_companies FROM %I', '${MCP_DB_USER}');
    EXECUTE format(
      'GRANT SELECT (id, owner_user_id, company_name, slug, industry, city, state_uf, verification_status, verified_at, created_at, updated_at, deleted_at) ON TABLE public.partner_companies TO %I',
      '${MCP_DB_USER}'
    );
  END IF;

  -- V2/V3/V6/V7/V8/V9 tabelas operacionais/públicas sem PII direto: somente leitura
  FOREACH v_table IN ARRAY ARRAY[
    'events',
    'event_registrations',
    'quizzes',
    'quiz_tracks',
    'quiz_questions',
    'quiz_options',
    'quiz_attempts',
    'stories',
    'partners',
    'support_resources',
    'faq_items',
    'legal_documents',
    'partner_opportunities',
    'repository_collaborators',
    'flyway_schema_history'
  ]
  LOOP
    IF to_regclass('public.' || v_table) IS NOT NULL THEN
      EXECUTE format('GRANT SELECT ON TABLE public.%I TO %I', v_table, '${MCP_DB_USER}');
    END IF;
  END LOOP;
END
\$\$;
SQL
)"

if [[ "${MODE}" == "docker" ]]; then
  echo "[PostgreSQL Security] Aplicando roles e Column-Level Security no container '${DOCKER_CONTAINER}' (banco '${DB_NAME}', porta host ${MCP_TARGET_PORT})..."
  printf '%s\n' "${SQL_PAYLOAD}" | docker exec -i "${DOCKER_CONTAINER}" \
    psql -v ON_ERROR_STOP=1 \
      -U "${POSTGRES_SUPERUSER:-postgres}" \
      -d "${DB_NAME}"
else
  echo "[PostgreSQL Security] Aplicando roles e Column-Level Security no PostgreSQL nativo (banco '${DB_NAME}', porta ${MCP_TARGET_PORT})..."
  if [[ "${EUID}" -eq 0 ]]; then
    printf '%s\n' "${SQL_PAYLOAD}" | runuser -u postgres -- \
      psql -v ON_ERROR_STOP=1 \
        -d "${DB_NAME}"
  else
    printf '%s\n' "${SQL_PAYLOAD}" | sudo -u postgres \
      psql -v ON_ERROR_STOP=1 \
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

# Se rodado com sudo, devolve a propriedade de .env.mcp ao usuário invocador para o wrapper MCP funcionar
if [[ "${EUID}" -eq 0 && -n "${SUDO_USER:-}" ]]; then
  chown "${SUDO_USER}:${SUDO_USER}" "${ENV_MCP_FILE}"
fi

echo "[PostgreSQL Security] Concluído! Role app='${DB_USERNAME}' e role MCP read-only='${MCP_DB_USER}' configuradas."
echo "[PostgreSQL Security] Credencial MCP gravada com chmod 600 em .env.mcp (alvo: ${DB_HOST}:${MCP_TARGET_PORT}/${DB_NAME})."
