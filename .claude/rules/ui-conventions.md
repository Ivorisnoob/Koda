---
paths:
  - "app/src/main/java/com/ivor/ivormusic/ui/theme/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/components/**"
  - "DESIGN.md"
---

# UI conventions

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/ui-conventions.md`: read it before
changing code here.

- Request Google images at the drawn size (`googleImageAtSize`), layered over the original. Every video frame goes through `VideoThumbnail`, and every duration/LIVE label over one through `ThumbnailBadge` (scrim role, never a theme container - a badge on a photo must not flip with the theme).
- Every snackbar uses `DismissibleSnackbarHost`; `Dismissed` means the action stands.
- M3 Expressive first; springs for touch, `tween` for crossfades/progress. The interface scale is a `LocalDensity` override - never provide another one.
- **The scheme is re-seated at the root** (`withTintedPages`): `background` is the old card tone and `surfaceContainer` is `surfaceBright`, so a screen painting `background` behind `surfaceContainer` cards gets a tinted page with brighter cards. Paint with roles and it follows; AMOLED is exempt and keeps true black. `withLivelySurfaces` then adds the palette's colour by chroma, never by tone, which is what keeps text readable.
- **A window's shape is asked of `ui/theme/WindowLayout.kt`, and a modal has one home.** `currentWindowLayout()` classifies the window at Material's breakpoints (600 / 840 wide, 480 tall) through `windowDpSize()`, so the interface scale is respected; it answers with what a layout actually asks (`usesNavigationRail`, `supportsTwoPanes`, `columns(available, minCell)`) rather than a size class, and `AppOrientation` owns the rotate policy. A modal sheet is `ui/components/AdaptiveModalSheet.kt` - sheet below 600dp, a floating side panel above (rounded, clear of the bars and the end edge only, sliding in over a fading scrim) - which is why 21 option sheets and player menus did not each invent one, and a list that gains columns with width says so once (`rememberVideoGridColumns()`, `GridCells.Adaptive`) rather than per screen.
- An empty state draws `KodaCat`: `Sleeping` where there is nothing yet, `Puzzled` where a search or a load found nothing, `Unplugged` where there is no internet.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| Segmented rows as separate items of a list with its own `spacedBy` | The group falls apart into loose cards; nothing logged |
| A connected `ToggleButton` group on a card left on default colours | Unselected buttons blend into the card and only the chosen one reads as a button. Pass `settingsChoiceButtonColors()` (unselected is 10% of the accent), or use `SettingsChoiceRow` |
| `LocalWindowInfo.containerDpSize` or `Configuration.screenWidthDp` used as a layout size | Right at 100%, wrong at any other in-app Display size: the player drew as a box short of the screen (#291). Use `windowDpSize()` |
