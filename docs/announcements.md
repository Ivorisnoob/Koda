# Announcements

Notes from the owner to everyone using Koda: a Merry Christmas on the 25th, a heads-up about a server, a nudge to update. They are written in **`announcements.md` at the root of the `main` branch**, and Koda (5.6 and later) reads that file and shows each entry in a sheet like "What's new".

Code: `data/announcements/` (`AnnouncementParser`, `AnnouncementSchedule`, `MarkdownBlocks`, `AnnouncementRepository`), `ui/announcements/` (`AnnouncementSheet`, `AnnouncementsSection`, `MarkdownContent`), shown from `HomeScreen` and listed in Software Update. Tests: `app/src/test/.../data/announcements/`.

## Where it is read from, and why main

- Koda fetches `https://raw.githubusercontent.com/<GITHUB_REPO>/main/announcements.md`. **Always `main`, never `beta`**: the branch is a constant (`AnnouncementLinks.BRANCH`), not a setting. `beta` is where work lands first; an announcement goes to everyone, so it is published by being on the branch releases come from.
- **Edit the file on `main` directly** (the GitHub web editor is fine). Do not add or change it on `beta`: when `beta` is merged into `main` for a release, a copy on `beta` would replace what `main` has. When `main` is merged back into `beta` the file comes along; leave that copy alone.
- Pictures can live next to it in `announcements/` on `main` and be named by path (`announcements/tree.png`).
- Raw GitHub needs no API key and has no API rate limit. Its own cache can hold an edit back for about five minutes.

## When phones see a change

- Koda looks for the file when it opens, **at most every 3 hours** (30 minutes after a failed try). The request carries the last ETag, so an unchanged file costs a 304. Software Update -> Announcements -> **Check now** fetches at once: that is the way to try a new entry without waiting.
- What is due is decided from the **copy saved on the phone** against the phone's clock, so a dated entry read on the 20th opens on the 25th with no connection.
- Removing an entry (or the whole file) removes it from phones at their next check. A 404 counts as "no announcements".
- **Local Only mode**: no fetch, nothing opens by itself, and the list says announcements are paused.

## What the reader sees

- **At most one opens by itself per 30 minutes**, when Home is showing and nothing else is: it waits for the Recap splash, What's new and the update prompt to close, so they never stack. The page that introduces friends waits for announcements in turn. With several due, the most urgent opens first (priority, then the order in the file); the rest open on later visits.
- Software Update -> **Announcements** lists every entry current now (quiet ones and already-closed ones too), with a dot on unread ones. Tapping one opens the same sheet. Debug builds also list every entry the parser left out, and why.
- Settings search finds it under "announcements".

## The file format

The file is a list of entries. Each entry is a header of `key: value` lines between two `---` lines, then its body in Markdown, up to the next entry's `---`:

```markdown
<!-- Anything inside comments is ignored, so notes to whoever edits can go here. -->

---
id: christmas-2026
type: dated
date: 2026-12-25
title: Merry Christmas
style: celebrate
---
Thank you for listening with Koda this year.

- Snow falls on Home until 6 January
- Your Recap is waiting under Library
```

Put the **newest entries at the top**: when two are equally urgent, the one higher in the file opens first.

### Fields

| Key | Needed | Values | Meaning |
|---|---|---|---|
| `id` | yes | letters, digits, `.` `-` `_`, up to 64 | What "already seen" is remembered by. **Never reuse or rename an id**: a new id shows again to everyone who closed the old one. Two ids differing only in case count as the same id. |
| `title` | yes | text | The sheet's heading and the list's row. Keep it short. |
| `type` | no | `instant` (default), `dated`, `yearly` | When it is current. See below. A `date` with no `type` makes it `dated`. |
| `date` | for dated and yearly | see Dates | When it starts. |
| `until` | no | see Dates | When it stops. A date alone means *through the end of* that day. |
| `show` | no | `once` (default), `daily`, `quiet` | How it opens. See below. |
| `priority` | no | `high`, `normal` (default), `low` | Which opens first when several are due. Not a way past the 30-minute gap. |
| `style` | no | `info` (default), `celebrate`, `update`, `warning` | The hero's shape, icon and colours (from the reader's theme): megaphone on a soft burst, a turning party sun, a scalloped cookie, a gem with a warning sign. |
| `image` | no | https address, or a path in the repository | A 16:9 picture across the top of the sheet, cropped to fit. |
| `button` + `link` | no, but both or neither | label + https address | A main button that opens the link (and marks the entry read). |
| `min_version`, `max_version` | no | a version like `5.6` | Only for those app versions, both ends included. `5.6-debug` counts as `5.6`. |
| `audience` | no | `everyone` (default), `debug` | `debug` shows only in debug builds: a way to try an entry on `main` before anyone else sees it. |

Keys are not case-sensitive, `min-version` equals `min_version`, values may be quoted, and a line starting with `#` inside a header is a comment.

### Types

- **`instant`** shows the first time Koda opens after reading it, until `until` (or for as long as it stays in the file). **Give an instant entry an `until`**, or someone installing Koda months later still gets it. An instant entry with a `date` is left out, because showing it at once would be the wrong guess for someone who meant it to wait: use `dated`.
- **`dated`** waits for `date`, then is current until `until`. With no `until` it shows on its day and **the two after** (3 days), so a Christmas note opened on the 27th still makes sense and one opened in February never appears.
- **`yearly`** comes back every year: `date: 12-25`, `until: 12-26`. An `until` earlier in the year than `date` runs over New Year (`date: 12-31`, `until: 01-02`); a yearly window may be at most 183 days, so an `until` that would wrap nearly all the way round is a mistake and the entry is left out. Each year is remembered on its own (`id@2026`), so closing it this year does not hide it next year. 29 February falls on the 28th in other years. Default window: 3 days, as for dated.

### Show

- **`once`**: opens by itself once. Closing it in any way is final.
- **`daily`**: opens by itself once a day while it is current, until the reader presses **Don't show again** (or the entry's button). For something that really must be seen, such as "the sign-in server is down, here is the fix". Use sparingly.
- **`quiet`**: never opens by itself; it only waits in Software Update -> Announcements.

### Dates

The file is written once for everyone, so month names are English whatever the phone's language.

| Written | Means |
|---|---|
| `2026-12-25` (recommended), `25 December 2026`, `25 Dec 2026`, `December 25, 2026` | That day **on each phone's own clock**: midnight in India and midnight in New York are different moments, and each reader gets it on their own 25th. |
| `2026-12-25 18:00` | That time on each phone's own clock (24-hour). |
| `2026-12-25T18:00+05:30`, `2026-12-25 18:00 +05:30`, `2026-12-25 12:30 Z` | **One instant for everyone**, wherever they are: for something happening at a real moment (a launch, a server change). |
| `12-25`, `12-25 09:00`, `25 December` | A day of the year, for `yearly` entries only. |

As an end, a date with no time means the whole day: `until: 2026-12-31` is current through 31 December and ends at the start of 1 January. `until` must be after `date`.

### Body

Markdown, drawn in the app's theme:

- `#`, `##`, `###` headings; paragraphs (lines next to each other join into one; a blank line starts a new one)
- `- ` or `* ` bullets, `1. ` numbered items, a bullet indented two spaces is nested, and an indented line continues the item above
- `> ` quotes, ```` ``` ```` fenced code, `***` for a divider
- `**bold**`, `*italic*`, `~~strike~~`, `` `code` ``, `[link text](https://...)`. Only https links are links.
- `![description](announcements/picture.png)` on a line of its own: a picture at full width. https or a path in the repository, as for `image`. Describe the picture in the brackets, for screen readers.

Anything else (tables, HTML) comes through as the plain text that was written. **Avoid a line that is only `---` inside a body**: the parser keeps it in the body when the line after it does not look like a header, but `***` is never ambiguous.

### Mistakes are safe

Every install reads the same file, so the reader is forgiving about layout and strict about anything that decides *when* or *to whom*:

- **Left out** (the rest of the file still works): no id or title, an id used twice (the second), a date that cannot be read, `until` not after `date` (or, for yearly, more than 183 days after it), an unknown `type`, `show` or `audience` (an unknown audience is never read as everyone), a header with a line that is not `key: value` (a typo in it is reported, never shown as text), a header with no closing `---`, more than 50 entries.
- **Kept, with the mistake dropped**: an unknown `style` or `priority` (becomes the default), an image or link that is not https or a repository path, a `button` without a `link` or the other way round.
- Debug builds list every one of these under Software Update -> Announcements; release builds log them (`Announcements` tag, in Report a bug's log).
- Fields this version does not know are ignored, so a newer format can add keys without breaking older apps; a value older apps cannot place (a new `type`) keeps the entry from them rather than showing it at the wrong time.

## Checklist for writing one

1. Edit `announcements.md` on **`main`**; put the new entry at the top.
2. A fresh `id` (`christmas-2026`, `server-move-jan-2027`), a short `title`.
3. Pick the type: `dated` with a `date` for a day, `yearly` for every year, `instant` with an `until` for news.
4. Want to try it first? Add `audience: debug`, check it on a debug build (Software Update -> Announcements -> Check now), then delete that line.
5. After committing, open a debug build's Announcements list: anything left out is listed there with the reason.
6. **Before every release**, read the file on `main`: everything in it reaches every user of the new version. Remove test entries.
