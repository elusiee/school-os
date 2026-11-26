# School OS Handbook

A dependency-free, static documentation portal for School OS, built from the
application source, the API contract and the database migrations.

## Run it

No build step, no framework, no required network calls beyond the handbook's own
JSON files. Open `index.html` in a browser, or serve the folder:

```bash
python -m http.server 8000 --directory school-os-doc
```

Then open `http://localhost:8000`.

When served over HTTP, the page loads its articles from `content/*.json`. Opened
from `file://`, it uses the generated `assets/js/content-bundled.js` fallback, so
the handbook still works offline with no server.

## Structure

- `index.html` — shell: top bar, three-column layout, search overlay.
- `assets/css/docs.css` — design system, light/dark, print, responsive.
- `assets/js/docs-core.js` — registry, slug helpers, groups, published metadata.
- `assets/js/content-renderer.js` — safe renderer for the block schema and inline markup.
- `assets/js/docs-loader.js` — fetches the JSON manifest, permission data and articles over HTTP.
- `assets/js/content-bundled.js` — generated file:// fallback (pre-rendered article bodies).
- `assets/js/app.js` — router, rendering, search, permissions, checklists, TOC.
- `assets/js/content-*.js` — **authoring source only**; not loaded by the page.
- `scripts/extract-content.mjs` — converts the authored HTML bodies to JSON and regenerates the fallback.
- `scripts/validate.mjs` — validates JSON, scripts, rendered output and text fidelity.
- `content/manifest.json` — sorted article metadata (no bodies).
- `content/<slug>.json` — one article each: metadata plus an ordered `blocks` array.
- `content/data/permissions.json` — permission codes, labels, module map, roles, grants and counts.
- `extraction-warnings.txt` — review log for markup simplified during extraction.
- `assets/js/platform-theme.js` — loads the global public config and maps platform colors, font and product name onto the docs tokens.
- `assets/diagrams/` — hand-authored SVG diagrams.
- `assets/screenshots/` — 30 genuine application captures and the capture protocol.
- `screenshot-automation/` — Playwright capture runner, scenarios and coverage tables.

## JSON-first content

Articles are data, not hand-written HTML. Each `content/<slug>.json` has exactly:

```json
{
  "slug": "welcome",
  "title": "Welcome to the School OS handbook",
  "group": "start",
  "order": 1,
  "summary": "...",
  "evidence": "...",
  "tags": [],
  "blocks": [{ "type": "lead", "text": "..." }]
}
```

Supported block types: `heading`, `paragraph`, `lead`, `list`, `steps`, `table`,
`callout`, `figure`, `faq`, `code`, `cardGrid`, `twoCol`, `hero`, `checklist` and
`permissionTable`. Inline text may use only `**bold**`, `*italic*`, `` `code` ``
and `[label](#/target)`. `DOCS.renderInline` escapes all text first, then applies
only that markup; JSON never carries raw HTML.

`content/manifest.json` is the ordered list of article metadata. `docs-loader.js`
reads it, fetches every `content/<slug>.json` over HTTP, calls
`DOCS.renderBlocks(article.blocks)` and registers the article with `DOCS.add`.
Permission data is injected the same way: `content/data/permissions.json` holds
`permissionCodes`, `permissionLabels`, `permissionModule` (code → module map),
`moduleOrder`, `roleOrder`, `roleInfo`, `roleGrants`, `roleHolds` (code → roles)
and `roleCount` (role → number). The loader exposes these on `DOCS` and rebuilds
the three small helper functions (`permissionModule`, `roleHolds`, `roleCount`)
from the maps, so the permission table, role guides and search stay in sync.
After a successful load it calls `window.DOCS_UI.reload()`.

Any fetch failure, empty payload or `file://` URL leaves the bundled fallback in
place. Script order in `index.html` is deliberate: `docs-core.js`,
`content-bundled.js`, `content-renderer.js`, `docs-loader.js`, `app.js`.

## Regenerating content

The authored HTML bodies still live in `assets/js/content-*.js`; they are the
source for extraction, not runtime files. To regenerate everything:

```bash
node scripts/extract-content.mjs
node scripts/validate.mjs
```

The extractor runs the authored scripts in a VM with a small DOM stub, parses
each body with jsdom, writes `content/*.json`, `content/manifest.json` and
`content/data/permissions.json`, records mapping decisions in
`extraction-warnings.txt`, then generates `assets/js/content-bundled.js` by
rendering the new blocks with `DOCS.renderBlocks`. Review the warnings after a
content change: they list decorative markup, simplified classes and anything
else the block schema cannot express exactly.

jsdom is resolved from the sibling `school-os-frontend/node_modules/jsdom`
using `createRequire`; no dependency is installed in this folder. If that
frontend checkout is unavailable, install `jsdom` locally here
(`npm install --save-dev jsdom` in `school-os-doc`) and adjust the resolution in
`scripts/extract-content.mjs`. No other repository folder is modified.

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
- No external fonts or scripts. Runtime requests are the handbook JSON files
  over HTTP (skipped on `file://`) and the optional public platform-config GET.
- No fabricated features, permissions, paths or statuses. Screenshots are genuine captures; states without a suitable demo state remain pending.
