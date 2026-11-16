const CLASS = 'guide-pulse'

/** Finds a button, tab or link inside the page by its visible text. Exact match first, then "starts with". */
export function findByLabel(label: string, root: ParentNode = document): HTMLElement | null {
  const scope = root.querySelector('#main') ?? root
  const all = [...scope.querySelectorAll<HTMLElement>('button, a, [role="tab"]')].filter((el) => !el.closest('[data-guide]'))
  const text = (el: HTMLElement) => (el.textContent ?? '').replace(/\s+/g, ' ').trim()
  return all.find((el) => text(el) === label) ?? all.find((el) => text(el).startsWith(label)) ?? null
}

/** Draws attention to the control for a few seconds. Returns false when it is not on screen (a tab that is not open, say). */
export function pulse(label: string, ms = 6000): boolean {
  const el = findByLabel(label)
  if (!el) return false
  document.querySelectorAll(`.${CLASS}`).forEach((n) => n.classList.remove(CLASS))
  el.classList.add(CLASS)
  el.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
  window.setTimeout(() => el.classList.remove(CLASS), ms)
  return true
}
