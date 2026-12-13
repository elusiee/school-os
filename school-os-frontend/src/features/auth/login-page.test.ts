import { describe, expect, it } from 'vitest'
import { safeRedirect } from './login-page'

describe('safeRedirect', () => {
  const slug = 'greenfield-academy'

  it('allows same-tenant paths with query and hash preserved in the string', () => {
    expect(safeRedirect(slug, `/${slug}/students?page=2#row-3`)).toBe(`/${slug}/students?page=2#row-3`)
  })

  it('rejects external URLs', () => {
    expect(safeRedirect(slug, 'https://external.example')).toBe(`/${slug}`)
  })

  it('rejects cross-tenant paths', () => {
    expect(safeRedirect(slug, '/other-school/dashboard')).toBe(`/${slug}`)
  })

  it('rejects protocol-relative or suspicious double-slash style redirects', () => {
    expect(safeRedirect(slug, `/${slug}//evil.example`)).toBe(`/${slug}`)
  })

  it('rejects login loop path (starts with slug root but is the login page contextually risky) - current behavior allows it', () => {
    // Current implementation allows any path starting with /<slug>/ except leading // after check;
    // this documents current behavior.
    expect(safeRedirect(slug, `/${slug}/login`)).toBe(`/${slug}/login`)
  })
})
