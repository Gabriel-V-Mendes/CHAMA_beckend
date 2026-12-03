#!/usr/bin/env bash
# Script idempotente para instalar e configurar JDK 25, Maven e PostgreSQL no Fedora.
set -euo pipefail

if [[ "${EUID}" -ne 0 ]]; then
  echo "Erro: execute este script como root (ex.: sudo ./scripts/setup-fedora.sh)." >&2
  exit 1
fi

CHAMA_DB_NAME="${CHAMA_DB_NAME:-chama}"
CHAMA_DB_USER="${CHAMA_DB_USER:-chama_app}"
CHAMA_DB_PASSWORD="${CHAMA_DB_PASSWORD:-chama_dev_local_2026}"

if [[ ! "${CHAMA_DB_NAME}" =~ ^[A-Za-z0-9_]+$ ]] || [[ ! "${CHAMA_DB_USER}" =~ ^[A-Za-z0-9_]+$ ]]; then
  echo "Erro: CHAMA_DB_NAME e CHAMA_DB_USER devem conter apenas letras, números e underscore." >&2
  exit 1
fi

echo "[1/5] Instalando pacotes Java 25 (JDK), Maven e PostgreSQL..."
dnf install -y java-25-openjdk-devel maven postgresql postgresql-server postgresql-contrib

echo "[2/5] Inicializando cluster PostgreSQL (se ainda não inicializado)..."
if [ ! -f /var/lib/pgsql/data/PG_VERSION ]; then
  postgresql-setup --initdb
fi

echo "[3/5] Configurando autenticação scram-sha-256 para conexões locais TCP..."
PG_HBA="/var/lib/pgsql/data/pg_hba.conf"
if [ -f "$PG_HBA" ]; then
  if [ ! -f "${PG_HBA}.bak" ]; then
    cp "$PG_HBA" "${PG_HBA}.bak"
  fi
  sed -i -E 's/(127\.0\.0\.1\/32[[:space:]]+)ident/\1scram-sha-256/g' "$PG_HBA"
  sed -i -E 's/(::1\/128[[:space:]]+)ident/\1scram-sha-256/g' "$PG_HBA"
fi

echo "[4/5] Habilitando e iniciando o serviço PostgreSQL..."
systemctl enable --now postgresql
systemctl reload postgresql

echo "[5/5] Criando usuário e banco de dados de desenvolvimento '${CHAMA_DB_NAME}'..."
# Usa dollar-quoting com tag aleatória via stdin para evitar expor a senha em argumentos CLI (ps aux).
PASS_TAG="sf_$(openssl rand -hex 8)"
runuser -u postgres -- psql -v ON_ERROR_STOP=1 <<SQL
SELECT 'ok' AS pass_loaded FROM (SELECT set_config('chama.setup_password', \$${PASS_TAG}\$${CHAMA_DB_PASSWORD}\$${PASS_TAG}\$, false)) AS _p;

DO \$\$
DECLARE
  v_pass text := current_setting('chama.setup_password');
BEGIN
  IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = '${CHAMA_DB_USER}') THEN
    EXECUTE format('CREATE ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', '${CHAMA_DB_USER}', v_pass);
  ELSE
    EXECUTE format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', '${CHAMA_DB_USER}', v_pass);
  END IF;
END
\$\$;

SELECT format('CREATE DATABASE %I OWNER %I', '${CHAMA_DB_NAME}', '${CHAMA_DB_USER}')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '${CHAMA_DB_NAME}')\gexec

GRANT ALL PRIVILEGES ON DATABASE "${CHAMA_DB_NAME}" TO "${CHAMA_DB_USER}";
SQL

echo "Setup concluído! Java, Maven e PostgreSQL configurados com sucesso."
