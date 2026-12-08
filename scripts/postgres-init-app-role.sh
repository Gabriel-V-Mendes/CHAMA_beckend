#!/usr/bin/env bash
# ==============================================================================
# Inicialização automática da role da aplicação (NOSUPERUSER) no PostgreSQL Docker
# - Executado automaticamente pelo entrypoint oficial do PostgreSQL apenas na
#   criação inicial do volume de dados (/docker-entrypoint-initdb.d/).
# - Garante princípio do menor privilégio: o container 'app' conecta com
#   DB_USERNAME (NOSUPERUSER) e não com o superuser POSTGRES_USER.
# ==============================================================================
set -euo pipefail

APP_DB_USER="${DB_USERNAME:-chama_app}"
APP_DB_PASSWORD="${DB_PASSWORD:?Defina DB_PASSWORD para inicializar a role da aplicação.}"
APP_DB_NAME="${POSTGRES_DB:-postgres}"

if [[ ! "${APP_DB_USER}" =~ ^[A-Za-z0-9_]+$ ]] || [[ ! "${APP_DB_NAME}" =~ ^[A-Za-z0-9_]+$ ]]; then
  echo "Erro: DB_USERNAME e POSTGRES_DB devem conter apenas letras, números e underscore." >&2
  exit 1
fi

# Se a role da aplicação for igual ao superuser (compatibilidade), não recria.
if [[ "${APP_DB_USER}" == "${POSTGRES_USER}" ]]; then
  exit 0
fi

TAG="pw_$(od -An -tx1 -N8 /dev/urandom | tr -d ' \n')"

psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname "${APP_DB_NAME}" <<SQL
SELECT 'ok' AS app_pass_loaded FROM (SELECT set_config('chama.init_app_password', \$${TAG}\$${APP_DB_PASSWORD}\$${TAG}\$, false)) AS _p;

DO \$\$
DECLARE
  v_pass text := current_setting('chama.init_app_password');
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = '${APP_DB_USER}') THEN
    EXECUTE format('CREATE ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', '${APP_DB_USER}', v_pass);
  ELSE
    EXECUTE format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', '${APP_DB_USER}', v_pass);
  END IF;
END
\$\$;

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE "${APP_DB_NAME}" TO "${APP_DB_USER}";
GRANT USAGE, CREATE ON SCHEMA public TO "${APP_DB_USER}";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO "${APP_DB_USER}";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO "${APP_DB_USER}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${APP_DB_USER}" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO "${APP_DB_USER}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${APP_DB_USER}" IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO "${APP_DB_USER}";
SQL
