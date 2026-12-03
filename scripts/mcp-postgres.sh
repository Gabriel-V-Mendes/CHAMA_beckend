#!/usr/bin/env bash
# ==============================================================================
# Wrapper seguro para o servidor MCP PostgreSQL (@modelcontextprotocol/server-postgres)
# - Carrega DATABASE_READONLY_URL exclusivamente do arquivo .env.mcp local (gitignored)
# - Nunca grava nem exige senhas dentro de arquivos JSON versionados
# - Falha de forma segura (fail-closed) se .env.mcp estiver ausente ou aberto para outros usuários
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_MCP_FILE="${REPO_ROOT}/.env.mcp"

if [[ ! -f "${ENV_MCP_FILE}" ]]; then
  echo "Erro: arquivo .env.mcp não encontrado em ${ENV_MCP_FILE}. Copie .env.mcp.example ou execute ./scripts/setup-postgres-security.sh." >&2
  exit 1
fi

# Fail-closed: exige permissão restrita (600 ou 400) para impedir vazamento local de credenciais
FILE_PERMS="$(stat -c '%a' "${ENV_MCP_FILE}")"
if [[ "${FILE_PERMS}" != "600" && "${FILE_PERMS}" != "400" ]]; then
  echo "Erro: ${ENV_MCP_FILE} possui permissão insegura (${FILE_PERMS}). Execute: chmod 600 ${ENV_MCP_FILE}" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "${ENV_MCP_FILE}"
set +a

if [[ -z "${DATABASE_READONLY_URL:-}" ]]; then
  echo "Erro: variável DATABASE_READONLY_URL não definida em ${ENV_MCP_FILE}." >&2
  exit 1
fi

exec npx -y @modelcontextprotocol/server-postgres "${DATABASE_READONLY_URL}"
