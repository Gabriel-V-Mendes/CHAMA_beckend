#!/usr/bin/env bash
# ==============================================================================
# Verificação Local DevSecOps (Shift-Left) — CHAMA Backend
# Execute antes de commitar ou abrir Pull Request:
#   ./scripts/devsecops-check.sh           # Checagem completa (segurança + compose + testes)
#   ./scripts/devsecops-check.sh --quick   # Apenas checagens de segurança/segredos (usado no pre-commit)
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
QUICK_MODE=false

if [[ "${1:-}" == "--quick" ]]; then
  QUICK_MODE=true
fi

cd "${REPO_ROOT}"

echo "[DevSecOps 1/4] Verificando arquivos sensíveis rastreados ou staged no Git..."
SENSITIVE_FILES="$(
  { git ls-files; git diff --cached --name-only; } \
    | sort -u \
    | grep -E '(^|/)(\.env(\..+)?|settings(\.local)?\.json|.*\.pem|.*\.key|.*\.p12|.*\.jks)$' \
    | grep -Ev '(^|/)\.env(\.mcp)?\.example$' || true
)"
if [[ -n "${SENSITIVE_FILES}" ]]; then
  echo "BLOQUEADO: arquivo(s) sensível(is) detectado(s) no Git:" >&2
  printf '  - %s\n' "${SENSITIVE_FILES}" >&2
  echo "Remova do staging com: git reset HEAD <arquivo>" >&2
  exit 1
fi
echo "  OK — Nenhum arquivo sensível (.env, .env.mcp, chaves privadas) no Git."

echo "[DevSecOps 2/4] Verificando padrões de segredos ou senhas hardcoded..."
GREP_SCOPE=()
if [[ "${QUICK_MODE}" == true ]]; then
  # No hook pre-commit, varre exatamente o conteúdo staged (index) que será gravado no commit.
  GREP_SCOPE=(--cached)
fi

# shellcheck disable=SC2016
SECRET_HITS="$(
  git grep "${GREP_SCOPE[@]}" -nI -E '(BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY|ghp_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16}|postgresql://[^:]+:[^${@]+@)' \
    -- ':!.env' ':!.env.mcp' ':!*.example' ':!scripts/devsecops-check.sh' ':!docs/07-guia-antigravity.md' || true
)"
if [[ -n "${SECRET_HITS}" ]]; then
  echo "BLOQUEADO: possível credencial/segredo hardcoded encontrado:" >&2
  printf '%s\n' "${SECRET_HITS}" >&2
  exit 1
fi

if command -v gitleaks >/dev/null 2>&1; then
  if [[ "${QUICK_MODE}" == true ]]; then
    gitleaks protect --staged --redact --no-banner
  else
    gitleaks detect --source . --redact --no-banner
  fi
else
  echo "  AVISO — gitleaks não instalado neste ambiente; secret scanning avançado ignorado localmente (ativo no CI)."
fi
if command -v shellcheck >/dev/null 2>&1; then
  shellcheck scripts/*.sh
  echo "  OK — Scripts shell validados com ShellCheck."
fi
echo "  OK — Nenhum segredo hardcoded detectado."

if [[ "${QUICK_MODE}" == true ]]; then
  echo "[DevSecOps] Checagem rápida (--quick) concluída com sucesso."
  exit 0
fi

echo "[DevSecOps 3/4] Validando configuração do Docker Compose..."
if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
  docker compose config -q
  echo "  OK — docker-compose.yml válido."
else
  echo "  AVISO — Docker Compose não instalado neste ambiente; validação de compose ignorada."
fi

echo "[DevSecOps 4/4] Executando suíte completa de testes e empacotamento (JUnit 5 + Flyway + JPA + Security)..."
./mvnw verify -B
echo "[DevSecOps] Todas as verificações passaram!"
