# School OS Screenshot Automation

Playwright-based screenshot capture and documentation integration for the School OS handbook.

## Purpose

Capture genuine authenticated screenshots of the real `school-os-frontend` application and integrate them into the handbook at `school-os-doc/`.

## Setup

```bash
cd school-os/school-os-doc/screenshot-automation
npm install
npx playwright install chromium
cp .env.example .env
```

## Environment

`.env.example`:

```text
FRONTEND_BASE_URL=http://localhost:5173
TEST_USERNAME=
TEST_PASSWORD=
TEST_BRANCH=
TEST_ROLE=
AUTH_STORAGE_STATE=./.auth/storage-state.json
```

Fill in local development credentials. Never commit `.env` or `.auth/`.

## Commands

```bash
npm run screenshots:auth
npm run screenshots:discover
npm run screenshots:capture
npm run screenshots:workflows
npm run screenshots:validate
npm run screenshots:all
```

## Safety

- Use the real login flow.
- Do not bypass auth.
- Do not use production credentials.
- Do not brute-force.
- Do not capture without authentication when the route is protected.

## Status

Authentication and capture require a browser runtime and valid local test credentials. Until then, the scaffolding, route inventory and coverage report are committed; no screenshots are fabricated.
