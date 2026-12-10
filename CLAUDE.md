# CLAUDE.md

This file is a pointer. The single source of truth for AI coding conventions in this repository is
[`AGENTS.md`](./AGENTS.md).

Before making ANY code or documentation change you MUST:

1. Read [`AGENTS.md`](./AGENTS.md) in full.
2. Read the relevant skill in [`skills/`](./skills) (routing table: `AGENTS.md` §9):
   - Kotlin SDK / Room / WorkManager / Media3 → `skills/android-development.md`
   - React Native companion app (`ott-diagnostics-rn`) → `skills/react-native-development.md`
   - Tests and edge cases → `skills/testing-and-validation.md`
   - Specs, planning, review, debugging, AI usage logging → `skills/ai-assisted-development.md`
3. Read the relevant specs (`specs/`) and architecture (`architecture/`) files, and find your Task ID in
   `tasks/task-breakdown.md`.

Do not duplicate or override rules here. If `AGENTS.md` and this file ever disagree, `AGENTS.md` wins.
