import { describe, expect, it } from 'vitest'
import { isKnownPermission } from './codes'

// A permission check against a code that does not exist would quietly hide a feature from everyone.
// This reads every source file and fails if any has('...'), any('...'), all('...') or permission="..." names an unknown code.
const files = import.meta.glob(['/src/**/*.ts', '/src/**/*.tsx', '!/src/**/*.test.*', '!/src/lib/api/generated/**', '!/src/lib/permissions/codes.ts'], { query: '?raw', import: 'default', eager: true }) as Record<string, string>

describe('permission codes used in the app', () => {
  const used = new Map<string, string[]>()
  for (const [file, text] of Object.entries(files)) {
    for (const m of text.matchAll(/\bhas(?:SchoolWide)?\('([A-Z_]+)'\)|\b(?:any|all|allAndAny)\(([^)]*)\)|permission="([A-Z_]+)"/g)) {
      const codes = m[1] ? [m[1]] : m[3] ? [m[3]] : [...(m[2] ?? '').matchAll(/'([A-Z_]+)'/g)].map((x) => x[1])
      for (const c of codes) used.set(c, [...(used.get(c) ?? []), file.split('/').pop()!])
    }
  }
  it('finds the checks it is meant to guard', () => expect(used.size).toBeGreaterThan(60))
  it('only uses codes that exist in the backend catalogue', () => {
    const unknown = [...used].filter(([c]) => !isKnownPermission(c)).map(([c, f]) => `${c} (in ${[...new Set(f)].join(', ')})`)
    expect(unknown).toEqual([])
  })
})
