# Aula web

React + TypeScript + Vite frontend for the multi-tenant school management API.
Built strictly from `openapi/openapi.yaml` (the contract, never edited).

## Run it

    cp .env.example .env        # set VITE_API_BASE_URL
    npm install
    npm run dev                 # http://localhost:5173  ->  /{schoolSlug}/login
    npm test                    # 170 tests
    npm run build               # typecheck + production build

The backend must allow CORS from the dev origin.

## Regenerate the API client

    npm run generate:api

`scripts/prepare-openapi.mjs` derives `openapi/derived.json` from the contract (removes the
`/{schoolSlug}/api/v1` prefix and the schoolSlug parameter, drops one invalid field), then Orval
generates typed functions and TanStack Query hooks into `src/lib/api/generated`. Do not edit those files.

## How the important parts work

- `src/lib/api/client.ts`: one Axios client. Adds the school to the URL, `Authorization`, `X-Active-Branch`
  and an `X-Idempotency-Key` on writes. One shared refresh on 401, one retry, then sign-out. Errors become `ApiError`.
- `src/lib/auth/tokens.ts`: all token handling. Access token in memory, refresh token in sessionStorage per school.
- `src/lib/permissions`: access is computed from the permission codes in `/auth/me` for the active branch.
  Role names are never used. Resource-scoped assignments are tracked separately from broad ones.
- `src/app/workspace.tsx` + `scoped-query.tsx`: one query cache per school + user + branch. Changing any of
  them discards the old cache, so nothing from another branch or school can be shown.
- `src/lib/permissions/codes.ts`: the 128 permission codes, generated from `reference/V22__dynamic_rbac.sql`
  (`npm run generate:permissions`). A test fails if navigation refers to a code that does not exist.
- `src/features/access/role-presets.ts`: opt-in recommended role catalogue, generated from `../school_db_data.sql`
  (`npm run generate:role-presets`). Importing creates editable custom roles; it never changes user assignments.
- `src/app/navigation.ts`: the sidebar. Each entry lists the exact codes that make it visible.
- Registering a school lives at `/register` and calls the API with no school in the path.

- `src/features/settings`: the school's `brandingConfig` (theme, fonts, sidebar, report card design, locale,
  admission numbers). Parsed defensively, applied to the whole app as CSS variables, saved as the FULL object
  (the backend replaces it), keeping unknown keys and never touching the admission counter.
- `src/features/report-cards`: report card screen and the PDF (`@react-pdf/renderer`, loaded only when needed).
  Coscholastic skills and performance metrics are rendered generically from whatever keys the backend sends.
- `src/lib/api/params.ts`: sends search objects as flat query parameters, which is how Spring binds them.

## Contract changes not in openapi.yaml yet

`scripts/prepare-openapi.mjs` applies these to the derived copy only, and skips each one automatically once your
exported openapi.yaml contains it. Most of them come from `Backend_Patch_Pack.md`, so export a fresh contract after
applying that pack and these drop away by themselves.

1. `ReportCardResponse` has `term`, `classSection`, `academicSession` and `classTeacherName`.
2. `StudentCreateRequest.admissionNumber` is optional (Patch 2).
3. `ClassSectionResponse` for the three section operations (Patch 3).
4. `UserRoleAssignmentResponse` for the three role assignment operations (Patch 4).
5. `GET /parents/{parentId}/students` (Patch 5).
6. `ScopeInfo.resources` on `/auth/me` (already sent by the backend, missing from the contract).

## Contract sync

See `CONTRACT_SYNC.md` for what changed when the latest spec was swapped in.

## Status

Built: Phase 1 (sign-in, school and branch context, permissions, layout, dashboard), organization settings,
students, report cards with PDF, and all of Phase 2: users, roles and permissions, staff, parents, sessions and
terms, classes and sections (with subject teachers), subjects, calendar and branches.

Still planned: attendance, scores and grading, finance, communication, notifications (Phase 3);
library, reports, audit history, advanced dashboards, Playwright end-to-end tests (Phase 4).

## Permission codes

Every code the app checks was verified against the backend's `@PreAuthorize` rules, and a test fails if the app ever
names a code that is not in the catalogue.
