import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { RichText, safeHref } from './rich-text'
import { logoProblem } from '@/features/branding/logo-section'

describe('legal text renderer', () => {
  it('only allows web and mail links', () => {
    expect(safeHref('https://aula.example/terms')).toBe('https://aula.example/terms')
    expect(safeHref('mailto:privacy@aula.example')).toBe('mailto:privacy@aula.example')
    expect(safeHref('javascript:alert(1)')).toBeNull()
    expect(safeHref('data:text/html,<b>x</b>')).toBeNull()
  })
  it('renders headings, lists, emphasis and links', () => {
    const { container } = render(<RichText content={'# Terms\n\nWe **protect** data.\n\n- one\n- two\n\n1. first\n2. second\n\n[site](https://x.test)'} />)
    expect(container.querySelector('h3')?.textContent).toBe('Terms')
    expect(container.querySelector('strong')?.textContent).toBe('protect')
    expect(container.querySelectorAll('ul li')).toHaveLength(2)
    expect(container.querySelectorAll('ol li')).toHaveLength(2)
    expect(container.querySelector('a')?.getAttribute('href')).toBe('https://x.test')
  })
  it('never turns markup in the document into elements', () => {
    const { container } = render(<RichText content={'Hello <img src=x onerror=alert(1)> <script>alert(1)</script>'} />)
    expect(container.querySelector('img')).toBeNull()
    expect(container.querySelector('script')).toBeNull()
    expect(container.textContent).toContain('<script>')
  })
  it('reduces HTML documents to safe text', () => {
    const { container } = render(<RichText format="HTML" content={'<h2>Privacy</h2><p>We keep <b>little</b>.</p><script>alert(1)</script><ul><li>a</li></ul>'} />)
    expect(container.querySelector('script')).toBeNull()
    expect(container.querySelector('h3')?.textContent).toBe('Privacy')
    expect(container.textContent).toContain('We keep little.')
    expect(container.textContent).not.toContain('alert')
    expect(container.querySelectorAll('li')).toHaveLength(1)
  })
})

describe('logo file check', () => {
  it('accepts small images and rejects other files or big ones', () => {
    expect(logoProblem({ type: 'image/png', size: 1000 })).toBeNull()
    expect(logoProblem({ type: 'application/pdf', size: 1000 })).toMatch(/PNG, JPG, WebP or SVG/)
    expect(logoProblem({ type: 'image/png', size: 3 * 1024 * 1024 })).toMatch(/2 MB/)
  })
})
