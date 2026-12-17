import '@testing-library/jest-dom/vitest'
import { configure } from '@testing-library/react'

// Flow tests drive the whole app with real timers. Under parallel load, list queries can
// take longer than Testing Library's 1s default without indicating a product failure.
configure({ asyncUtilTimeout: 5_000 })

// jsdom gaps that Radix UI relies on. Skipped in node-environment tests (no DOM there).
if (typeof window !== 'undefined') {
  Element.prototype.hasPointerCapture ??= () => false
  Element.prototype.setPointerCapture ??= () => {}
  Element.prototype.releasePointerCapture ??= () => {}
  Element.prototype.scrollIntoView ??= () => {}
  window.matchMedia ??= ((q: string) => ({ matches: false, media: q, addEventListener() {}, removeEventListener() {}, addListener() {}, removeListener() {}, dispatchEvent: () => false, onchange: null })) as never
  globalThis.ResizeObserver ??= class { observe() {} unobserve() {} disconnect() {} } as never
  globalThis.IntersectionObserver ??= class implements IntersectionObserver {
    readonly root = null
    readonly rootMargin = '0px'
    readonly scrollMargin = '0px'
    readonly thresholds = [0]

    constructor(private readonly callback: IntersectionObserverCallback, _options?: IntersectionObserverInit) {}

    observe(target: Element) {
      const rect = target.getBoundingClientRect()
      this.callback([{
        boundingClientRect: rect,
        intersectionRatio: 1,
        intersectionRect: rect,
        isIntersecting: true,
        rootBounds: null,
        target,
        time: 0,
      }], this)
    }

    unobserve() {}
    disconnect() {}
    takeRecords() { return [] }
  }
  window.scrollTo = (() => {}) as never
}
