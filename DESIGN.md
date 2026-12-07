---
version: alpha
name: Onyx Chapters
description: "A true-black iOS style with no accent hue: white is the accent. One raised charcoal tone holds content, controls are a family of heavy round discs and rounded-square keys, type is one grotesk set Heavy, and progress is a thin white line cut into the item's parts. Colour arrives only with content — flat saturated 16:9 posters and one card flooded with its item's own hue."
colors:
  page: "#000000"
  sheet: "#17171A"
  key: "#2E2E31"
  lift: "#3D3C41"
  ink: "#FFFFFF"
  ink-2: "#B8B7BC"
  ink-3: "#77767B"
  on-white: "#000000"
  scrim-badge: "rgba(0,0,0,0.72)"
  scrim-control: "rgba(0,0,0,0.30)"
typography:
  hero-figure: { fontFamily: SF Pro, fontSize: 64px, fontWeight: 800, lineHeight: 1.0 }
  page-title: { fontFamily: SF Pro, fontSize: 32px, fontWeight: 800, lineHeight: 1.15 }
  caps-label: { fontFamily: SF Pro, fontSize: 10.5px, fontWeight: 700, letterSpacing: 0.7px }
rounded:
  badge: 5px
  thumb: 10px
  key: 13px
  row: 19px
  tile: 22px
  stage: 24px
  card: 30px
  full: 9999px
spacing:
  surface-inset: 12px
  text-margin: 20px
  rail-height: 4px
  rail-gap: 4px
---

## Project overrides

- The Android app keeps its existing navigation, labeled tabs, search, forms, account data and per-record display modes. Existing photos and the paper quotation remain user content.
- Use Android system fonts with CJK fallbacks, dp for layout and sp for readable text. Keep 48dp touch targets and honor system motion settings.
- Onyx Chapters, Ivory Tide and Coral Cadence are independently selectable. Existing styles and light/dark appearance choices remain available.
- Coral keeps the reference action color; small action labels use dark ink for legibility, while large action icons may remain white.

# Design System: Onyx Chapters (iOS)

All dimensions are iOS points on a 393–440pt-wide phone. This file describes a *style*: the reference app happens to queue long items made of named parts, but every example below is only an example — carry the treatment to whatever the product is.

## 1. Visual Theme & Atmosphere

Onyx Chapters is a black instrument panel. The page is true black (`#000000`) from the status bar to the home indicator, and almost everything on it is either white or a shade of charcoal. There is no accent hue anywhere in the chrome — no blue links, no green success, no orange badge. **White is the accent**: the one big round action button is a white disc with a black glyph, the reached part of a progress line is white, today's bar in a chart is white, a "done" check is a white disc. Everything that is not the point is charcoal.

Content sits on exactly one raised tone, `#17171A` — a barely-lifted sheet used for the thing that is *current* (the row you are on, the pinned "now" bar, a stat tile, a slider's capsule). Controls are a step lighter (`#2E2E31`), and the unreached part of a track or the selected tab a step lighter again (`#3D3C41`). That four-step ladder — black, sheet, key, lift — replaces shadows and borders entirely.

Colour enters only as **content**. Every item (a lesson, a workout, a recipe, an account, a playlist) owns a flat, saturated 16:9 poster: a two-tone ground with one simple geometric motif. Posters appear as thumbnails in rows and as one large "stage" at the top of a focus screen. And on an item's own page, one big card is flooded top-down with that item's hue. A screen therefore reads as: black, white type, charcoal controls, and a few vivid rectangles. Without posters the style looks empty.

Type is one grotesk set heavy: titles and figures 800, row titles 700, tiny labels in bold capitals. Shapes are soft and round: circles, capsules, and continuous-corner rectangles from 10 to 30pt.

The signature is the **notched rail**: a 4pt line cut by 4pt gaps into the item's parts, each segment as long as its share. It is how this style says "3 of 6", "halfway through part 4", or "5 days out of 7" — never a plain continuous progress bar, never a ring.

**Key Characteristics:**
- True black page `#000000`; one raised sheet tone `#17171A`; keys `#2E2E31`; tracks and selected tab `#3D3C41`
- No accent hue in the chrome — white fills mark the primary action, the current value and the done state
- One grotesk (SF Pro) at Heavy 800 / Bold 700; tiny labels are bold capitals with +0.7pt tracking
- A family of round controls: one large white disc flanked by charcoal discs, 46pt rounded-square keys, 38pt small discs
- The notched rail — a thin white line segmented into parts — for every kind of progress and tally
- Colour only from content: flat saturated 16:9 posters, and one hue-flooded card per item page
- Screens are full: 4–6 blocks stacked top to bottom, navigation in a small floating capsule

## 2. Color Palette & Roles

### Chrome (dark, the home mode)
- **Page** (`#000000`): the only background. Never a dark grey, never tinted.
- **Sheet** (`#17171A`): the raised tone — pinned "now" bar, the current row, stat tiles, slider capsule, bottom drawer, tab capsule.
- **Key** (`#2E2E31`): fills of discs, square keys, resting chart bars, count pills, the "current" status disc.
- **Lift** (`#3D3C41`): the unreached part of a rail, the selected tab, grab handles, inactive pager dots, grip glyphs.
- **White** (`#FFFFFF`): the accent. Primary disc and capsule button (with black `#000000` content), reached rail, slider knob, the current bar, done checks, small "next/new" pill.

### Text
- **Ink** (`#FFFFFF`): titles, figures, row titles, glyphs on keys.
- **Ink 2** (`#B8B7BC`): units beside figures, supporting lines, a row that is not yet reached.
- **Ink 3** (`#77767B`): metadata, capital labels, trailing counts and times, inactive tab glyphs.

### Content Hues (posters and the hue card only)
Never used for buttons, text, icons or chart bars. Each item or category gets one pair, a diagonal two-stop ground plus a contrasting motif ink:

| Poster | Ground (top-left → bottom-right) | Motif ink |
|--------|-------------------|-----------|
| Vermilion | `#E8452C` → `#B8220F` | `#FFE9D6`, deep disc `#7C150A` |
| Navy | `#243272` → `#121A44` | `#F7B23B`, quiet shapes `#3B4C96` |
| Teal | `#2F7479` → `#194449` | `#D7F2E8`, quiet shapes `#7FC4BE` |
| Sun | `#F6CF55` → `#EBA736` | `#1D2440` |
| Violet | `#7C5CF2` → `#4428A8` | `#F3EDFF` |
| Bone | `#EFE8DC` → `#D8CDBB` | `#23201C`, one shape `#D8452F` |
| Pink | `#F497AE` → `#E2648A` | `#4A1230` |

**Hue card ramp**: a vertical three-stop fall from the item's hue into near-black, e.g. `#E23A22` (0%) → `#A8200F` (52%) → `#3E1512` (100%); for navy `#2F3F8E` → `#1B2458` → `#12152E`. Controls on it are black at 26–30% opacity; text is white, supporting text white at 62–68%.

### Light Mode (secondary)
Page `#F2F2F4`, sheet `#FFFFFF`, keys `#E6E6EA`, text `#111113` / `#5E5D63` / `#9A999F`; the primary disc turns black. Build dark first.

### Semantic
No red/green. Done = white disc with black check. Current = the sheet tone behind the row. Not yet = a `#17171A` disc with an Ink 3 number.

## 3. Typography Rules

### Font Family
- **Everything**: `SF Pro` (system font). No serif, no rounded, no mono, no condensed.
- **Digits**: tabular figures on every time, count and value.
- **Chinese**: SF Pro has no Chinese glyphs — set Chinese in `PingFang SC`: Semibold wherever this table says 700/800, Medium for 500/600. Chinese small labels are 11pt Semibold with +0.5pt tracking (no capitals exist; do not fake them with Latin).

### Hierarchy

| Role | Size | Weight | Colour | Notes |
|------|------|--------|--------|-------|
| Hero Figure | 64pt | 800 | Ink | Units beside it 24pt 800 Ink 2, on the baseline ("4 h 35 min", "23.5 km") |
| Item Title | 36pt | 800 | White | On the hue card |
| Page Title | 32pt | 800 | Ink | Left-aligned, top of an overview screen |
| Tile Figure | 30pt | 800 | Ink | Unit 14pt 700 Ink 2 |
| Stage Title | 26pt | 800 | Ink | Centred under a stage poster |
| Part Name | 19pt | 800 | Ink | Centred name of the current part/step |
| Section Head | 17pt | 800 | Ink | With a 13pt 600 Ink 3 count at the trailing edge |
| Row Title | 16.5pt | 700 | Ink | 16pt in step rows, 15pt in compact rows and the now bar |
| Button Label | 15.5pt | 800 | Black on white | Capsule button |
| Subtitle | 13pt | 500 | Ink 3 | Under a page title; 12.5pt Ink 2 in the now bar |
| Trailing Value | 13pt | 600 | Ink 3 | Times, "3 of 6"; turns Ink when current or complete |
| Meta | 12pt | 500 | Ink 3 / Ink 2 | "2 days ago", "Step 4 of 6 · 12 min" |
| Chart Label | 11.5pt | 700 | Ink 3 | Current one Ink |
| Caps Label | 10.5pt | 700 | Ink 3 (Ink 2 as a row's second line) | CAPITALS, +0.7pt tracking |

### Principles
- **Heavy is the default voice.** Anything that is a name or a number is 700–800. Regular 400 does not appear; the lightest weight is 500 on metadata.
- **Capitals only at 10.5pt**: owner/source lines and tile labels. Never capitalise titles or buttons.
- **Centre on a focus screen, left-align on an overview.** A screen about one item centres its title and controls; lists and summaries hang from the left margin.

## 4. Component Stylings

Each entry says what it looks like, what belongs in it, and what does not.

### Buttons & Controls

**Primary Disc** — the screen's one main action
- 88pt white circle, black filled glyph 32pt (weight black). Flanked by two 58pt `#2E2E31` discs with white 19pt heavy glyphs, 34pt gaps, the row centred.
- Good for: start / pause / record / log / confirm — the verb the screen exists for, with "previous/next" or "done/skip" on the flanks.
- Not for: navigation, or a second verb. One white disc of 58pt or larger per screen.

**Capsule Button** — a labelled primary action
- 46pt tall white capsule, 18pt horizontal padding, optional 14pt black glyph + 7pt gap + label 15.5pt 800 black. Hugs its content; left-aligned in a row with square keys. Full-width only at the bottom of a form.
- Secondary: same shape in `#2E2E31` with a white label. On a hue card the secondary is black at 30%.
- Good for: "Start workout", "Add to plan", a toggled state ("✓ In rotation"). Use when the verb needs a word; otherwise prefer a disc or key.

**Square Key** — tools and toggles
- 46×46pt, 13pt continuous radius, `#2E2E31`, white 17pt semibold glyph. Rows of 2–4 with 8pt gaps. May carry a 10.5pt 600 Ink 3 caption centred 6pt below when the glyph alone is unclear.
- Good for: quick actions (timer, repeat, share, filter, add note, more).
- Not for: the main verb.

**Small Disc** — navigation and screen-level glyphs
- 38–40pt circle, `#2E2E31`, white 15pt heavy glyph (back chevron, close, calendar, refresh, search, add). On a hue card: black at 26%. Its white version (38pt, black 15pt glyph) is the action inside the now bar.

**Dotted Slider** — one continuous setting
- A 46pt-tall `#17171A` capsule. Inside, a row of dots every 7pt: 2.2pt dots, every fifth 3.8pt; dots left of the knob `#B8B7BC`, right of it `#3D3C41`. A 36pt white knob shows the current value in black (13pt 800, tabular). Optional 11pt Ink 3 glyphs at both ends (less / more), 20pt in.
- Compact form inside a tile: 30pt tall on a black capsule, 20pt knob, 8.5pt value.
- Good for: speed, pace, intensity, volume, portion size, any "how much" dial. It often shares a row with 2–3 square keys.
- Not for: progress (use the rail) or on/off (use a key that turns white).

**Pill Tag & Count Pill**
- Pill tag: white capsule, 7pt/2.5pt padding, 10.5pt 800 black — marks the one "next / new / today" row. One per list.
- Count pill: 40×30pt `#2E2E31` capsule, 13pt 800 Ink 2 ("+5").

Icons throughout are **filled, heavy** shapes (SF Symbols fill variants at semibold–heavy). With a stroke icon set, use stroke width 2.5–3 and fill closed shapes (play, pause, skip, squares).

### The Notched Rail

- A line 4pt high cut into segments by 4pt gaps; every segment has round ends. Segment widths are proportional to each part's size (equal parts → equal segments). Rest colour `#3D3C41`, reached colour white.
- **Progress mode**: white runs continuously from the left to the current position, stopping mid-segment with a square cut; a 14pt white dot marks the position when the user can scrub it. Above it, 7pt away: elapsed (or "Week 6 of 12") at the left and the total at the right, 11.5pt 600 Ink 3.
- **Tally mode**: the first N segments are wholly white ("4 of 5").
- **Mini**: 3pt high with 3pt gaps, at the bottom of the now bar.
- Good for: chapters, steps, sets, lessons, days of a week, weeks of a plan, instalments, kilometres of a goal — anything with 3–12 parts. For a quantity with no natural parts (a budget, a distance goal), cut it into 4–7 equal units.
- Not for: more than ~14 parts (group them). Never replace it with a ring, a gauge or a continuous bar.

**Part Navigator** (under a rail on a focus screen): « and » as 17pt heavy double chevrons with 10.5pt 600 Ink 3 captions below them; between, the current part name 19pt 800 over a 12pt 500 Ink 2 line ("Step 4 of 6 · 12 min").

### Posters

**Poster**
- Always 16:9, flat, drawn in code: a diagonal two-stop ground from the palette plus **one** motif from two or three primitives — a large disc, a row of rounded bars of varied height with one or two in the contrast ink, 4–5 wavy or straight stripes with dots on them, concentric rings from a corner, a staircase of blocks, two overlapping discs. Motifs are big and cropped by the frame, not centred icons.
- If the product has real images, use them in the same 16:9 frame. If it has none, give every item or category its own poster — this is where all of the screen's colour comes from.
- Not for: icons on a coloured tile, gradients behind text, emoji, photos with text overlays.

**Thumbnail** — poster in a row
- 132×74pt with 10pt radius in a media row; 96×54pt in a drawer row; 78×44pt (8pt radius) in the now bar; 64×36pt (7pt radius) in a tally row.
- Badge at the bottom-right, 5pt in: black 72% rounded rectangle (5pt radius), 5pt/2pt padding, 11pt 700 white — the item's size ("3:40", "8 km", "12 min").

**Stage Poster** — top of a focus screen
- Screen width minus 16pt, 16:9, 24pt radius. Top-right: a 38pt square of black 42% (11pt radius) with a 14pt white glyph. Bottom-left: a black 48% capsule, 10pt/6pt padding, 12pt 700 white — the live position ("Bar 44 · 3/4", "km 3.2").
- Below, centred: Stage Title 26pt 800, then a Caps Label line.

### Rows

**Media Row** — a list of items that own posters
- 10pt horizontal / 9pt vertical padding, rows inset 8pt from the screen edges, no gap or divider between rows.
- Thumbnail 132×74 → 14pt gap → title 16.5pt 700 (up to 2 lines); 4pt below, owner/category Caps Label in Ink 2; 4pt below, Meta 12pt Ink 3, optionally preceded by a Pill Tag.
- Trailing: one quiet 15pt glyph in `#3D3C41` (grip or chevron), nothing, or — when rows have a done state — a 28pt white disc with a black check on finished rows. Rows not yet reached set their title in Ink 2.
- The current/next row sits on a `#17171A` block with 19pt radius, wherever it falls in the list; all other rows are bare on black. Only that row carries the Pill Tag ("Up next", "Today").
- Good for: queues, libraries, plans, recents, search results — whenever each row is a *thing* with a size.
- Not for: settings or transactions (use step rows).

**Step Row** — parts of an item, or any compact list
- 50pt tall, 12pt horizontal padding, list inset 12pt from the screen edges, no dividers.
- Leading 28pt status disc: **done** white with a black 11pt check; **current** `#2E2E31` with a white 11pt glyph; **to do** `#17171A` with its number in 12pt 800 Ink 3. For a list with no order, use the `#2E2E31` disc with a white glyph on every row.
- 14pt gap → name 16pt 700 (Ink; Ink 2 for to-do rows) over a Caps Label; trailing value 13pt 600 Ink 3 tabular (Ink on the current row).
- The current row sits on `#17171A` with 16pt radius.
- Good for: steps, sets, lessons, checklist items, transactions, settings.

**Tally Row** — an item with its own progress
- Thumbnail 64×36 → 12pt gap → title 15pt 700 with "3 of 6" at the trailing edge (12.5pt 600 Ink 3, Ink when complete); 8pt below, a tally rail across the text column. Rows 18pt apart, on bare black.
- Good for: courses, goals, habits, budgets by category.

### Data

**Hero Figure**
- 64pt 800 white numerals with 24pt 800 Ink 2 units on the same baseline, 5pt apart, left-aligned on the text margin. No tile around it. One per screen. One short remark may sit at the trailing edge on the same baseline, 13pt 600 Ink 3 ("of 48 km").

**Bar Chart**
- Up to 7–8 columns sharing the width equally. Bars 34pt wide, 11pt radius, bottoms aligned, tallest 112–150pt. Resting bars `#2E2E31`; the current bar white.
- Value above each bar and a one-letter label below, 7pt away, 11.5pt 700 Ink 3 — both Ink for the current bar.
- A zero or future slot is a 34×10pt stub (5pt radius) in `#17171A` with no value above it.
- When the chart shares a screen with a featured card, use the compact height: tallest bar 72pt.
- No axes, gridlines, legend or plate. Never coloured bars.
- For 12–31 slots: bars 8pt wide with 4pt radius, value only on the current bar.

**Stat Tile**
- `#17171A`, 22pt radius, 116pt tall, 14pt padding; tiles in a row of two, 10pt apart.
- Top: Caps Label. 4pt below: Tile Figure 30pt 800 + unit 14pt 700 Ink 2. Bottom: one small device — a row of 9pt dots, 5pt apart, one per recent day or unit (white = hit, `#3D3C41` = missed), a compact dotted slider, or a tally rail.
- Good for: two supporting numbers under a hero figure (streak, average, pace, balance).
- Not for: the main number, or a wall of tiles — one pair per screen.

**Setting Tile** (three in a row, usually inside the hue card)
- Black 30% on a hue (or `#2E2E31` on a sheet), 13pt radius, 11pt/10pt padding; a 10.5pt glyph + 11pt 700 label at 62% white; 5pt below, the value 13.5pt 700 white.

### Surfaces

**Now Bar** — the thing in progress, pinned
- `#17171A`, 20pt radius, inset 12pt from the screen edges, 12pt/10pt padding. Thumbnail 78×44 → 12pt gap → title 15pt 700 over a 12.5pt 500 Ink 2 line → trailing 38pt white disc with the live action. 9pt below, a mini rail across the full inner width.
- In the reference it sits at the very top of every browsing screen. Use it wherever something is ongoing — a session, a running timer, an active order, a draft. If nothing is ongoing, leave it out or reuse the shape for "next up".

**Hue Card** — an item's own header
- 30pt radius, inset 12pt, 16pt padding, filled with the hue ramp. Top row: two 38pt black-26% discs (back at left, one action at right). Then Item Title 36pt 800; 12pt below, a 46pt round mark (tone-on-tone) beside the owner 16pt 700 and a 12.5pt 500 white-68% facts line; then a white capsule button with one or two black-30% square keys; then a 11.5pt 700 white-62% label over three setting tiles.
- **Short form** (a featured item on a home screen — "next session", "today's plan"), about 160pt tall: a Caps Label in white 62% saying what it is → 6pt → the title at 30pt 800 → 6pt → one facts line → 14pt → capsule button + one or two black-30% square keys. No discs, no tiles.
- Good for: the head of a detail page (full form) or one featured item (short form).
- One hue card per screen, always tied to a real item and its poster hue. Not for banners, promos or section backgrounds.

**Bottom Drawer**
- Screen width minus 16pt, `#17171A`, top corners 30pt, running off the bottom edge. A 38×5pt `#3D3C41` handle 9pt from the top; a header row of glyph · 15pt 800 centred title · glyph in Ink 3; then one compact media row (96pt thumbnail, 15pt title, Caps Label, trailing count pill).
- Good for: a peek at what comes next under a focus screen.

**Search / Text Field** (not in the reference): a 46pt `#17171A` capsule, 16pt Ink 3 magnifier, 15pt 500 Ink 3 placeholder. No border, no focus ring.

### Navigation

**Overview Header** (tab-root screens): Page Title 32pt 800 at the 20pt margin with a 13pt 500 Ink 3 subtitle 2pt below; one 40pt small disc at the trailing edge.

**Centred Header** (pushed or modal screens): a 38pt small disc at each end (16pt margins) and, between them, an 18pt 800 title over a 12pt 500 Ink 3 summary ("6 items · 25 min").

**Tab Capsule**
- A floating `#17171A` capsule centred at the bottom, 6pt padding, with a 1pt white-8% edge (the only stroke in the system). Slots 64×44pt, 6pt apart; each holds an 18pt filled glyph. Selected: a `#3D3C41` capsule filling the slot, white glyph. Others: Ink 3 glyph, no fill.
- Its bottom edge is 26pt above the screen's bottom edge (14pt on a phone with no home indicator). Behind it, pinned to the bottom, a 144pt-tall fade: transparent at the top, solid black from its midpoint down — rows must not be readable beside or below the capsule.
- The reference has three glyph-only tabs. For four or five, narrow the slots to 52pt. If labels are required, put a 10pt 700 label 2pt under each glyph in a 50pt-tall slot; keep the capsule.
- Glyphs: fill only solid shapes (house, flag, person, stack, bars); leave open shapes stroked at 2.5.

**Floating Action** (not in the reference): a 56pt white disc with a black 22pt heavy glyph, on the tab capsule's centre line, 20pt from the trailing edge. No shadow. It counts as the screen's white disc.

## 5. Layout Principles

### Spacing System
- Base unit 2pt; common steps 4, 6, 8, 10, 12, 14, 16, 20, 24.
- Raised surfaces (now bar, hue card, step lists) are inset **12pt**; bare text and charts sit on a **20pt** margin; a stage poster and bottom drawer are inset 8pt.
- Between blocks: 12–24pt. Section head → its content: 12–14pt.

### Screen Archetypes
The reference shows four shapes. Map a screen onto the nearest one, then swap blocks as the product needs.
1. **Focus deck** — stage poster → centred title + caps line → rail with times → part navigator → dotted slider + square keys → disc row → bottom drawer. One item being done right now.
2. **Queue** — now bar → centred header → media rows (first one on the sheet, tagged) → tab capsule over a fade.
3. **Summary** — overview header → hero figure → bar chart → two stat tiles → section head → tally rows → tab capsule.
4. **Item page** — now bar → hue card → section head with count → one rail → step rows.

### A Typical Home Screen
For "summary number + small chart + quick actions + recent list + tabs", top to bottom:
1. Overview header: Page Title with a date subtitle, one small disc (calendar / profile) at the right.
2. Hero figure with units; directly under it the 7-bar chart *or* a full-width tally rail (not both).
3. The featured item — what is next or in progress: a hue card in its short form (title, facts line, capsule button + one or two square keys), or a now bar if it is merely ongoing. This block is the screen's colour.
4. Two stat tiles.
5. Quick actions, if not already in the hue card: a row of square keys with captions, or a dotted slider plus keys.
6. Section head with count → 2–4 media rows (or tally rows) of recent items, the first on the sheet. Let the list run under the tab capsule's fade.
7. Tab capsule floating at the bottom; a floating action disc beside it only if adding is the core verb.

Not every block is needed. The first viewport must show the recent list's head and at least one whole row above the tab capsule — on an 850pt-tall phone that means the compact chart, the short hue card, and either the stat tiles *or* the quick-action row, not both. Keep at least one poster or hue card on every screen.

### Whitespace Philosophy
- **Black is the gap.** Blocks are separated by black space, never by rules.
- **Full, not airy.** If a screen ends half-way, add the next most useful block rather than stretching anything.
- **One raised thing per group.** In a list only the current row is on the sheet; a column of identical grey cards is not this style.

### Border Radius Scale
5pt badge · 7–10pt thumbnails · 13pt keys and setting tiles · 16–20pt current rows and the now bar · 22pt stat tiles · 24pt stage poster · 30pt hue card and drawer · capsules and circles for controls. All continuous corners; nothing is square.

## 6. Depth & Elevation

| Level | Treatment | Use |
|-------|-----------|-----|
| Page | `#000000` | Everything bare: titles, charts, ordinary rows |
| Sheet | `#17171A` fill | Current row, now bar, stat tiles, slider, drawer, tab capsule |
| Key | `#2E2E31` fill | Discs, square keys, resting bars |
| Lift | `#3D3C41` fill | Selected tab, unreached rail |
| Accent | `#FFFFFF` fill | Primary disc, capsule button, reached rail, current bar, done check |

No shadows, glows, blurs or glass. No borders or dividers — the tab capsule's 1pt white-8% edge is the single exception. The only gradients are inside posters, the hue card, and the fade behind the tab capsule. Sheets and menus are `#17171A` panels with 30pt top corners over a black 50% scrim.

## 7. Do's and Don'ts

### Do
- Paint the page `#000000` and lift only current things onto `#17171A`
- Make white the accent: at most one large white disc or capsule per screen (a browsing screen may have none), plus white for reached/current/done data
- Set names and numbers at 700–800; keep metadata at 500–600 in `#77767B`
- Show progress as a notched rail, with the count in type beside it
- Give every item a flat 16:9 poster and let posters and one hue card carry all colour
- Fill the screen with four to six blocks; float navigation in the tab capsule

### Don't
- Don't add an accent hue to the chrome — no coloured buttons, links, icons, chart bars or status text
- Don't use shadows, strokes, dividers, glass or gradients on controls and sheets
- Don't put every row or block on a card; don't nest a sheet inside a sheet
- Don't draw a ring, gauge, donut or continuous progress bar where a rail fits
- Don't flood more than one card with hue, and never with a colour that isn't the item's own
- Don't leave a screen without any poster or hue card — all-grey screens miss the style

## 8. Responsive Behavior

- **Widths**: 393–402pt is the reference. On 375pt drop a list's last row rather than shrinking type; on 430pt+ open block gaps to 20–24pt and raise the tallest bar to 150pt.
- **Touch targets**: discs and keys are ≥38pt drawn with a 44pt hit area; rows are full-width taps.
- **Safe areas**: black runs under the status bar and home indicator; the first block starts 4–8pt below the top inset; status bar content is light.

## 9. Agent Prompt Guide

### Quick Color Reference
- Page `#000000` · Sheet `#17171A` · Key `#2E2E31` · Lift `#3D3C41`
- Text `#FFFFFF` / `#B8B7BC` / `#77767B`
- Accent: `#FFFFFF` with `#000000` content
- Poster grounds: `#E8452C→#B8220F` · `#243272→#121A44` · `#2F7479→#194449` · `#F6CF55→#EBA736` · `#7C5CF2→#4428A8` · `#EFE8DC→#D8CDBB` · `#F497AE→#E2648A`
- Hue card: `#E23A22 → #A8200F (52%) → #3E1512`, controls black 26–30%
- Badge: black 72%

### Example Component Prompts
- "Build a summary screen on `#000000` with 20pt margins: a 32pt heavy white title with a 13pt medium `#77767B` subtitle and a 40pt `#2E2E31` disc at the right. A hero figure '23' 64pt heavy white + 'km' 24pt heavy `#B8B7BC`. Seven bars 34pt wide, 11pt radius, `#2E2E31`, tallest 112pt, today's bar white; value above and weekday letter below in 11.5pt bold `#77767B` (white for today). Two `#17171A` tiles, 22pt radius, 116pt tall: caps label 10.5pt bold `#77767B` +0.7 tracking, figure 30pt heavy with a 14pt bold `#B8B7BC` unit, and a row of seven 9pt white dots at the bottom."

### Iteration Guide
1. The page is `#000000`; only current things are on `#17171A` — if most of the screen is grey cards, strip them back to bare rows
2. Count the hues in the chrome: zero. Colour lives in posters and one hue card
3. Count the posters: at least one per screen, 16:9, flat, with a big simple motif
4. White marks the one action and the current/done data — a white disc or capsule, the reached rail, today's bar
5. Names and numbers are Heavy/Bold; small labels are 10.5pt bold capitals in `#77767B`
6. Progress is a notched rail with its count in type — no rings, no continuous bars
7. Controls are discs, 46pt square keys and capsules in `#2E2E31`; nothing has a shadow or a border
8. The screen is full to the bottom and navigation floats in a small capsule over a fade


---

# Additional theme: Ivory Tide

---
version: alpha
name: Ivory Tide
description: "A voice-first iOS style: warm ivory paper, left-aligned transitional-serif sentences as the only content, and a soft vertical 'tide' of colour rising from the bottom edge that tells you the conversation state — powder blue while listening, terracotta blush while speaking, sand at rest. One floating white three-button capsule sits on the tide with a single solid ink circle in the middle. No cards, no icons in content, no colour anywhere but the tide."
colors:
  primary: "#1F1E1B"
  tide-listening: "#BFD3EA"
  tide-listening-deep: "#9DB9DC"
  tide-speaking: "#E9A48E"
  tide-speaking-deep: "#DE8C73"
  tide-idle: "#E6D7B8"
  tide-idle-deep: "#D9C59C"
  light:
    paper: "#FAF8F3"
    capsule-shell: "rgba(255,255,255,0.42)"
    capsule-button: "#FFFFFF"
    hairline: "#E9E5DC"
    ink: "#1F1E1B"
    reply: "#6B675F"
    secondary: "#8A867E"
    tertiary: "#B3AEA5"
    glyph: "#76726A"
  dark:
    paper: "#17161A"
    capsule-shell: "rgba(255,255,255,0.08)"
    capsule-button: "#2A2928"
    hairline: "#2C2A27"
    ink: "#F2EEE6"
    reply: "#B4AEA3"
    secondary: "#8F8A81"
    tertiary: "#5F5B55"
    glyph: "#A29D94"
typography:
  prompt: { fontFamily: New York, fontSize: 25px, fontWeight: 600, lineHeight: 1.2, letterSpacing: -0.3px }
  page-title: { fontFamily: New York, fontSize: 32px, fontWeight: 600, lineHeight: 1.12, letterSpacing: -0.5px }
  summary-sentence: { fontFamily: New York, fontSize: 27px, fontWeight: 600, lineHeight: 1.3, letterSpacing: -0.3px }
  transcript-you: { fontFamily: New York, fontSize: 23px, fontWeight: 600, lineHeight: 1.35, letterSpacing: -0.2px }
  transcript-reply: { fontFamily: New York, fontSize: 22px, fontWeight: 400, lineHeight: 1.38, letterSpacing: -0.2px }
  thread-title: { fontFamily: New York, fontSize: 20px, fontWeight: 500, lineHeight: 1.25 }
  list-line: { fontFamily: New York, fontSize: 19px, fontWeight: 500, lineHeight: 1.3 }
  aside: { fontFamily: New York, fontSize: 17px, fontWeight: 400, lineHeight: 1.35 }
  label: { fontFamily: SF Pro, fontSize: 15.5px, fontWeight: 400, lineHeight: 1.2 }
  status-caption: { fontFamily: SF Pro, fontSize: 15px, fontWeight: 400, lineHeight: 1.2 }
  meta: { fontFamily: SF Pro, fontSize: 13.5px, fontWeight: 400, lineHeight: 1.3 }
  chart-label: { fontFamily: SF Pro, fontSize: 12.5px, fontWeight: 400, lineHeight: 1.2 }
rounded:
  none: 0px
  sliver: 9999px
  bar: 10px
  capsule: 9999px
  circle: 9999px
spacing:
  page-margin: 26px
  prompt-gap: 22px
  row-pad: 18px
  caption-to-capsule: 18px
  capsule-bottom: 18px
  capsule-button: 66px
  capsule-gap: 22px
  capsule-inset: 5px
---

# Design System: Ivory Tide (iOS)

All dimensions are iOS points (the front matter writes them as `px`; 1px = 1pt). The reference device is a 402pt-wide iPhone 17 Pro. The example product is **Murmur**, a voice-first thinking companion; the style transfers to any product whose core act is a conversation.

## 1. Visual Theme & Atmosphere

Ivory Tide is a sheet of warm ivory paper (`#FAF8F3`) with sentences on it. The sentences are set in a transitional serif (New York, semibold), left-aligned on a single 26pt margin, large enough (22–27pt) to be read from arm's length while walking. There are no cards, no panels, no icons inside the content, no avatars. The top of every screen is nothing but paper and type.

The bottom third is where the colour lives: the **tide**. A soft vertical gradient rises from the bottom edge — transparent at its crest, fully saturated at the home indicator — with a blurred, deeper elliptical swell sitting under it so the colour feels like light rather than a fill. The tide is not decoration; it is state. **Powder blue** (`#BFD3EA`) means the app is listening, **terracotta blush** (`#E9A48E`) means it is speaking, **sand** (`#E6D7B8`) means at rest / browsing. The tide's height also carries weight: ~45% of the screen on the conversation surfaces, 12–20% on the browsing surfaces, where it is only a warm horizon.

Floating on the tide is the **capsule**: a translucent white shell holding three 66pt circles — two white side buttons with hairline-thin glyphs (plus, close) and one solid ink circle in the middle carrying the single primary action (send arrow, stop square, waveform). One tiny grey grotesk caption sits 18pt above it and narrates the state in plain words: "Ready and listening", "Tap anywhere to interrupt".

The mood is unhurried and intimate: a notebook you speak into at dawn. Every screen breathes; the empty ivory between the last sentence and the crest of the tide is part of the design.

**Key Characteristics:**
- One flat ivory paper (`#FAF8F3`) edge to edge; nothing sits in a container except the capsule
- Content is serif sentences only — semibold for what *you* say, regular and lighter (`#6B675F`) for what the app says
- SF Pro appears only in small UI: captions, meta, filters, chart labels — never larger than 16pt
- The tide is the only colour, and its hue is the conversation state (blue / blush / sand)
- Exactly one solid ink (`#1F1E1B`) circle per screen — the primary action
- Bare line glyphs in a top bar, 19pt, warm grey, no backgrounds
- Hairlines (`#E9E5DC`) close list rows; a 3pt tide-coloured sliver marks each row's outcome
- 26pt page margin everywhere, no exceptions

## 2. Color Palette & Roles

### Primary
- **Ink** (`#1F1E1B`): the record/send/stop circle, the "you" voice in transcripts, titles. It is a warm near-black — never `#000000`.

### Tide (state colour — never used for anything but the tide and its data echoes)

| State | Crest → base | Deep swell | Where |
|-------|--------------|------------|-------|
| Listening | `#BFD3EA` | `#9DB9DC` | Voice home, live conversation awaiting you |
| Speaking | `#E9A48E` | `#DE8C73` | Live conversation while the app talks |
| Idle / sand | `#E6D7B8` | `#D9C59C` | Lists, summaries, settings |

Tide echoes: the 3pt sliver on a list row, a chart bar, a 7pt thread dot. Each echo uses the same crest→deep pairing as a top-to-bottom gradient. Outcome mapping in lists: **plan = blue, draft = blush, reminder = sand.**

### Canvas & Surfaces (Light)
- **Ivory Paper** (`#FAF8F3`): the only background.
- **Capsule Shell** (white @ 42% + 1pt white @ 70% stroke): the floating control bed; reads pale grey-blue over a blue tide, pale peach over blush.
- **Capsule Button** (`#FFFFFF`): side circles and the compact "New conversation" pill.
- **Hairline** (`#E9E5DC`): 1pt row separators and the chart baseline.

### Canvas & Surfaces (Dark)
- **Night Paper** (`#17161A`): soft ink-black with no blue cast.
- **Capsule Shell** (white @ 8%), **Capsule Button** (`#2A2928`), **Hairline** (`#2C2A27`).
- Tide hues stay the same but render at 70% opacity so they glow rather than flood. The primary circle inverts to Ivory `#F2EEE6` with an ink glyph.

### Text
- **Ink** (`#1F1E1B` / dark `#F2EEE6`): titles, prompts, your words, values, the active filter.
- **Reply** (`#6B675F` / dark `#B4AEA3`): the app's own words in transcripts and summary sentences — one quiet step below ink.
- **Secondary** (`#8A867E` / dark `#8F8A81`): status caption, meta lines, inactive filters, asides.
- **Tertiary** (`#B3AEA5` / dark `#5F5B55`): counts, chart labels, unpicked prompts.
- **Glyph** (`#76726A` / dark `#A29D94`): top-bar line icons.

### Semantic
- **Error**: a plain serif sentence in Ink, the tide falls to sand. No red.
- **Success**: the outcome sliver appears on the row. No green, no checkmarks.

## 3. Typography Rules

### Font Family
- **Voice (content)**: `New York` — `Font.system(size:weight:design: .serif)`. Semibold for your words and prompts, Medium for list lines, Regular for the app's replies and asides.
- **UI (chrome)**: `SF Pro` — captions, meta, filters, chart labels only.
- **Numbers**: SF Pro with `.monospacedDigit()` in meta, timers and chart labels. Numbers inside a serif sentence stay serif.

### Hierarchy

| Role | Font | Size | Weight | Colour | Line Height | Tracking |
|------|------|------|--------|--------|-------------|----------|
| Page Title | New York | 32pt | 600 | Ink | 1.12 | −0.5pt |
| Summary Sentence | New York | 27pt | 600 | Reply, key phrases Ink | 1.3 | −0.3pt |
| Prompt | New York | 25pt | 600 | Ink | 1.2 | −0.3pt |
| Transcript — you | New York | 23pt | 600 | Ink | 1.35 | −0.2pt |
| Transcript — app | New York | 22pt | 400 | Reply | 1.38 | −0.2pt |
| Thread Title | New York | 20pt | 500 | Ink | 1.25 | 0 |
| List Line | New York | 19pt | 500 | Ink | 1.3 | 0 |
| Aside | New York | 17pt | 400 | Secondary | 1.35 | 0 |
| Filter / Label | SF Pro | 15.5pt | 400 / 600 active | Secondary / Ink | 1.2 | 0 |
| Status Caption | SF Pro | 15pt | 400 | Secondary | 1.2 | 0 |
| Bar Title | SF Pro | 15pt | 600 + 12.5pt timer | Ink / Secondary | 1.2 | 0 |
| Meta | SF Pro | 13.5pt | 400 | Secondary / Tertiary | 1.3 | 0 |
| Chart Label | SF Pro | 12.5pt | 400 (current 600 Ink) | Tertiary | 1.2 | 0 |

### Principles
- **The serif is the voice, the grotesk is the stagehand.** Anything a human or the app *says* is serif; anything that labels the interface is small SF Pro.
- **Weight separates speakers.** You are semibold ink; the app is regular reply-grey. No bubbles, no names.
- **Emphasis by ink, not by colour.** In a summary sentence, the facts step up from Reply to Ink; nothing is ever coloured text.
- **Sentence case, always.** No caps eyebrows, no letter-spaced labels.
- **Left-aligned, always** — except the status caption and the capsule, which are centred on the tide.

## 4. Component Stylings

### The Capsule (primary control)
- Shell: capsule, 5pt inset, white @ 42% fill, 1pt white @ 70% stroke, shadow `#3A4250` @ 10%, radius 18, y 8
- Three 66pt circles, 22pt apart
- Side circles: `#FFFFFF`, glyph 21pt **light** weight in Ink (`plus`, `xmark`), micro-shadow black @ 5% radius 3
- Centre circle: solid Ink, glyph 16–18pt medium in white — `arrow.up` (send), `stop.fill` (interrupt), `waveform` (start)
- Sits 18pt above the home-indicator safe area, horizontally centred
- Only one capsule per screen; the centre circle is the only ink-filled shape on the screen

### Compact Pill (browsing screens)
- White capsule, 5pt inset, 44pt ink circle with a `waveform` glyph + 16pt medium label "New conversation"
- Same soft shadow (`#3A3020` @ 10%); floats on a low sand tide

### Status Caption
- SF Pro 15pt regular, Secondary, centred, 18pt above the capsule. Plain present-tense words; no ellipsis animations, no emoji.

### Top Bar
- 48pt tall, no background, two 19pt regular line glyphs in 44pt hit areas, outer edge at the page margin
- Optional centre: a 15pt semibold title with a 12.5pt monospaced timer under it, or a 15pt medium date range in Secondary
- Home uses `clock.arrow.circlepath` (history) and `slider.horizontal.3` (settings); pushed screens `chevron.left`; the live conversation `chevron.down`

### Prompt Stack
- 2–4 serif prompts, 25pt semibold, 22pt apart, starting 34pt below the top bar
- Tapping one dims the others to Tertiary and opens the conversation
- An optional one-line aside in 17pt regular Secondary 30pt below the stack

### Conversation Row
- 3pt full-round sliver on the left, tide crest→deep gradient for the outcome, 14pt gap
- Serif list line 19pt medium Ink, up to 2 lines
- Meta 13.5pt Secondary: `Today · 6 min · Plan`, monospaced digits
- 18pt vertical padding, 1pt hairline at the bottom, full-width tap target, no chevron

### Filter Row
- Plain words 22pt apart, 15.5pt; active = semibold Ink with a 1.5pt ink underline; inactive = regular Secondary. No pills, no segmented control.

### Data
- **Sentence first.** A summary screen opens with one 27pt serif sentence that states the result in words, key numbers stepping up to Ink.
- **Tide bars.** Seven rounded (10pt continuous) bars, 12pt gaps, filled with a vertical tide gradient (crest @ 25% → deep @ 90%). The current day uses the blush tide; every other day the listening blue. Value above in 12pt monospaced Tertiary, day letter below; current day both semibold Ink.
- **Threads.** Ranked serif rows (20pt medium) with a 7pt tide-coloured dot leading and a `7×` count trailing in Tertiary.

### Transcript
- Turns stacked 22pt apart on the page margin; your turns 23pt semibold Ink, replies 22pt regular Reply, +5pt line spacing
- The scroll view is masked so text fades out between 62% and 82% of the height — sentences sink into the tide instead of hitting a hard edge
- Tapping anywhere toggles speaking ↔ listening; the tide cross-fades hue over 0.6s

## 5. Layout Principles

### Spacing System
- Page margin 26pt; prompt gap 22pt; row padding 18pt; section gap 26–38pt; caption→capsule 18pt; capsule bottom 18pt.

### Screen Archetypes
- **Voice surface** (home, live conversation): top bar → serif content → open ivory → tide (44–46%) → caption → capsule.
- **Browsing surface** (history, summaries): top bar → serif page title → SF meta line → filter row → hairline rows → low sand tide (12–20%) with compact pill or nothing.

### Whitespace Philosophy
The empty paper between the content and the crest is intentional. Never fill it with suggestions, chips, banners or illustrations. If the screen feels empty, make the type bigger, not the content denser.

### Border Radius Scale
- 0 for everything on paper (there are no boxes); 3pt round slivers; 10pt continuous on chart bars; full capsules and circles for controls.

## 6. Depth & Elevation

| Level | Treatment | Use |
|-------|-----------|-----|
| 0 | Flat paper | All content |
| Tide | Gradient + blurred 20pt elliptical swell | State light behind controls |
| 1 | Shadow @ 5%, radius 3, y 1 | Side circles inside the capsule |
| 2 | Shadow @ 10%, radius 16–18, y 6–8 | The capsule and compact pill |

### Motion
- Screen changes: 0.35s ease-in-out cross-fade.
- Tide hue: 0.6s ease-in-out, never a hard cut. While listening the deep swell may breathe ±4% in height on a 4s loop.
- Buttons: 0.6 opacity on press, no scale bounce.

## 7. Do's and Don'ts

### Do
- Let serif sentences be the whole interface
- Use tide hue to mean state, and keep the mapping identical everywhere
- Keep exactly one ink circle per screen
- Fade content into the tide with a mask
- Write captions as short human sentences

### Don't
- Don't put content in cards, bubbles or grouped lists
- Don't colour text, glyphs or buttons with tide hues
- Don't use purple, neon, or saturated gradients — the tide is pastel and soft
- Don't add avatars, emoji or illustrations
- Don't use SF Pro above 16pt or the serif below 17pt
- Don't let the tide climb past half the screen

## 8. Responsive Behavior

### Device Sizes
- 375–440pt wide: margin stays 26pt; prompt size scales 23–26pt; tide height is a proportion of the screen, so it keeps its feel on every phone.

### Dynamic Type
- Serif roles scale with `.title`/`.title2`; above AX2, prompts wrap freely and the tide drops to 30% to keep content above the capsule.

### Touch Targets
- Capsule circles 66pt; glyphs 44pt hit areas; list rows full width.

### Safe Area Handling
- Paper and tide extend under the status bar and home indicator; the capsule respects the bottom safe area plus 18pt.

## 9. Agent Prompt Guide

### Quick Color Reference
- Paper `#FAF8F3` · Ink `#1F1E1B` · Reply `#6B675F` · Secondary `#8A867E` · Tertiary `#B3AEA5` · Hairline `#E9E5DC`
- Tide listening `#BFD3EA`/`#9DB9DC` · speaking `#E9A48E`/`#DE8C73` · idle `#E6D7B8`/`#D9C59C`

### Example Component Prompts
- "Voice home on ivory `#FAF8F3`: three left-aligned New York semibold 25pt prompts 22pt apart at a 26pt margin; a powder-blue tide filling the bottom 46%; 'Ready and listening' in 15pt grey SF Pro above a translucent white capsule of three 66pt circles — white plus, solid ink send, white close."
- "History list: 32pt serif title, 15pt grey meta, a plain-word filter row with an ink underline, rows with a 3pt tide-coloured sliver, 19pt serif line, 13.5pt meta and a hairline below."
- "Live transcript: your turns 23pt semibold ink, replies 22pt regular `#6B675F`, fading into a terracotta tide; caption 'Tap anywhere to interrupt' above the capsule with a stop square."

### Iteration Guide
1. If it looks like a chat app, remove the bubbles and names — weight alone separates speakers.
2. If it looks loud, lower the tide and desaturate it toward the crest.
3. If it looks empty, enlarge the serif; never add a card.
4. If two things are ink-filled, demote one to a white circle.


---

# Additional theme: Coral Cadence

---
version: alpha
name: Coral Cadence
description: "A humane fitness-pacing iOS style: warm alabaster canvas, crisp white 20pt cards on a whisper shadow, big friendly bold titles, one warm coral for effort and action, one sage-mint for the healthy zone, and a soft periwinkle reserved for the dashed 'log something' card. Data is drawn as a smooth ribbon — the optimal band — with a single coral dot for where you are today."
colors:
  primary: "#FF5A36"
  zone: "#34C789"
  log: "#6E7BEA"
  light:
    canvas: "#F7F5F2"
    card: "#FFFFFF"
    well: "#EFEDEA"
    hairline: "#E8E4DE"
    coral-tint: "#FFE9E2"
    zone-tint: "#E2F6EC"
    ink: "#141414"
    text: "#2B2A28"
    secondary: "#77736D"
    tertiary: "#ABA69F"
    tab-rest: "#C9C6C1"
  dark:
    canvas: "#141312"
    card: "#1F1E1C"
    well: "#2A2826"
    hairline: "#33312E"
    coral-tint: "#3A231C"
    zone-tint: "#16301F"
    ink: "#F6F3EE"
    text: "#E2DED8"
    secondary: "#9E9991"
    tertiary: "#6C6862"
    tab-rest: "#4A4743"
  zones:
    z1: "#BFE9D3"
    z2: "#34C789"
    z3: "#FFC56B"
    z4: "#FF8A5B"
    z5: "#FF5A36"
typography:
  large-title: { fontFamily: SF Pro Rounded, fontSize: 34px, fontWeight: 700, lineHeight: 1.1, letterSpacing: -0.4px }
  hero-figure: { fontFamily: SF Pro Rounded, fontSize: 44px, fontWeight: 700, lineHeight: 1.0, letterSpacing: -1px }
  headline: { fontFamily: SF Pro Rounded, fontSize: 24px, fontWeight: 700, lineHeight: 1.15 }
  section-head: { fontFamily: SF Pro Rounded, fontSize: 20px, fontWeight: 700, lineHeight: 1.2 }
  card-title: { fontFamily: SF Pro Rounded, fontSize: 17px, fontWeight: 600, lineHeight: 1.25 }
  body: { fontFamily: SF Pro, fontSize: 17px, fontWeight: 400, lineHeight: 1.35 }
  button: { fontFamily: SF Pro Rounded, fontSize: 17px, fontWeight: 600, lineHeight: 1.2 }
  metric: { fontFamily: SF Pro Rounded, fontSize: 22px, fontWeight: 700, lineHeight: 1.1 }
  meta: { fontFamily: SF Pro, fontSize: 15px, fontWeight: 400, lineHeight: 1.3 }
  caption: { fontFamily: SF Pro, fontSize: 13px, fontWeight: 500, lineHeight: 1.25 }
  tab-label: { fontFamily: SF Pro, fontSize: 11px, fontWeight: 600, lineHeight: 1.1 }
  badge: { fontFamily: SF Pro, fontSize: 11px, fontWeight: 700, lineHeight: 1.0, letterSpacing: 0.4px }
rounded:
  bar: 4px
  chip: 10px
  icon-button: 16px
  card: 20px
  hero-card: 24px
  full: 9999px
spacing:
  page-margin: 20px
  card-padding: 18px
  card-gap: 14px
  section-gap: 28px
  icon-button: 44px
  cta-height: 54px
  tab-bar-height: 64px
---

# Design System: Coral Cadence (iOS)

All dimensions are iOS points (1px = 1pt in the front matter). Reference device: iPhone 17 Pro, 402pt wide. The example product is **Pacer**, a humane running / cycling / recovery companion — but everything below is the style, transferable to any wellbeing, habit or health product.

## 1. Visual Theme & Atmosphere

Coral Cadence feels like a kind coach: warm, plain-spoken, generous with space, never shouting. The page is a warm alabaster (`#F7F5F2`) — not stark white, not grey — and content sits on it in crisp **pure-white cards** with a 20pt continuous radius and a shadow so soft you notice it only as a lift. Titles are big, bold and friendly (SF Pro Rounded 700); body copy is plain SF Pro at a comfortable 17pt.

Colour is spent like a budget. **Coral** (`#FF5A36`) means *effort and action*: the one primary capsule button, the "you are here" dot on the activity ribbon, duration pills, the current bar. **Sage-mint** (`#34C789`) means *the healthy zone*: the optimal band on every chart, the readiness ring, "in your sweet spot" status. A soft **periwinkle** (`#6E7BEA`) appears in exactly one place — the dashed "Anything to add?" log card — so the user always knows where to add their own input. Everything else is warm ink and warm greys.

The signature graphic is the **Activity Path ribbon**: a smooth, wide, translucent sage band that drifts across a white card showing the range of effort that is right for you, with a thin ink line for what you actually did and a coral dot with a white ring marking today. It replaces gauges, scores and streak flames — progress is a place you walk, not a number you chase.

The chrome is light iOS: a large left-aligned title, then on the right a row of **grey squircle icon buttons** (44pt, `#EFEDEA`, 16pt radius) ending in a **peach avatar disc** (coral-tint fill, coral person glyph). At the bottom, a four-tab bar with *filled* glyphs: active tab in ink with a semibold label, resting tabs in a pale warm grey.

**Key Characteristics:**
- Warm alabaster canvas `#F7F5F2`; white cards with 20pt continuous radius and a whisper shadow (black 5%, y 4, blur 16)
- Large Title 34pt SF Pro Rounded Bold, left-aligned, sharing the row with grey squircle icon buttons and a peach avatar disc
- One coral capsule CTA per screen (54pt tall, full width, white 17pt semibold label)
- Sage-mint optimal band as the backbone of every chart; coral dot = today/you
- The dashed log card: 1.5pt dashed `#D5D1CB` border, 20pt radius, periwinkle title, grey subtitle, chevron
- Black capsule "NEW" badges (11pt bold white, letter-spaced) — the only all-caps text
- Filled-glyph tab bar, ink active / `#C9C6C1` resting, 11pt semibold labels
- No illustrations of characters, no mascots, no confetti; visuals are SF Symbols and drawn data

## 2. Color Palette & Roles

### Accents
- **Coral** (`#FF5A36`, same in dark): primary action fill, today's dot, duration pills (as text on Coral Tint), the current bar, Zone 5.
- **Sage Zone** (`#34C789`): the optimal band (at 22–28% opacity for fills, 100% for its edge stroke), readiness ring, "in range" status text, Zone 2.
- **Periwinkle Log** (`#6E7BEA`): only the title of the dashed log card and its tiny dotted glyph.

### Surfaces (Light / Dark)
- **Canvas** `#F7F5F2` / `#141312` — every screen background.
- **Card** `#FFFFFF` / `#1F1E1C` — all content containers.
- **Well** `#EFEDEA` / `#2A2826` — icon buttons, segmented-control track, inactive chips, progress tracks.
- **Hairline** `#E8E4DE` / `#33312E` — table rows inside cards, chart gridlines.
- **Coral Tint** `#FFE9E2` / `#3A231C` — avatar disc, duration pills, selected chip.
- **Zone Tint** `#E2F6EC` / `#16301F` — the advice/encouragement card (the source's mint info card).

### Text
- **Ink** `#141414` / `#F6F3EE` — titles, figures, card titles.
- **Text** `#2B2A28` / `#E2DED8` — body, row labels.
- **Secondary** `#77736D` / `#9E9991` — subtitles, units, metadata.
- **Tertiary** `#ABA69F` / `#6C6862` — chart axes, timestamps, footnotes.

### Heart-rate Zones (warm ramp, cool-to-hot)
| Zone | Name | Colour |
|------|------|--------|
| Z1 | Easy | `#BFE9D3` |
| Z2 | Steady | `#34C789` |
| Z3 | Tempo | `#FFC56B` |
| Z4 | Threshold | `#FF8A5B` |
| Z5 | Max | `#FF5A36` |

### Semantic
- Success / in range: Sage text + `checkmark.circle.fill`.
- Caution / overreaching: Coral text, never red.
- Destructive: system red only inside confirmation sheets.

## 3. Typography Rules

### Font Family
- **Display & numbers**: SF Pro Rounded (`.system(size:weight:design: .rounded)`) — titles, card titles, figures, buttons.
- **Reading text**: SF Pro default — body, meta, captions, tab labels.
- Tabular digits (`.monospacedDigit()`) on splits tables and any aligned column.

### Hierarchy
| Role | Size | Weight | Colour | Notes |
|------|------|--------|--------|-------|
| Large Title | 34 | 700 R | Ink | −0.4 tracking, top-left under the status bar |
| Hero Figure | 44 | 700 R | Ink | One per screen; unit at 17 Secondary |
| Headline | 24 | 700 R | Ink | Hero card statement ("In your sweet spot") |
| Section Head | 20 | 700 R | Ink | Above card groups; optional trailing "See all ›" in Coral 15 |
| Card Title | 17 | 600 R | Ink | |
| Body | 17 | 400 | Text | 1.35 line height |
| Metric | 22 | 700 R | Ink | Inside tiles, unit 13 Secondary |
| Button | 17 | 600 R | White on Coral | |
| Meta | 15 | 400 | Secondary | |
| Caption | 13 | 500 | Secondary/Tertiary | Chart labels, tile labels |
| Tab Label | 11 | 600 | Ink / Tab Rest | |
| Badge | 11 | 700 | White on Ink | Only all-caps text ("NEW") |

### Principles
- Friendly, not cute: rounded display, plain reading face.
- Title Case for screen titles and buttons ("Start Tempo Run"), sentence case for everything else.
- Make importance with size and weight, then colour; coral text only for links and pills.

## 4. Component Stylings

### Buttons
**Coral Capsule (primary)** — 54pt tall, full width inside its card or page margin, Coral fill, white 17pt semibold rounded label, optional leading SF Symbol. Pressed: scale 0.97 + opacity 0.9. One per screen.

**Squircle Icon Button** — 44×44, Well fill, 16pt continuous radius, 18pt semibold Ink glyph. Used in the title row (calendar, filter, plus).

**Avatar Disc** — 44pt circle, Coral Tint fill, `person.fill` 20pt Coral. Always the last item of the title row.

**Text Link** — Coral 15pt medium + `chevron.right` 12pt semibold.

### Cards
- **Content Card**: white, 20pt radius, 18pt padding, shadow black 5% y4 blur16. No border in light; 1pt Hairline border in dark (shadows vanish).
- **Hero Card**: same with 24pt radius and 20pt padding; holds the Activity Path ribbon.
- **Zone Advice Card**: Zone Tint fill, no shadow, centred SF Symbol (28pt Ink) above a 17pt semibold title and 15pt Text body — the calm "here is what to do" card.
- **Dashed Log Card**: transparent, 1.5pt dashed `#D5D1CB` (dash 6, gap 5), 20pt radius; left a 3-dot glyph in Periwinkle, title Periwinkle 17pt semibold, subtitle Secondary 15pt, trailing chevron Tertiary.

### Pills & Badges
- **Duration Pill**: Coral Tint capsule, Coral 13pt semibold text with `timer` glyph, 6×10 padding.
- **NEW Badge**: Ink capsule, white 11pt bold, tracking 0.4, 4×8 padding.
- **Filter Chip**: 34pt capsule; inactive Well + Text, active Ink + white.

### Data
- **Activity Path Ribbon**: a smooth Catmull-style curve band (sage 24% fill, 1.5pt sage edges top & bottom at 60%), actual-effort line 2.5pt Ink with round caps, today's dot 14pt Coral with 3pt white ring and a soft coral halo (Coral 20%, 28pt).
- **Zone Mini-bar**: 6pt-tall capsule split into five zone segments proportional to time.
- **Zone Bar Chart**: five vertical rounded bars (6pt corners) in zone colours, minutes above in Caption Ink, zone names below in Tertiary.
- **Mix Bar**: horizontal 10pt capsule, Well track, fill per activity (Coral run, Sage ride, `#FFC56B` walk, Periwinkle yoga).
- **Week Dots**: 7 circles 28pt; done = Sage fill + white check, rest day = Well, today = Coral ring.
- Gridlines Hairline 1pt dashed; axis labels Caption Tertiary.

### Lists inside cards
Rows 48pt, Text label left, Ink semibold value right (tabular), 1pt Hairline between rows inset 0 within the card padding; the fastest split's value is Coral.

### Navigation
- **Title row**: Large Title left, icon buttons + avatar right, 8pt gaps, sits 8pt below the status bar; no navigation bar background.
- **Pushed screen**: 44pt circular Card button with `chevron.left` (Ink, semibold 17) top-left, matching circular share button top-right; title as Headline below.
- **Tab bar**: 4 items (Today `heart.fill`, Sessions `figure.run`, Trends `chart.xyaxis.line`, Profile/Insights `square.grid.2x2.fill`), filled glyphs 24pt, labels 11pt semibold; canvas-coloured background with a top Hairline and an 8% fade.

## 5. Layout Principles
- Page margin 20pt; card gap 14pt; section gap 28pt.
- Cover rhythm: title row → greeting line (Meta) → hero ribbon card → today's session card with CTA → 2-up biometric tiles → dashed log card.
- Tiles in grids of 2 with 14pt gutters; never 3-up below 402pt width.
- Every scroll view ends with 100pt bottom inset so the tab bar never covers content.

### Border Radius Scale
4 bars · 10 chips/tiles' inner wells · 16 icon buttons · 20 cards · 24 hero card · capsule for buttons, pills, badges.

## 6. Depth & Elevation
- Level 0: canvas.
- Level 1: cards (black 5%, y 4, blur 16).
- Level 2: tab bar (top hairline only) and floating back buttons (black 8%, y 2, blur 8).
- Dark mode: no shadows; cards separate by tone and a 1pt Hairline.

### Motion
Spring (response 0.35, damping 0.85) for chip and tab changes; the ribbon draws left-to-right over 0.6s on first appear; pressed controls scale to 0.97.

## 7. Do's and Don'ts
### Do
- Show "where you are" against "where is good for you" — a band and a dot.
- Use encouraging, specific copy ("A gentle 30-min tempo keeps you in range").
- Keep coral for action and effort only; sage for healthy range only.
- Fill every screen with real data; the dashed log card is the only invitation to add more.

### Don't
- No mascots, illustrated characters, flames, trophies or streak-shaming.
- No full-bleed coloured headers or gradient backgrounds.
- No more than one coral capsule per screen.
- No purple-dark themes; periwinkle never fills a surface.
- No ALL CAPS besides the NEW badge.

## 8. Responsive Behavior
- 375–440pt widths: margins stay 20pt; hero figure drops to 38pt under 390pt.
- Dynamic Type: titles scale to AX1, cards grow vertically; tiles reflow to single column at AX3.
- Touch targets ≥ 44pt; pills sit inside larger tappable rows.
- Respect safe areas; the tab bar background extends under the home indicator.

## 9. Agent Prompt Guide
### Quick Color Reference
Canvas `#F7F5F2` · Card `#FFFFFF` · Well `#EFEDEA` · Ink `#141414` · Secondary `#77736D` · Coral `#FF5A36` · Coral Tint `#FFE9E2` · Sage `#34C789` · Zone Tint `#E2F6EC` · Periwinkle `#6E7BEA`

### Example Component Prompts
- "Hero card: white, 24pt radius, whisper shadow; Headline 'In your sweet spot' with sage check; below, a 160pt Activity Path ribbon — sage band, ink actual line, coral today dot with white ring; day letters in Tertiary caption."
- "Session card: white 20pt card, 44pt Coral Tint circle with figure.run in Coral, title 'Morning River Run', meta '5.4 km · 142 bpm avg', trailing coral duration pill '32 min', 6pt zone mini-bar below."
- "Title row: 'Trends' Large Title, squircle calendar button, peach avatar disc."

### Iteration Guide
1. Check canvas is warm alabaster and cards are pure white.
2. Count coral capsules — exactly one (or zero) per screen.
3. Every chart has a sage band or zone ramp; today/you is the coral dot.
4. Titles rounded bold; body plain SF Pro.
5. No illustrations; SF Symbols + drawn data only.
