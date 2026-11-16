import { useState } from 'react'
import { config } from '@/lib/config'

/** Address of the school's public logo. Anyone can load it, so it works in an <img> on the sign-in page. */
export const publicLogoUrl = (slug: string, version?: string) =>
  `${config.apiBaseUrl}/${slug}/api/v1/auth/branding/logo${version ? `?v=${encodeURIComponent(version)}` : ''}`

/**
 * The school's logo, or the fallback when the school has none (or it cannot be loaded).
 * `version` changes the address after a new upload so the browser does not show the old picture.
 */
export function SchoolLogo({ slug, version, className, fallback }: { slug: string | null | undefined; version?: string; className?: string; fallback: React.ReactNode }) {
  const [failed, setFailed] = useState<string | null>(null)
  const src = slug ? publicLogoUrl(slug, version) : null
  if (!src || failed === src) return <>{fallback}</>
  return <img src={src} alt="" className={className} onError={() => setFailed(src)} />
}
