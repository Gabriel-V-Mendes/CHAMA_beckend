#!/usr/bin/env bash
# Instala o hook pre-commit local de DevSecOps para barrar vazamento de segredos antes do commit.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
HOOK_FILE="$(git -C "${REPO_ROOT}" rev-parse --git-path hooks/pre-commit)"

mkdir -p "$(dirname "${HOOK_FILE}")"

cat > "${HOOK_FILE}" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
REPO_ROOT="$(git rev-parse --show-toplevel)"
"${REPO_ROOT}/scripts/devsecops-check.sh" --quick
EOF

chmod +x "${HOOK_FILE}"
echo "Hook pre-commit DevSecOps instalado em ${HOOK_FILE}."
