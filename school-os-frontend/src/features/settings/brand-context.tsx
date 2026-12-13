import { createContext, useContext, useEffect, useMemo, type ReactNode } from 'react'
import { useGetMyOrganization } from '@/lib/api/generated/endpoints/organization-controller/organization-controller'
import type { OrganizationResponse as Organization } from '@/lib/api/generated/model'
import { useTheme } from '@/stores/theme'
import { applyBrandTheme, parseBrand, type BrandConfig } from './brand'
import { restorePlatformTheme, setWorkspaceThemeActive } from './platform-theme'
import { usePreloaderHold, usePreloaderOptional } from './preloader-context'
import { formatDate, formatDateTime, formatMoney } from '@/lib/format'
import { useAuth } from '@/stores/auth'

interface BrandCtx { brand: BrandConfig; organization: Organization | undefined; rawBranding: unknown; loading: boolean }
const Ctx = createContext<BrandCtx | null>(null)

export function useBrand() {
  const v = useContext(Ctx)
  if (!v) throw new Error('useBrand must be used inside BrandProvider')
  return v
}

/** Locale-aware formatters bound to the school's own settings. */
export function useLocale() {
  const { brand } = useBrand()
  const loc = brand.localization
  return useMemo(() => ({
    date: (v: string | Date | null | undefined) => formatDate(v, loc),
    dateTime: (v: string | Date | null | undefined) => formatDateTime(v, loc),
    money: (v: number | null | undefined) => formatMoney(v, loc),
  }), [loc])
}

/** Loads the school's configuration once and applies it to the whole workspace. */
export function BrandProvider({ children }: { children: ReactNode }) {
  const slug = useAuth((s) => s.tenantSlug)
  const org = useGetMyOrganization({ query: { retry: false, staleTime: 5 * 60_000 } })
  const raw = org.data?.brandingConfig
  const brand = useMemo(() => parseBrand(raw), [raw])
  const choice = useTheme((s) => s.choice)
  const preloader = usePreloaderOptional()
  const setWorkspaceSchoolPreloader = preloader?.setWorkspaceSchoolPreloader
  const clearWorkspaceSchoolPreloader = preloader?.clearWorkspaceSchoolPreloader

  usePreloaderHold('brand', org.isPending)

  useEffect(() => {
    if (!slug || !org.data || !setWorkspaceSchoolPreloader || !clearWorkspaceSchoolPreloader) return
    setWorkspaceSchoolPreloader({
      slug,
      config: brand.preloader,
      logoUrl: brand.assets.logo,
      schoolName: brand.school.name || org.data.name || null,
      fallbackPrimaryColor: brand.theme.primaryColor,
    })
    return () => clearWorkspaceSchoolPreloader(slug)
  }, [
    slug,
    org.data,
    brand.preloader,
    brand.assets.logo,
    brand.school.name,
    brand.theme.primaryColor,
    setWorkspaceSchoolPreloader,
    clearWorkspaceSchoolPreloader,
  ])

  useEffect(() => {
    // From here until unmount the school owns the shared CSS variables; the platform provider
    // keeps only its own state up to date and does not repaint the workspace behind us.
    setWorkspaceThemeActive(true)
    const apply = () => applyBrandTheme(brand, document.documentElement.classList.contains('dark'))
    apply()
    const mq = window.matchMedia('(prefers-color-scheme: dark)')
    const onChange = () => queueMicrotask(apply)
    mq.addEventListener('change', onChange)
    return () => {
      mq.removeEventListener('change', onChange)
      setWorkspaceThemeActive(false)
      restorePlatformTheme()
    }
  }, [brand, choice])

  useEffect(() => {
    const name = brand.school.name || org.data?.name
    if (name) document.title = `${name} · School OS`
  }, [brand.school.name, org.data?.name])

  const value = useMemo(() => ({ brand, organization: org.data, rawBranding: raw, loading: org.isPending }), [brand, org.data, raw, org.isPending])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}
