# Spec Kit — Spec-Driven Development

This project uses GitHub's **Spec Kit** (https://github.com/github/spec-kit) workflow:
**define what to build before building it.**

## Workflow (in order)

1. `/speckit-constitution` — establish project governing principles
2. `/speckit-specify` — define the *what* (requirements, user stories)
3. `/speckit-plan` — define the *how* (tech stack, architecture)
4. `/speckit-tasks` — break the plan into actionable tasks
5. `/speckit-analyze` — cross-artifact consistency check (optional)
6. `/speckit-implement` — execute the tasks
7. `/speckit-converge` — assess codebase vs. spec/plan and append remaining work

Also available: `/speckit-clarify`, `/speckit-checklist`, `/speckit-taskstoissues`.

## Layout

| Path | Purpose |
|---|---|
| `.agents/skills/speckit-*/SKILL.md` | Loadable skills (also mirrored to `~/.agents/skills/`) |
| `.specify/templates/` | Core command + artifact templates |
| `.specify/scripts/` | Prerequisite-check / setup helpers (bash, powershell, python) |
| `.specify/memory/constitution.md` | Project constitution (governance) |
| `.specify/features/<feature>/` | Per-feature `spec.md`, `plan.md`, `tasks.md`, `research.md` |

## Maintenance

Re-install / upgrade from upstream:

```bash
bash tools/install-spec-kit.sh
```
