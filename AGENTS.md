# Agent Notes (School OS)

## UI preference (user-confirmed)
- For **any authenticated web app page** (including Careers/candidate portal pages inside the product), use the existing webapp design system/patterns — not ad-hoc raw form styling.
- Prefer: `PageHeader` / clear page titles + descriptions, `Card` sections, `Field` + `Input`/`Textarea` from `@/components/ui/primitives`, `Button` from `@/components/ui/button`, app tokens (`bg-bg`, `bg-surface`, `bg-surface-2`, `border-line`, `text-ink`, `text-ink-2`, `text-ink-3`, `danger`/status tones), and consistent spacing/badges/empty/loading/error states.
- Avoid raw unstyled controls (`<input className="rounded border ...">`, `text-muted-foreground` mismatches) on authenticated pages unless there is a strong reason.
