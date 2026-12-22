---
paths:
  - ".github/**"
---

# CI

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/ci.md`: read it before
changing code here.

- Three workflows, all behind an `authorize` job; fork PRs from outsiders deliberately build nothing. A red run with no logs means no runner was acquired - re-run.
- **PRs target `beta`, and only a push to `beta` posts to Telegram** (section 1): the signed APK plus the `Changelog:` sections of everything since the last delivered beta. A push with no changelog entry that changed only docs or workflows posts nothing.
- Judge APK size from the minified release. `localeFilters` must match `locales_config.xml`.
- `telegram-notify.yml` never runs on push; test its script with stubs. Free text reaches scripts as env vars, never `${{ }}`.
