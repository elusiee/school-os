import { useAuth } from '@/stores/auth'
import { tokens } from '@/lib/auth/tokens'

export function slugFromSessionKey(key: string | null): string | null {
  if (!key) return null
  if (!key.startsWith('aula:') || !key.endsWith(':session')) return null
  // aula:<slug>:session
  const middle = key.slice('aula:'.length, key.length - ':session'.length)
  return middle || null
}

export function handleSessionStorageEvent(e: Pick<StorageEvent, 'key' | 'newValue'>): void {
  const slug = slugFromSessionKey(e.key)
  if (!slug) return

  const currentSlug = useAuth.getState().tenantSlug
  // Only react to the currently active tenant in this tab.
  if (!currentSlug || currentSlug !== slug) return

  // If this tab has an active impersonation session for this slug, never touch it
  // due to normal-session storage changes from other tabs.
  if (tokens.getImpersonation(slug)?.token) {
    return
  }

  if (e.newValue == null) {
    // Normal session removed in another tab (logout) -> expire only normal session side.
    useAuth.getState().expireNormalSessionOnly()
    return
  }

  // Normal session created/updated in another tab while we are anonymous/idle -> try to restore.
  const status = useAuth.getState().status
  if (status === 'anonymous' || status === 'idle') {
    void useAuth.getState().restore()
  }
}

export function initSessionSync(): () => void {
  if (typeof window === 'undefined') return () => {}
  const handler = (e: StorageEvent) => handleSessionStorageEvent(e)
  window.addEventListener('storage', handler)
  return () => window.removeEventListener('storage', handler)
}
