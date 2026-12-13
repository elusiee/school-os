export interface PageMeta {
  title?: string
  description?: string
  canonical?: string
  og?: {
    title?: string
    description?: string
    image?: string
    type?: string
  }
  noIndex?: boolean
}

export function applyMeta(meta: PageMeta) {
  if (typeof document === 'undefined') return

  // <title>
  if (meta.title) document.title = meta.title

  // <meta name="description">
  let descEl = document.querySelector('meta[name="description"]')
  if (!descEl) {
    descEl = document.createElement('meta')
    descEl.setAttribute('name', 'description')
    document.head.appendChild(descEl)
  }
  descEl.setAttribute('content', meta.description ?? '')

  // <meta name="robots">
  let robotsEl = document.querySelector('meta[name="robots"]')
  if (!robotsEl) {
    robotsEl = document.createElement('meta')
    robotsEl.setAttribute('name', 'robots')
    document.head.appendChild(robotsEl)
  }
  robotsEl.setAttribute('content', meta.noIndex ? 'noindex, nofollow' : 'index, follow')

  // <link rel="canonical">
  if (meta.canonical) {
    let canonEl = document.querySelector('link[rel="canonical"]')
    if (!canonEl) {
      canonEl = document.createElement('link')
      canonEl.setAttribute('rel', 'canonical')
      document.head.appendChild(canonEl)
    }
    canonEl.setAttribute('href', meta.canonical)
  }

  // Open Graph
  const ogMap: Record<string, string> = {
    'og:title': meta.og?.title ?? meta.title ?? '',
    'og:description': meta.og?.description ?? meta.description ?? '',
    'og:type': meta.og?.type ?? 'website',
    'og:image': meta.og?.image ?? '',
  }
  Object.entries(ogMap).forEach(([name, content]) => {
    if (!content) return
    let el = document.querySelector(`meta[property="${name}"]`)
    if (!el) {
      el = document.createElement('meta')
      el.setAttribute('property', name)
      document.head.appendChild(el)
    }
    el.setAttribute('content', content)
  })

  // Twitter
  if (meta.og?.title) {
    let twTitle = document.querySelector('meta[name="twitter:title"]')
    if (!twTitle) {
      twTitle = document.createElement('meta')
      twTitle.setAttribute('name', 'twitter:title')
      document.head.appendChild(twTitle)
    }
    twTitle.setAttribute('content', meta.og.title)

    let twCard = document.querySelector('meta[name="twitter:card"]')
    if (!twCard) {
      twCard = document.createElement('meta')
      twCard.setAttribute('name', 'twitter:card')
      document.head.appendChild(twCard)
    }
    twCard.setAttribute('content', 'summary_large_image')
  }
}
