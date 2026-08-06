#!/usr/bin/env bash
# =============================================================================
# Install GitHub Spec Kit (Spec-Driven Development) into this project.
#
# Renders the same artifacts `specify init --integration codex` would produce,
# but without requiring Python/uv:
#   - .agents/skills/speckit-<name>/SKILL.md   -> skills loadable by the agent
#   - .specify/templates/                       -> core command + artifact templates
#   - .specify/scripts/                         -> prerequisite-check helper scripts
#
# Usage:  bash tools/install-spec-kit.sh
# =============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BASE="https://raw.githubusercontent.com/github/spec-kit/main"

AGENTS_DIR="$ROOT/.agents/skills"
SPECIFY_DIR="$ROOT/.specify"

mkdir -p "$AGENTS_DIR" \
  "$SPECIFY_DIR/templates/commands" \
  "$SPECIFY_DIR/scripts/bash" \
  "$SPECIFY_DIR/scripts/powershell" \
  "$SPECIFY_DIR/scripts/python"

fetch() { curl -fsSL -m 30 "$BASE/$1" -o "$2"; }

# --- 1. Core command templates ---------------------------------------------
for f in analyze checklist clarify constitution converge implement plan specify tasks taskstoissues; do
  fetch "templates/commands/$f.md" "$SPECIFY_DIR/templates/commands/$f.md"
done

# --- 2. Artifact templates ---------------------------------------------------
for f in constitution-template spec-template plan-template tasks-template checklist-template; do
  fetch "templates/$f.md" "$SPECIFY_DIR/templates/$f.md"
done

# --- 3. Helper scripts -------------------------------------------------------
for f in check-prerequisites common create-new-feature setup-plan setup-tasks; do
  fetch "scripts/bash/$f.sh" "$SPECIFY_DIR/scripts/bash/$f.sh"
  fetch "scripts/powershell/$f.ps1" "$SPECIFY_DIR/scripts/powershell/$f.ps1"
done
for f in check_prerequisites common create_new_feature setup_plan setup_tasks; do
  fetch "scripts/python/$f.py" "$SPECIFY_DIR/scripts/python/$f.py"
done
chmod +x "$SPECIFY_DIR/scripts/bash/"*.sh 2>/dev/null || true

# --- 4. Render SKILL.md files ------------------------------------------------
HOOK_NOTE='- When constructing command invocations from hook command names, replace dots (`.`) with hyphens (`-`). For example, `speckit.git.commit` → `/speckit-git-commit`.'

render() {
  local name="$1"
  local src="$SPECIFY_DIR/templates/commands/$name.md"
  local out="$AGENTS_DIR/speckit-$name/SKILL.md"
  local description script_cmd body

  mkdir -p "$(dirname "$out")"

  description="$(awk '/^---$/{c++} c==1 && /^description:/{sub(/^description:[[:space:]]*/,""); print; exit}' "$src")"
  script_cmd="$(awk '/^---$/{c++} c==1 && /^[[:space:]]*sh:/{sub(/^[[:space:]]*sh:[[:space:]]*/,""); print; exit}' "$src")"

  # Body = everything after the closing --- of the frontmatter
  body="$(awk 'c<2{if(/^---$/){c++; next}} c==2{print}' "$src")"

  # {SCRIPT} -> the resolved sh helper invocation
  if [ -n "$script_cmd" ]; then
    body="${body//\{SCRIPT\}/$script_cmd}"
  fi

  # {ARGS} -> $ARGUMENTS (skills placeholder)
  body="${body//\{ARGS\}/\$ARGUMENTS}"

  # Path rewrites (mirrors CommandRegistrar.rewrite_project_relative_paths):
  #   /memory/... | memory/... | scripts/... | templates/... -> .specify/...
  body="$(printf '%s' "$body" | perl -0pe '
    s{(?<!\.specify)/memory/}{.specify/memory/}g;
    s{((?:^|[\s`"'\''(])\.?/?)(memory|scripts|templates)/}{$1.specify/$2/}g;
    s{\.specify/\.specify/}{.specify/}g;
  ')"

  # __SPECKIT_COMMAND_<NAME>__ -> /speckit-<name>
  body="$(printf '%s' "$body" | perl -pe 's{__SPECKIT_COMMAND_([A-Z]+)__}{/speckit-\L$1\E}g')"

  # Inject hook dot-to-hyphen note before each "For each executable hook" line
  body="$(printf '%s' "$body" | awk -v note="$HOOK_NOTE" '
    /^[ \t]*- For each executable hook/ {
      match($0, /^[ \t]*/); indent = substr($0, 1, RLENGTH)
      if (prev != indent note) { print indent note; prev = indent note }
    }
    { print; prev = $0 }
  ')"

  {
    printf -- '---\n'
    printf 'name: "speckit-%s"\n' "$name"
    printf 'description: "%s"\n' "${description//\"/\\\"}"
    printf 'compatibility: "Requires spec-kit project structure with .specify/ directory"\n'
    printf 'metadata:\n'
    printf '  author: "github-spec-kit"\n'
    printf '  source: "templates/commands/%s.md"\n' "$name"
    printf -- '---\n'
    printf '%s\n' "$body"
  } > "$out"

  echo "wrote $out"
}

for name in analyze checklist clarify constitution converge implement plan specify tasks taskstoissues; do
  render "$name"
done

echo ""
echo "Spec Kit installed:"
echo "  skills:  $AGENTS_DIR"
echo "  core:    $SPECIFY_DIR"
