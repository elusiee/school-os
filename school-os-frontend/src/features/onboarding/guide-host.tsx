import { useEffect, useRef, useState } from 'react'
import { useNavigate, useRouterState } from '@tanstack/react-router'
import { CheckCircle2, Circle, Compass, X } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { MenuItem } from '@/components/ui/dropdown'
import { cn } from '@/lib/utils'
import { GROUPS, nextOpen, type GuideItem, type GuideStep } from './onboarding-model'
import { useGuide } from './onboarding-store'
import { useGuideEligible, useGuideProgress } from './use-guide-progress'
import { StateBadge, StepActions, StepBody, groupTitle } from './step-detail'
import { pulse } from './spotlight'
import { CoachBanner } from './coach-banner'

/** The step the panel is showing: the one the person picked, else the first one still to do. */
function useDisplayed(items: GuideItem[], current: GuideItem | null) {
  const focusId = useGuide((s) => s.focusId)
  return items.find((i) => i.step.id === focusId && i.state !== 'unavailable') ?? current
}

function Panel({ progress, slug, style }: { progress: ReturnType<typeof useGuideProgress>; slug: string; style?: React.CSSProperties }) {
  const { setPanel, hide, focus } = useGuide()
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const shown = useDisplayed(progress.items, progress.current)
  const here = !!shown && (pathname === `/${slug}${shown.step.path}` || pathname === `/${slug}${shown.step.path}/`)
  const available = progress.items.filter((i) => i.state !== 'unavailable')
  const hidden = progress.items.length - available.length
  return (
    <aside id="guide-panel" data-guide role="complementary" aria-label="Setup guide" style={style} className={cn('fixed z-40 flex max-h-[min(78vh,660px)] w-[min(26rem,calc(100vw-2rem))] flex-col rounded-card border border-line bg-surface shadow-xl', !style && 'bottom-20 right-4')}>
      <header className="flex items-start gap-3 border-b border-line p-4">
        <div className="min-w-0 flex-1">
          <h2 className="text-base font-semibold text-ink">Set up your school</h2>
          <p className="mt-0.5 text-xs text-ink-3">{progress.done} of {progress.total} steps done</p>
          <div role="progressbar" aria-label="Setup progress" aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress.percent} className="mt-2 h-1.5 overflow-hidden rounded-full bg-surface-2">
            <div className="h-full rounded-full bg-brand transition-[width]" style={{ width: `${progress.percent}%` }} />
          </div>
        </div>
        <button onClick={() => setPanel(false)} aria-label="Close setup guide" className="rounded-lg p-1.5 text-ink-3 hover:bg-surface-2 hover:text-ink"><X className="h-4 w-4" aria-hidden /></button>
      </header>

      <div className="flex-1 space-y-5 overflow-y-auto p-4">
        {progress.complete && (
          <div className="rounded-xl border border-ok/30 bg-ok-soft p-4 text-sm text-ok">
            <p className="flex items-center gap-2 font-medium"><CheckCircle2 className="h-4 w-4" aria-hidden />Your school is set up</p>
            <p className="mt-1 text-ink-2">Everything you can do from here is done. Open any step below if you want to look at it again.</p>
          </div>
        )}
        {shown && (
          <section aria-labelledby="guide-step-title" className="space-y-3">
            <p className="text-xs font-semibold uppercase tracking-wider text-ink-3">{groupTitle(shown.step.group)}</p>
            <div className="flex flex-wrap items-center gap-2">
              <h3 id="guide-step-title" className="text-base font-semibold text-ink">{shown.step.title}</h3>
              <StateBadge item={shown} />
            </div>
            <StepBody item={shown} />
            <StepActions item={shown} slug={slug} here={here}
              onShow={() => { if (shown.step.target) pulse(shown.step.target) }}
              onNext={() => { const n = nextOpen(progress.items, shown.step.id); focus(n ? n.step.id : null) }} />
          </section>
        )}

        <nav aria-label="All steps" className="space-y-4">
          {GROUPS.map((g) => {
            const rows = available.filter((i) => i.step.group === g.id)
            if (rows.length === 0) return null
            return (
              <div key={g.id}>
                <p className="mb-1 text-xs font-semibold uppercase tracking-wider text-ink-3">{g.title}</p>
                <ul className="space-y-0.5">
                  {rows.map((i) => (
                    <li key={i.step.id}>
                      <button onClick={() => focus(i.step.id)} aria-current={shown?.step.id === i.step.id ? 'step' : undefined}
                        className={cn('flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left text-sm hover:bg-surface-2', shown?.step.id === i.step.id && 'bg-surface-2')}>
                        {i.state === 'done' ? <CheckCircle2 className="h-4 w-4 shrink-0 text-ok" aria-hidden /> : <Circle className="h-4 w-4 shrink-0 text-ink-3" aria-hidden />}
                        <span className={cn('min-w-0 flex-1 truncate', i.state === 'done' ? 'text-ink-2' : 'text-ink')}>{i.step.title}</span>
                        <span className="sr-only">{i.state === 'done' ? 'done' : i.state === 'skipped' ? 'skipped' : 'to do'}</span>
                        {i.step.optional && i.state !== 'done' && <span className="text-xs text-ink-3" aria-hidden>optional</span>}
                      </button>
                    </li>
                  ))}
                </ul>
              </div>
            )
          })}
          {hidden > 0 && <p className="text-xs text-ink-3">{hidden} more {hidden === 1 ? 'step needs' : 'steps need'} access you don't have. An administrator can do {hidden === 1 ? 'it' : 'them'}.</p>}
        </nav>
      </div>

      <footer className="flex items-center justify-between gap-2 border-t border-line p-3">
        <p className="text-xs text-ink-3">Your progress is kept on this device.</p>
        <Button size="sm" variant="ghost" onClick={hide}>Hide guide</Button>
      </footer>
    </aside>
  )
}

function Welcome({ slug, first }: { slug: string; first: GuideStep }) {
  const { welcomeOpen, closeWelcome, setPanel, focus } = useGuide()
  const navigate = useNavigate()
  return (
    <Modal open={welcomeOpen} onOpenChange={(o) => { if (!o) closeWelcome() }} title="Your school is ready. Let's set it up together"
      description="A short guided tour of the few things to do first. You can stop any time and come back."
      footer={<>
        <Button variant="secondary" onClick={closeWelcome}>Not now</Button>
        <Button onClick={() => { closeWelcome(); focus(first.id); setPanel(true); navigate({ to: `/${slug}${first.path}` as never }) }}>Start the guide</Button>
      </>}>
      <ol className="space-y-3 text-sm">
        {GROUPS.filter((g) => g.id !== 'finish').slice(0, 5).map((g, i) => (
          <li key={g.id} className="flex gap-3">
            <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-brand-soft text-xs font-semibold text-brand" aria-hidden>{i + 1}</span>
            <span><span className="font-medium text-ink">{g.title}.</span> <span className="text-ink-2">{g.blurb}</span></span>
          </li>
        ))}
      </ol>
      <p className="mt-4 text-sm text-ink-2">The guide opens the right page for each step and tells you what to click. It ticks steps off by itself as you go.</p>
    </Modal>
  )
}

/** Mounted once in the app shell. Shows nothing at all to people the guide is not for. */
export function GuideHost() {
  const eligible = useGuideEligible()
  const slug = useAuth((s) => s.tenantSlug)
  const user = useAuth((s) => s.user)
  const hidden = useGuide((s) => s.hidden)
  const load = useGuide((s) => s.load)
  useEffect(() => { if (slug && user?.id) load(`${slug}:${user.id}`) }, [slug, user?.id, load])
  if (!eligible || !slug || !user || hidden) return null
  return <GuideInner slug={slug} />
}

/** Goes at the top of the page content: the hint for the screen the person is on. */
export function GuideBanner() {
  const eligible = useGuideEligible()
  const slug = useAuth((s) => s.tenantSlug)
  const hidden = useGuide((s) => s.hidden)
  if (!eligible || !slug || hidden) return null
  return <BannerInner slug={slug} />
}
function BannerInner({ slug }: { slug: string }) {
  const progress = useGuideProgress()
  return <CoachBanner progress={progress} slug={slug} />
}

function GuideInner({ slug }: { slug: string }) {
  const progress = useGuideProgress()
  const { hidden, welcomed, panelOpen, setPanel, openWelcome, welcomeOpen, closeWelcome } = useGuide()
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const onDashboard = pathname === `/${slug}` || pathname === `/${slug}/`
  const first = progress.items.find((i) => i.step.id === 'branch' && i.state !== 'unavailable') ?? progress.current ?? progress.items[0]
  const [dragPos, setDragPos] = useState<{ left: number; top: number } | null>(null)
  const dragRef = useRef<{ startX: number; startY: number; origLeft: number; origTop: number; moved: boolean } | null>(null)

  // A school with no session yet is a brand new school: greet its administrator once, on the dashboard.
  useEffect(() => {
    if (!progress.loading && progress.brandNew && !welcomed && !hidden && onDashboard && first?.state === 'todo') openWelcome()
  }, [progress.loading, progress.brandNew, welcomed, hidden, onDashboard, first?.state, openWelcome])

  // The greeting belongs to the dashboard: never leave it floating over another screen.
  useEffect(() => {
    if (welcomeOpen && !onDashboard) closeWelcome()
  }, [welcomeOpen, onDashboard, closeWelcome])

  const onPointerDown = (e: React.PointerEvent) => {
    const btn = e.currentTarget as HTMLElement
    const rect = btn.getBoundingClientRect()
    dragRef.current = { startX: e.clientX, startY: e.clientY, origLeft: rect.left, origTop: rect.top, moved: false }
    ;(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)
  }
  const onPointerMove = (e: React.PointerEvent) => {
    if (!dragRef.current) return
    const dx = e.clientX - dragRef.current.startX
    const dy = e.clientY - dragRef.current.startY
    if (Math.abs(dx) > 3 || Math.abs(dy) > 3) dragRef.current.moved = true
    const maxLeft = window.innerWidth - 60
    const maxTop = window.innerHeight - 60
    const left = Math.max(0, Math.min(maxLeft, dragRef.current.origLeft + dx))
    const top = Math.max(0, Math.min(maxTop, dragRef.current.origTop + dy))
    setDragPos({ left, top })
  }
  const onPointerUp = (e: React.PointerEvent) => {
    if (dragRef.current) {
      // prevent click if dragged
      if (dragRef.current.moved) {
        e.preventDefault()
      }
      dragRef.current = null
    }
  }

  const panelStyle = dragPos
    ? (() => {
        const vw = typeof window !== 'undefined' ? window.innerWidth : 1200
        const vh = typeof window !== 'undefined' ? window.innerHeight : 800
        const left = Math.max(8, Math.min(dragPos.left, vw - 440))
        const preferAbove = dragPos.top > vh / 2
        const top = preferAbove ? Math.max(8, dragPos.top - 560) : Math.min(vh - 200, dragPos.top + 56)
        return { left, top }
      })()
    : undefined

  return (
    <>
      {panelOpen && <Panel progress={progress} slug={slug} style={panelStyle} />}
      <button data-guide onClick={() => { if (dragRef.current?.moved) return; setPanel(!panelOpen) }} aria-expanded={panelOpen} aria-controls={panelOpen ? 'guide-panel' : undefined}
        onPointerDown={onPointerDown} onPointerMove={onPointerMove} onPointerUp={onPointerUp} onPointerCancel={onPointerUp}
        style={dragPos ? { left: dragPos.left, top: dragPos.top } : undefined}
        className={cn(
          'fixed z-40 flex cursor-move items-center gap-2 rounded-full bg-brand px-4 py-2.5 text-sm font-medium text-brand-ink shadow-lg hover:opacity-90',
          dragPos ? '' : 'bottom-4 right-4',
        )}>
        <Compass className="h-4 w-4" aria-hidden />
        {progress.complete ? 'Setup complete' : 'Setup guide'}
        {!progress.complete && progress.total > 0 && <span className="rounded-full bg-white/20 px-2 text-xs tabular-nums">{progress.done}/{progress.total}</span>}
      </button>
      {first && <Welcome slug={slug} first={first.step} />}
    </>
  )
}

/** A line in the account menu that brings the guide back after it was hidden. */
export function GuideMenuItem() {
  const eligible = useGuideEligible()
  const hidden = useGuide((s) => s.hidden)
  const reopen = useGuide((s) => s.reopen)
  const setPanel = useGuide((s) => s.setPanel)
  if (!eligible) return null
  return <MenuItem onSelect={() => { if (hidden) reopen(); else setPanel(true) }}><Compass className="h-4 w-4" aria-hidden />Setup guide</MenuItem>
}
