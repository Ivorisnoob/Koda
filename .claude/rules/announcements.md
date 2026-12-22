---
paths:
  - "app/src/main/java/com/ivor/ivormusic/data/announcements/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/announcements/**"
  - "announcements.md"
  - "docs/announcements.md"
---

# Announcements

The rules most often needed in this area. The format, the types and the rules for writing an entry are in `docs/announcements.md`: read it before changing code here or editing `announcements.md`.

- Announcements are the owner's notes in `announcements.md` on **`main`**, never `beta` (`AnnouncementLinks.BRANCH`, a constant, not a setting). Edit the file on `main`; a copy that reaches `beta` through a `main` -> `beta` merge is left alone.
- The file is fetched from raw GitHub at most every 3 hours with its ETag (30 minutes after a failure), never in Local Only mode. What is due is decided from the copy saved on the phone against the phone's clock, so a dated entry opens offline.
- One opens by itself at most every 30 minutes, on Home, after the Recap splash, What's new and the update prompt; an open one holds the update prompt until it closes. Software Update lists every current one.
- Anything that decides *when* or *to whom* is strict: an entry that cannot be placed in time, or names a type, `show` or audience this version does not know, is left out and listed on debug builds. Cosmetic mistakes keep the entry.
- `AnnouncementRepository` is not process-wide state (invariant 6): each instance reads the same file and preferences fresh. Not in the backup, like `UpdatePromptStore`.
- The parser, schedule and Markdown reader are pure Kotlin with JVM tests in `app/src/test/.../data/announcements/`; add a test for every rule you change.

## Silent failures

| Trap | Symptom |
|---|---|
| An entry written in `announcements.md` on `beta` | No phone ever sees it: the app reads `main` only |
| A test or draft entry left in the file at release | Every user of the new version gets it; a `yearly` one comes back every year |
| Reusing or renaming an entry's `id` | A new id opens again for everyone who closed the old one |
