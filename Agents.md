# AGENTS.md

**`CLAUDE.md` in the repository root is the source of truth for every coding agent working here. Read it first, and treat it as authoritative over this file.**

It carries the operating rules, the architecture, the invariants, the silent failure modes, the settled decisions that should not be re-litigated, the InnerTube probe-first workflow, and the docs/issue-tracking discipline. Everything an agent needs to work in this repository is there.

This file exists for tools that look for `AGENTS.md` by convention. It is deliberately **not** a second copy of that content. It used to be one - a near-duplicate that drifted out of step, which is the same staleness failure the project already learned from with the master issue table (see `CLAUDE.md` §5) - so it was reduced to this pointer.

If you are about to add project knowledge here, add it to `CLAUDE.md` instead.

## Quick facts

- **Koda**, repo dir `TheMusicApp`, package `com.ivor.ivormusic`. Android music and video player over YouTube Music, Kotlin + Compose + Material 3 Expressive, no official API keys.
- Build commands, the test suite, emulator setup and the desugaring constraint: `CLAUDE.md` §6.
- **Every pull request targets `beta`, never `main`.** Branch from `beta` and open it with `gh pr create --base beta`; never set a base to `main`. `beta` is the default branch and the one testers get builds from, `main` is what releases are cut from (`CLAUDE.md` §1, Hard limits). Opening a PR at all is still an explicit-request action.
- **Never run a `gradlew` build unless the user explicitly asks.**
- **AI attribution only when the work is almost all Claude's** (`CLAUDE.md` §1, Hard limits); otherwise no `Co-Authored-By: Claude`, no "Generated with" footer, no session link.
- `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`.

