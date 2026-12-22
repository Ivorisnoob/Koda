---
paths:
  - "app/src/main/java/com/ivor/ivormusic/widget/**"
---

# Widgets

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/widgets.md`: read it before
changing code here.

- Commands go through `withController` (main thread). Rendering reads the `PlayerWidgetStore` snapshot written in `MusicService.onEvents`, never a live session.
- Play/pause masks locally, skips settle first. Measure layouts against the size bucket. Colors from `KodaWidgetTheme`; picker previews are fixed literals without platform-styled widgets.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| Widget content overrunning its size bucket | Silent clipping; `LocalSize.current` reports the bucket, not the cell |
| A preview drawable using a platform-styled widget | Draws in the device's accent, differs on every phone |
