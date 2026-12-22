# AGENTS.md

`CLAUDE.md` in the repository root is the source of truth for every coding agent working here. Read it first; it wins over this file. It holds the working rules, the architecture, the invariants, the silent failures, the settled decisions and the InnerTube probe-first workflow. Each area's rules are in `.claude/rules/`, and the full reasoning is in `docs/`.

This file exists for tools that look for `AGENTS.md` by convention, and is deliberately not a second copy: a near-duplicate drifted out of step once. If you are about to add project knowledge here, add it to `CLAUDE.md` or the area's rules file instead.

## Quick facts

- **Koda**, package `com.ivor.ivormusic`: an Android music and video player over YouTube Music. Kotlin, Compose, Material 3 Expressive, no official API keys. `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`.
- Build and test commands, the desugaring constraint and the release steps: `CLAUDE.md` section 6. Compile per item with `./gradlew compileDebugKotlin`; packaging (`assemble*`, `bundle*`, release variants, R8) stays in CI.
- **Every pull request targets `beta`, never `main`.** Branch from `beta` and open it with `gh pr create --base beta`. Merge only with green CI, no conflicts and the owner's word. Committing, pushing and opening PRs are the owner's call.
- Never commit secrets: keystores and signing material, API keys, cookies or tokens.
- **AI attribution only when the work is almost all Claude's** (`CLAUDE.md` section 1); otherwise no `Co-Authored-By: Claude`, no "Generated with" footer, no session link.
