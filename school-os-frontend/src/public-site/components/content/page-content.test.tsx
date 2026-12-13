import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { PageContent } from './page-content'

describe('PageContent hero secondary CTA', () => {
  it('renders provided secondary CTA label and URL', () => {
    render(<PageContent blocks={[{ type: 'hero', heading: 'Hello', subheading: 'Sub', ctaLabel: 'Primary', ctaUrl: '/pricing', secondaryLabel: 'Book demo', secondaryUrl: '/demo' }]} />)
    expect(screen.getByRole('link', { name: 'Primary' })).toHaveAttribute('href', '/pricing')
    expect(screen.getByRole('link', { name: 'Book demo' })).toHaveAttribute('href', '/demo')
    expect(screen.queryByRole('link', { name: 'Get in touch' })).not.toBeInTheDocument()
  })

  it('falls back to Get in touch when primary exists and secondary is not provided', () => {
    render(<PageContent blocks={[{ type: 'hero', heading: 'Hello', ctaLabel: 'Primary', ctaUrl: '/pricing' }]} />)
    expect(screen.getByRole('link', { name: 'Primary' })).toHaveAttribute('href', '/pricing')
    expect(screen.getByRole('link', { name: 'Get in touch' })).toHaveAttribute('href', '/contact')
  })

  it('renders no CTA buttons when hero has no CTA fields', () => {
    render(<PageContent blocks={[{ type: 'hero', heading: 'Hello only' }]} />)
    expect(screen.queryByRole('link', { name: 'Get in touch' })).not.toBeInTheDocument()
  })
})

describe('PageContent supported block types', () => {
  it('renders text, heading, features, cta, image and rich_text blocks', () => {
    const blocks = [
      { type: 'hero', heading: 'Hero heading', subheading: 'Hero sub' },
      { type: 'text', content: 'Body paragraph' },
      { type: 'heading', text: 'Section heading', level: 2 },
      { type: 'features', items: [{ title: 'Feature one', description: 'Feature desc', actionLabel: 'Learn more', actionUrl: '/product' }] },
      { type: 'cta', heading: 'CTA heading', text: 'CTA body', primaryLabel: 'Go', primaryUrl: '/pricing', secondaryLabel: 'Talk', secondaryUrl: '/contact' },
      { type: 'image', src: '/images/test.png', alt: 'Test image', caption: 'Caption text' },
      { type: 'rich_text', content: { format: 'cms-richtext-v1', version: 1, doc: [{ type: 'paragraph', children: [{ type: 'text', text: 'Rich text body' }] }] } },
    ]
    render(<PageContent blocks={blocks} />)
    expect(screen.getByText('Hero heading')).toBeInTheDocument()
    expect(screen.getByText('Body paragraph')).toBeInTheDocument()
    expect(screen.getByText('Section heading')).toBeInTheDocument()
    expect(screen.getByText('Feature one')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Learn more' })).toHaveAttribute('href', '/product')
    expect(screen.getByRole('link', { name: 'Go' })).toHaveAttribute('href', '/pricing')
    expect(screen.getByRole('link', { name: 'Talk' })).toHaveAttribute('href', '/contact')
    expect(screen.getByAltText('Test image')).toBeInTheDocument()
    expect(screen.getByText('Caption text')).toBeInTheDocument()
    expect(screen.getByText('Rich text body')).toBeInTheDocument()
  })
})

describe('PageContent rich_text (cms-richtext-v1 schema)', () => {
  it('renders paragraph, h2/h3/h4 headings, lists, links, marks, and blockquote', () => {
    const content = {
      format: 'cms-richtext-v1',
      version: 1,
      doc: [
        { type: 'paragraph', children: [{ type: 'text', text: 'Simple paragraph' }] },
        { type: 'heading', level: 2, children: [{ type: 'text', text: 'Heading Two' }] },
        { type: 'heading', level: 3, children: [{ type: 'text', text: 'Heading Three' }] },
        { type: 'heading', level: 4, children: [{ type: 'text', text: 'Heading Four' }] },
        {
          type: 'paragraph',
          children: [
            { type: 'text', text: 'Bold', marks: ['bold'] },
            { type: 'text', text: ' ' },
            { type: 'text', text: 'Italic', marks: ['italic'] },
            { type: 'text', text: ' ' },
            { type: 'text', text: 'Underline', marks: ['underline'] },
            { type: 'text', text: ' ' },
            { type: 'text', text: 'Code', marks: ['inline_code'] },
          ],
        },
        {
          type: 'paragraph',
          children: [
            { type: 'link', href: '/contact', children: [{ type: 'text', text: 'Internal link' }] },
            { type: 'text', text: ' and ' },
            { type: 'link', href: 'https://example.com/docs', children: [{ type: 'text', text: 'External link' }] },
          ],
        },
        {
          type: 'ordered_list',
          items: [
            { type: 'list_item', children: [{ type: 'text', text: 'First ordered' }] },
            { type: 'list_item', children: [{ type: 'text', text: 'Second ordered' }] },
          ],
        },
        {
          type: 'bullet_list',
          items: [
            { type: 'list_item', children: [{ type: 'text', text: 'Bullet one' }] },
            { type: 'list_item', children: [{ type: 'text', text: 'Bullet two' }] },
          ],
        },
        {
          type: 'blockquote',
          children: [
            { type: 'paragraph', children: [{ type: 'text', text: 'Quoted text' }] },
          ],
        },
      ],
    }

    render(<PageContent blocks={[{ type: 'rich_text', content }]} />)

    expect(screen.getByText('Simple paragraph').tagName).toBe('P')
    expect(screen.getByRole('heading', { level: 2, name: 'Heading Two' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 3, name: 'Heading Three' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 4, name: 'Heading Four' })).toBeInTheDocument()

    expect(screen.getByText('Bold').tagName).toBe('STRONG')
    expect(screen.getByText('Italic').tagName).toBe('EM')
    expect(screen.getByText('Underline').tagName).toBe('U')
    expect(screen.getByText('Code').tagName).toBe('CODE')

    const internal = screen.getByRole('link', { name: 'Internal link' })
    expect(internal).toHaveAttribute('href', '/contact')
    expect(internal).not.toHaveAttribute('target', '_blank')

    const external = screen.getByRole('link', { name: 'External link' })
    expect(external).toHaveAttribute('href', 'https://example.com/docs')
    expect(external).toHaveAttribute('target', '_blank')
    expect(external).toHaveAttribute('rel', 'noopener noreferrer')

    const firstOrdered = screen.getByText('First ordered')
    expect(firstOrdered.closest('ol')).not.toBeNull()
    expect(screen.getByText('Bullet one').closest('ul')).not.toBeNull()

    const quoted = screen.getByText('Quoted text')
    expect(quoted.closest('blockquote')).not.toBeNull()
  })

  it('renders invalid rich_text document as a safe error card', () => {
    render(<PageContent blocks={[{ type: 'rich_text', content: { format: 'wrong', version: 1, doc: [] } }]} />)
    expect(screen.getByText('Invalid rich text block')).toBeInTheDocument()
  })
})
