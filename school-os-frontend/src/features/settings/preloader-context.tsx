import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { useQuery, type QueryClient } from '@tanstack/react-query'
import { useRouterState } from '@tanstack/react-router'
import { apiRequest } from '@/lib/api/mutator'
import { bootstrapClient } from '@/lib/api/query-client'
import type { PublicConfigResponse } from '@/lib/api/generated/model'
import {
  DEFAULT_PLATFORM_PRELOADER,
  extractSchoolSlugFromPath,
  parsePlatformPreloader,
  readPreloaderSnapshot,
  resolveEffectivePreloader,
  schoolPreloaderFromPublicResponse,
  writePlatformPreloaderSnapshot,
  writeSchoolPreloaderSnapshot,
  type EffectivePreloaderConfig,
  type SchoolPreloaderConfig,
} from './preloader'
import { PreloaderOverlay } from '@/components/layout/preloader-overlay'

export interface WorkspaceSchoolPreloaderPayload {
  slug: string
  config: SchoolPreloaderConfig
  logoUrl?: string | null
  schoolName?: string | null
  fallbackPrimaryColor?: string | null
}

interface PreloaderContextValue {
  effective: EffectivePreloaderConfig
  setWorkspaceSchoolPreloader: (payload: WorkspaceSchoolPreloaderPayload) => void
  clearWorkspaceSchoolPreloader: (slug?: string) => void
  setHold: (key: string, active: boolean) => void
  attachScopedClient: (client: QueryClient | null) => void
}

const PreloaderContext = createContext<PreloaderContextValue | null>(null)

export function usePreloaderOptional(): PreloaderContextValue | null {
  return useContext(PreloaderContext)
}

export function usePreloader(): PreloaderContextValue {
  const ctx = useContext(PreloaderContext)
  if (!ctx) throw new Error('usePreloader must be used inside PreloaderProvider')
  return ctx
}

/** Registers a named readiness hold (e.g. 'auth', 'workspace', 'brand') while `active` is true. */
export function usePreloaderHold(key: string, active: boolean) {
  const ctx = usePreloaderOptional()
  const setHold = ctx?.setHold
  useEffect(() => {
    if (!setHold) return
    setHold(key, active)
    return () => setHold(key, false)
  }, [setHold, key, active])
}

function countPendingInitialQueries(clients: (QueryClient | null)[]): number {
  let count = 0
  for (const client of clients) {
    if (!client) continue
    for (const query of client.getQueryCache().getAll()) {
      if (query.state.status === 'pending' && query.state.fetchStatus === 'fetching') {
        count++
      }
    }
  }
  return count
}

const BOOT_TIMEOUT_MS = 4000
const NAV_GRACE_MS = 80
const NAV_TIMEOUT_MS = 3500
const SETTLE_BUFFER_MS = 60
const EXIT_ANIMATION_MS = 220

export function PreloaderProvider({ children }: { children: ReactNode }) {
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const routerBusy = useRouterState({ select: (s) => s.isLoading || s.status === 'pending' })
  const routeSlug = useMemo(() => extractSchoolSlugFromPath(pathname), [pathname])

  const initialSnapshot = useMemo(() => readPreloaderSnapshot(routeSlug), [routeSlug])

  const publicConfigQuery = useQuery({
    queryKey: ['public-config', 'preloader', routeSlug ?? '__platform__'],
    queryFn: ({ signal }) =>
      apiRequest<PublicConfigResponse>({
        url: '/public/config',
        method: 'GET',
        params: routeSlug ? { schoolSlug: routeSlug } : undefined,
        signal,
      }),
    staleTime: 5 * 60_000,
    retry: false,
    refetchOnWindowFocus: false,
  })

  const [workspaceSchool, setWorkspaceSchool] = useState<WorkspaceSchoolPreloaderPayload | null>(null)

  // Drop stale school override immediately whenever leaving or switching school slugs.
  useEffect(() => {
    setWorkspaceSchool((prev) => {
      if (!prev) return null
      if (!routeSlug || prev.slug.trim().toLowerCase() !== routeSlug) return null
      return prev
    })
  }, [routeSlug])

  const setWorkspaceSchoolPreloader = useCallback((payload: WorkspaceSchoolPreloaderPayload) => {
    const normalized = payload.slug.trim().toLowerCase()
    setWorkspaceSchool({ ...payload, slug: normalized })
  }, [])

  const clearWorkspaceSchoolPreloader = useCallback((slug?: string) => {
    setWorkspaceSchool((prev) => {
      if (!prev) return null
      if (!slug || prev.slug === slug.trim().toLowerCase()) return null
      return prev
    })
  }, [])

  const activeWorkspaceSchool =
    workspaceSchool && routeSlug && workspaceSchool.slug === routeSlug ? workspaceSchool : null

  const platformConfig = useMemo(() => {
    if (publicConfigQuery.data?.preloader) {
      return parsePlatformPreloader(publicConfigQuery.data.preloader)
    }
    if (!routeSlug && initialSnapshot) {
      return {
        ...DEFAULT_PLATFORM_PRELOADER,
        enabled: initialSnapshot.enabled,
        name: initialSnapshot.name,
        tagline: initialSnapshot.tagline,
        variant: initialSnapshot.variant,
        accentColor: initialSnapshot.accentColor,
        showProgressBar: initialSnapshot.showProgressBar,
      }
    }
    return DEFAULT_PLATFORM_PRELOADER
  }, [publicConfigQuery.data?.preloader, routeSlug, initialSnapshot])

  const effective = useMemo(() => {
    if (activeWorkspaceSchool) {
      return resolveEffectivePreloader(platformConfig, activeWorkspaceSchool, routeSlug)
    }
    if (routeSlug && publicConfigQuery.data?.schoolPreloader) {
      const pub = schoolPreloaderFromPublicResponse(publicConfigQuery.data.schoolPreloader)
      if (pub) {
        return resolveEffectivePreloader(platformConfig, { slug: routeSlug, ...pub }, routeSlug)
      }
    }
    if (routeSlug && publicConfigQuery.isPending && initialSnapshot) {
      return {
        enabled: initialSnapshot.enabled,
        name: initialSnapshot.name,
        tagline: initialSnapshot.tagline,
        variant: initialSnapshot.variant,
        accentColor: initialSnapshot.accentColor,
        showProgressBar: initialSnapshot.showProgressBar,
        transitionOnRouteChange: true,
        logoUrl: initialSnapshot.logoUrl,
        source: 'school' as const,
        tenantSlug: routeSlug,
      }
    }
    return resolveEffectivePreloader(platformConfig, null, routeSlug)
  }, [
    activeWorkspaceSchool,
    routeSlug,
    publicConfigQuery.data?.schoolPreloader,
    publicConfigQuery.isPending,
    initialSnapshot,
    platformConfig,
  ])

  // Persist strictly partitioned localStorage snapshots for zero-flash next reload.
  useEffect(() => {
    if (publicConfigQuery.data?.preloader) {
      writePlatformPreloaderSnapshot(platformConfig)
    }
  }, [publicConfigQuery.data?.preloader, platformConfig])

  useEffect(() => {
    if (!routeSlug) return
    if (activeWorkspaceSchool || publicConfigQuery.data) {
      writeSchoolPreloaderSnapshot(routeSlug, effective)
    }
  }, [routeSlug, activeWorkspaceSchool, publicConfigQuery.data, effective])

  // Remove the pre-paint #boot-preloader element in index.html once React mounts PreloaderOverlay.
  useEffect(() => {
    const bootEl = document.getElementById('boot-preloader')
    if (bootEl) bootEl.remove()
  }, [])

  // --- Readiness & page-settle tracker ---
  const holdsRef = useRef<Set<string>>(new Set())
  const scopedClientRef = useRef<QueryClient | null>(null)
  const pendingScheduledRef = useRef(false)
  const [holdTick, setHoldTick] = useState(0)
  const [queryPendingCount, setQueryPendingCount] = useState(0)

  const refreshPending = useCallback(() => {
    if (pendingScheduledRef.current) return
    pendingScheduledRef.current = true
    queueMicrotask(() => {
      pendingScheduledRef.current = false
      setQueryPendingCount(countPendingInitialQueries([bootstrapClient, scopedClientRef.current]))
    })
  }, [])

  const setHold = useCallback((key: string, active: boolean) => {
    const holds = holdsRef.current
    const had = holds.has(key)
    if (active && !had) {
      holds.add(key)
      setHoldTick((t) => t + 1)
    } else if (!active && had) {
      holds.delete(key)
      setHoldTick((t) => t + 1)
    }
  }, [])

  const attachScopedClient = useCallback(
    (client: QueryClient | null) => {
      scopedClientRef.current = client
      refreshPending()
    },
    [refreshPending],
  )

  useEffect(() => {
    refreshPending()
    const unsubBoot = bootstrapClient.getQueryCache().subscribe(refreshPending)
    return () => unsubBoot()
  }, [refreshPending])

  // Subscribe to whichever ScopedQueryProvider client is active.
  const [scopedClientState, setScopedClientState] = useState<QueryClient | null>(null)
  const attachScopedClientStable = useCallback(
    (client: QueryClient | null) => {
      attachScopedClient(client)
      setScopedClientState(client)
    },
    [attachScopedClient],
  )

  useEffect(() => {
    if (!scopedClientState) return
    refreshPending()
    const unsub = scopedClientState.getQueryCache().subscribe(refreshPending)
    return () => unsub()
  }, [scopedClientState, refreshPending])

  const hasInitialBootStarted = useRef(false)
  const [cycleActive, setCycleActive] = useState(() => Boolean(initialSnapshot?.enabled ?? true))
  const [visible, setVisible] = useState(() => Boolean(initialSnapshot?.enabled ?? true))
  const [exiting, setExiting] = useState(false)
  const cycleIdRef = useRef(0)

  const holdsCount = holdsRef.current.size + (holdTick < 0 ? 0 : 0)
  const configLoadingOnBoot = !hasInitialBootStarted.current && publicConfigQuery.isPending && !initialSnapshot
  const anythingPending = configLoadingOnBoot || routerBusy || holdsCount > 0 || queryPendingCount > 0

  // Initial boot safety cap so failed/offline queries never stall initial mount.
  useEffect(() => {
    if (!visible) {
      hasInitialBootStarted.current = true
      return
    }
    const timer = window.setTimeout(() => {
      hasInitialBootStarted.current = true
      setCycleActive(false)
    }, BOOT_TIMEOUT_MS)
    return () => window.clearTimeout(timer)
  }, [visible])

  // Route navigation & branch switch cycles (after initial boot has settled).
  const prevPathRef = useRef(pathname)
  const prevScopedRef = useRef<QueryClient | null>(scopedClientState)
  useEffect(() => {
    const pathChanged = prevPathRef.current !== pathname
    const clientChanged = prevScopedRef.current !== scopedClientState
    prevPathRef.current = pathname
    prevScopedRef.current = scopedClientState

    if (!hasInitialBootStarted.current) return
    if (!pathChanged && !clientChanged) return
    if (!effective.enabled) return
    if (pathChanged && !clientChanged && !effective.transitionOnRouteChange) return

    const id = ++cycleIdRef.current
    setCycleActive(true)
    setExiting(false)

    // Grace window avoids flashing on cached instant navigations.
    const graceTimer = window.setTimeout(() => {
      if (cycleIdRef.current !== id) return
      const pendingNow =
        routerBusy ||
        holdsRef.current.size > 0 ||
        countPendingInitialQueries([bootstrapClient, scopedClientRef.current]) > 0
      if (pendingNow) {
        setVisible(true)
      } else {
        setCycleActive(false)
      }
    }, clientChanged ? 15 : NAV_GRACE_MS)

    const capTimer = window.setTimeout(() => {
      if (cycleIdRef.current !== id) return
      setCycleActive(false)
    }, NAV_TIMEOUT_MS)

    return () => {
      window.clearTimeout(graceTimer)
      window.clearTimeout(capTimer)
    }
  }, [pathname, scopedClientState, effective.enabled, effective.transitionOnRouteChange, routerBusy])

  // Finish cycle once everything settles, or disable immediately if effective.enabled flips false.
  useEffect(() => {
    if (!effective.enabled) {
      hasInitialBootStarted.current = true
      setCycleActive(false)
      setVisible(false)
      setExiting(false)
      return
    }

    if (!cycleActive) return
    if (anythingPending) return

    const settleTimer = window.setTimeout(() => {
      hasInitialBootStarted.current = true
      setCycleActive(false)
    }, SETTLE_BUFFER_MS)
    return () => window.clearTimeout(settleTimer)
  }, [effective.enabled, cycleActive, anythingPending])

  // Trigger smooth exit animation once `cycleActive` turns false while `visible` is true.
  useEffect(() => {
    if (cycleActive || !visible) return
    setExiting(true)
    const doneTimer = window.setTimeout(() => {
      setVisible(false)
      setExiting(false)
    }, EXIT_ANIMATION_MS)
    return () => window.clearTimeout(doneTimer)
  }, [cycleActive, visible])

  const value = useMemo<PreloaderContextValue>(
    () => ({
      effective,
      setWorkspaceSchoolPreloader,
      clearWorkspaceSchoolPreloader,
      setHold,
      attachScopedClient: attachScopedClientStable,
    }),
    [effective, setWorkspaceSchoolPreloader, clearWorkspaceSchoolPreloader, setHold, attachScopedClientStable],
  )

  return (
    <PreloaderContext.Provider value={value}>
      {children}
      <PreloaderOverlay
        visible={effective.enabled && visible}
        exiting={exiting}
        name={effective.name}
        tagline={effective.tagline}
        variant={effective.variant}
        accentColor={effective.accentColor}
        showProgressBar={effective.showProgressBar}
        logoUrl={effective.logoUrl}
      />
    </PreloaderContext.Provider>
  )
}
