<!--
Koda's announcements. Koda 5.6 and later read this file from the main branch
(never beta) and show each entry in a sheet like "What's new".

The rules for writing one are in docs/announcements.md (on beta until 5.6 is
released). In short: each entry is a header of key: value lines between two
--- lines, then its body in Markdown. Newest at the top. Never reuse an id.

Everything below is TEST entries, one of each kind, to try 5.6 with.
Remove them before 5.6 is released: every entry here reaches every user.
-->

---
id: test-welcome
title: "Test: announcements are here"
type: instant
priority: high
until: 2026-12-31
---
This is an **instant** announcement: it opens the first time Koda opens after reading it, and it is current until 31 December.

## What one can hold

- **Bold**, *italic*, ~~struck out~~ and `code`
- Links, like [Koda on GitHub](https://github.com/Ivorisnoob/Koda)
  - and a nested point under one
1. Numbered steps
2. A second step

> A quote, for when someone else said it best.

![Koda's icon](icon.png)

***

Everything else here is a test too: open Settings, Software Update, Announcements to see them all.

---
id: test-tonight
title: "Test: an exact moment"
type: dated
date: 2026-12-22T21:00+05:30
until: 2026-12-23T21:00+05:30
style: update
button: See the releases
link: https://github.com/Ivorisnoob/Koda/releases
---
A **dated** entry with an exact time: 9 PM in India on 22 December, the same moment everywhere in the world, for a day.

It has its own button, which opens the releases page.

---
id: test-tomorrow-morning
title: "Test: tomorrow morning, your time"
date: 2026-12-23 09:00
until: 2026-12-24
image: Screenshots/01-home-music-your-mix.png
---
A **dated** entry on your own clock: it opens from 9 AM on 23 December wherever you are, and is gone after the 24th.

The picture across the top comes from the repository itself.

---
id: test-christmas
title: "Test: Merry Christmas"
type: dated
date: 2026-12-25
style: celebrate
---
A **dated** entry with no end: it shows on 25 December and the two days after, then never again.

Thank you for listening with Koda this year.

---
id: test-new-year
title: "Test: Happy New Year"
type: yearly
date: 12-31
until: 01-02
style: celebrate
priority: low
---
A **yearly** entry: it comes back on 31 December every year and runs over New Year until 2 January.

---
id: test-daily
title: "Test: once a day"
show: daily
style: warning
until: 2026-12-24
---
A **daily** entry opens by itself once a day while it is current, until you press **Don't show again**. Meant for something that really must be seen, like a server problem and its fix.

---
id: test-quiet
title: "Test: a quiet one"
show: quiet
style: update
min_version: 5.6
until: 2026-12-31
---
A **quiet** entry never opens by itself. It only waits here in Software Update, Announcements. It is also only for Koda 5.6 and newer.

---
id: test-debug-only
title: "Test: debug builds only"
audience: debug
until: 2026-12-31
---
This one has `audience: debug`, so only a debug build of Koda shows it: a way to try an entry here before anyone else sees it.

---
id: test-old-version
title: "Test: you should never see this"
max_version: 5.5
until: 2026-12-31
---
This entry is only for Koda 5.5 and older, which cannot read announcements, so no one should ever see it.

---
id: test-broken
title: "Test: a broken entry"
type: dated
date: the 32nd of Smarch
---
This entry's date cannot be read, so Koda leaves it out. A debug build lists it under Announcements with the reason.
