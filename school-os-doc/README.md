# School OS Handbook

A dependency-free, static documentation portal for School OS, built from the
application source, the API contract and the database migrations.

## Run it

No build step, no framework. The only network call is the optional public
platform-config fetch described below.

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
- `assets/js/platform-theme.js` — loads the global public config and maps platform colors, font and product name onto the docs tokens.
- `assets/js/app.js` — router, rendering, search, permissions, checklists, TOC.
- `assets/diagrams/` — hand-authored SVG diagrams.
- `assets/screenshots/` — 30 genuine application captures and the capture protocol.
- `screenshot-automation/` — Playwright capture runner, scenarios and coverage tables.

## Platform theme

The handbook uses the global platform theme from `GET /api/v1/public/config`.
It calls the API on the same origin by default. If the docs are served from a
different origin, set the API base in one of two ways before
`assets/js/platform-theme.js` runs:

- set `window.SCHOOL_OS_API_BASE_URL` in a small inline script in `index.html`, or
- add `<meta name="school-os-api-base" content="https://api.example.com">` to
  `index.html` before the `platform-theme.js` script tag.

The value may be a host/base URL, `/api/v1`, `/api/v1/public`, or the full
`/api/v1/public/config` path. If the request fails (or the docs are opened via
`file://`), the built-in product palette is used. The docs logo, favicon and
OG image stay product-branded, and no web manifest is used.

## Routes

- `#/slug` — article page.
- `#/slug#anchor` — deep link to a heading.
- `#/permissions?q=CODE&role=ROLE&module=MODULE` — permission table deep links.

## Conventions

- Classic scripts only, so the site works over `file://`.
- Hash routing; deep links use the second `#` as the anchor separator.
- No external fonts or scripts; the only request is the public config.
- No fabricated features, permissions, paths or statuses. Screenshots are genuine captures; states without a suitable demo state remain pending.
