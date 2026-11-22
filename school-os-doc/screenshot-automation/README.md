# School OS Screenshot Automation

Playwright-based capture of genuine, authenticated screenshots for the School OS
handbook. It writes directly to `school-os-doc/assets/screenshots/`.

## Purpose

- Sign in through the real application login flow.
- Capture explicit scenarios mapped to handbook screenshot slots.
- Prepare only states that genuinely exist in the demo tenant.
- Validate each PNG and keep unsuitable states marked as pending.

## Setup

```bash
cd school-os-doc/screenshot-automation
npm install
```

The runner uses `playwright-core` with the installed Google Chrome binary. It does
not download a Playwright browser. On Windows the default path is
`C:\Program Files\Google\Chrome\Application\chrome.exe`; override it with
`CHROME_PATH` if needed.

Start the frontend and API before capturing:

```powershell
# In school-os-frontend
npm run dev -- --host localhost

# In school-mgt-system
$env:RATELIMITER_ENABLED='false'
$env:RATELIMITER_LIMIT='10000'
.\gradlew.bat bootRun --no-daemon
```

Use `http://localhost:5173`, not `http://127.0.0.1:5173`: the API CORS policy is
configured for the `localhost` portal origin.

## Environment

This project does not load `.env` automatically. Export the variables in your
shell; `.env.example` lists the supported names.

```powershell
$env:FRONTEND_BASE_URL='http://localhost:5173'
$env:TEST_SCHOOL_SLUG='greenfield-academy'
$env:TEST_USERNAME='super@greenfield.edu.ng'
$env:TEST_PASSWORD='Password123!'
# Optional, only for parent scenarios:
$env:PARENT_USERNAME='...'
$env:PARENT_PASSWORD='...'
```

Never commit real credentials, `.env`, or `.auth/`.

## Commands

```bash
npm run screenshots:build
npm run screenshots:capture -- --dry-run
npm run screenshots:capture -- --only=dashboard-admin,students-list
npm run screenshots:capture -- --mobile
npm run screenshots:validate
npm run screenshots:auth
npm run screenshots:discover
npm run screenshots:all
```

- `--only=<id,id>` captures named scenarios only.
- `--dry-run` prints the selected scenario IDs, routes and files.
- `--mobile` additionally writes `*-mobile.png`; the handbook currently embeds
  desktop captures only.
- `--workflows` selects scenarios tagged `workflow`; none are tagged today, so it
  produces no captures.
- `screenshots:validate` checks the 30 non-pending scenario files. It reports
  missing files as failures, which is useful after a clean checkout.

Scenarios with `pending: true` are excluded from capture and validation. They
represent documented slots where the demo tenant has no suitable data, so the
handbook intentionally keeps those slots as `.shot-slot` placeholders.

## Current coverage

The 30 active scenarios cover:

- 28 owner captures across dashboard, people, academics, teaching, finance,
  communication, library, reports, audit and administration.
- 2 parent captures (`dashboard-parent.png`, `children-list.png`) from a verified
  parent smoke session. They can be recaptured by the runner when parent
  credentials are supplied.

Child schedule, parents, calendar closures, report-card results, news,
notifications, files, legal agreements and support remain pending because no
suitable state was available. See `SCREENSHOT_COVERAGE.md` and `ROUTE_INVENTORY.md`
for the scenario and route tables.

## Safety

- Use the real login flow; do not bypass authentication.
- Use a documentation-only school and fictional demo records.
- Do not use production credentials or capture real personal data.
- Do not stage data solely to make a screenshot look complete.
- Keep output inside `school-os-doc/assets/screenshots/`.
