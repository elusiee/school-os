# School OS Handbook

A dependency-free, static documentation portal for School OS, built from the
application source, the API contract and the database migrations.

## Run it

No build step, no framework, no network calls.

Open `index.html` in a browser, or serve the folder:

```bash
python -m http.server 8000 --directory school-os-doc
```

Then open `http://localhost:8000`.

## Structure

- `index.html` — shell: top bar, three-column layout, search overlay.
- `assets/css/docs.css` — design system, light/dark, print, responsive.
- `assets/js/docs-core.js` — registry, slug helpers, groups, published metadata.
- `assets/js/content-*.js` — article bodies by group.
- `assets/js/app.js` — router, rendering, search, permissions, checklists, TOC.
- `assets/diagrams/` — hand-authored SVG diagrams.
- `assets/screenshots/` — capture protocol and future genuine captures.

## Routes

- `#/slug` — article page.
- `#/slug#anchor` — deep link to a heading.
- `#/permissions?q=CODE&role=ROLE&module=MODULE` — permission table deep links.

## Conventions

- Classic scripts only, so the site works over `file://`.
- Hash routing; deep links use the second `#` as the anchor separator.
- No external fonts, scripts or network requests.
- No fabricated features, permissions, paths, statuses or screenshots.
