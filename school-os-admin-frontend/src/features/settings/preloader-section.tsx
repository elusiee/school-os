import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { Eye, Palette, RotateCcw, Save, Sparkles } from 'lucide-react'
import {
  getGetPreloaderQueryKey,
  useGetPreloader,
  useUpdatePreloader,
} from '@/lib/api/preloader'
import { publicConfigQueryKey } from '@/lib/api/platform-theme'
import { queryClient } from '@/lib/api/query-client'
import {
  DEFAULT_PLATFORM_PRELOADER,
  normalizePlatformPreloader,
  PRELOADER_VARIANTS,
  type PlatformPreloaderConfig,
  type PreloaderVariant,
} from '@/lib/platform-preloader'
import { normalizeHexColor } from '@/lib/platform-theme'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { Button } from '@/components/ui/button'
import { Select, Switch } from '@/components/ui/controls'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'

const VARIANT_LABELS: Record<PreloaderVariant, string> = {
  RING: 'Orbital Ring (Kinetic)',
  PULSE: 'Pulse Emblem (Halo)',
  MINIMAL: 'Editorial Minimal',
}

function initialsFromName(name: string): string {
  const words = name.trim().split(/\s+/).filter(Boolean)
  if (words.length === 0) return 'S'
  if (words.length === 1) return words[0].slice(0, 2).toUpperCase()
  return `${words[0][0]}${words[1][0]}`.toUpperCase()
}

function PreloaderLivePreview({
  config,
  replayKey,
}: {
  config: PlatformPreloaderConfig
  replayKey: number
}) {
  const accent = config.accentColor ?? 'var(--brand)'
  const displayName = config.name.trim() || 'School OS'
  const monogram = initialsFromName(displayName)

  return (
    <div
      key={replayKey}
      className="relative flex min-h-60 flex-col items-center justify-center overflow-hidden rounded-2xl border border-line bg-bg p-6 text-center shadow-inner"
    >
      <div
        aria-hidden
        className="pointer-events-none absolute -top-20 right-0 h-52 w-52 rounded-full opacity-20 blur-3xl"
        style={{ background: accent }}
      />
      <div
        aria-hidden
        className="pointer-events-none absolute -bottom-20 left-0 h-52 w-52 rounded-full opacity-15 blur-3xl"
        style={{ background: 'var(--accent)' }}
      />

      {!config.enabled ? (
        <div className="relative space-y-2">
          <Badge tone="neutral">Pre-loader Disabled Platform-Wide</Badge>
          <p className="max-w-xs text-xs text-ink-3">
            Public pages and schools inheriting the platform default will skip the pre-loader overlay. Schools with custom overrides can still use their own.
          </p>
        </div>
      ) : (
        <div className="relative flex flex-col items-center gap-4">
          {config.variant === 'RING' && (
            <div className="relative flex h-20 w-20 items-center justify-center">
              <span
                aria-hidden
                className="absolute inset-0 rounded-full border-2 border-transparent"
                style={{
                  borderTopColor: accent,
                  borderRightColor: accent,
                  animation: 'preloader-orbit 1.15s cubic-bezier(.55,.15,.45,.85) infinite',
                }}
              />
              <span
                aria-hidden
                className="absolute inset-2 rounded-full border-2 border-transparent opacity-60"
                style={{
                  borderBottomColor: 'var(--accent)',
                  borderLeftColor: 'var(--accent)',
                  animation: 'preloader-orbit-reverse 1.75s linear infinite',
                }}
              />
              <div
                className="flex h-12 w-12 items-center justify-center rounded-2xl bg-surface text-sm font-bold tracking-tight shadow-sm ring-1 ring-line"
                style={{ color: accent }}
              >
                {monogram}
              </div>
            </div>
          )}

          {config.variant === 'PULSE' && (
            <div className="relative flex h-20 w-20 items-center justify-center">
              <span
                aria-hidden
                className="absolute inset-2 rounded-full border-2"
                style={{
                  borderColor: accent,
                  animation: 'preloader-pulse-ring 1.7s cubic-bezier(0.22, 1, 0.36, 1) infinite',
                }}
              />
              <span
                aria-hidden
                className="absolute inset-2 rounded-full border-2"
                style={{
                  borderColor: accent,
                  animation: 'preloader-pulse-ring 1.7s cubic-bezier(0.22, 1, 0.36, 1) 0.7s infinite',
                }}
              />
              <div
                className="relative flex h-14 w-14 items-center justify-center rounded-2xl text-base font-bold text-white shadow-md"
                style={{ backgroundColor: accent }}
              >
                {monogram}
              </div>
            </div>
          )}

          {config.variant === 'MINIMAL' && (
            <div
              className="flex h-11 w-11 items-center justify-center rounded-xl border border-line bg-surface text-sm font-bold shadow-xs"
              style={{ color: accent }}
            >
              {monogram}
            </div>
          )}

          <div className="space-y-1">
            <p className="text-lg font-semibold tracking-tight text-ink">{displayName}</p>
            {config.tagline && (
              <p className="text-xs text-ink-3">{config.tagline}</p>
            )}
          </div>

          {config.showProgressBar && (
            <div className="h-1.5 w-44 overflow-hidden rounded-full bg-surface-2 ring-1 ring-line/60">
              <div
                className="h-full w-2/5 rounded-full"
                style={{
                  background: `linear-gradient(90deg, transparent, ${accent}, transparent)`,
                  animation: 'preloader-bar 1.35s ease-in-out infinite',
                }}
              />
            </div>
          )}
        </div>
      )}
    </div>
  )
}

export function PreloaderSection() {
  const canManage = useAdminPermissions().has('SYSTEM_MANAGE')
  const { push: toast } = useToasts()
  const query = useGetPreloader({ query: { staleTime: 60_000 } })
  const updateMutation = useUpdatePreloader()

  const initialConfig = useMemo(
    () => normalizePlatformPreloader(query.data ?? DEFAULT_PLATFORM_PRELOADER),
    [query.data]
  )
  const [saved, setSaved] = useState<PlatformPreloaderConfig>(initialConfig)
  const [form, setForm] = useState<PlatformPreloaderConfig>(initialConfig)
  const [accentInput, setAccentInput] = useState<string>(initialConfig.accentColor ?? '')
  const [replayKey, setReplayKey] = useState(0)

  useEffect(() => {
    if (!query.data) return
    const next = normalizePlatformPreloader(query.data)
    setSaved(next)
    setForm(next)
    setAccentInput(next.accentColor ?? '')
  }, [query.data])

  const nameError = !form.name.trim()
    ? 'Pre-loader name is required.'
    : form.name.trim().length > 80
      ? 'Keep the pre-loader name under 80 characters.'
      : undefined
  const taglineError = form.tagline.trim().length > 140
    ? 'Keep the tagline under 140 characters.'
    : undefined
  const accentError = accentInput.trim() && !normalizeHexColor(accentInput)
    ? 'Enter a valid hex color like #039C88, or leave blank to use the theme color.'
    : undefined
  const hasErrors = Boolean(nameError || taglineError || accentError)

  const previewConfig: PlatformPreloaderConfig = useMemo(
    () => ({
      ...form,
      name: form.name.trim() || saved.name,
      tagline: form.tagline.trim(),
      accentColor: accentInput.trim() ? (normalizeHexColor(accentInput) ?? saved.accentColor) : null,
    }),
    [form, saved, accentInput]
  )

  const handleCancel = () => {
    setForm(saved)
    setAccentInput(saved.accentColor ?? '')
  }

  const handleRestoreDefaults = () => {
    setForm(DEFAULT_PLATFORM_PRELOADER)
    setAccentInput('')
    setReplayKey((k) => k + 1)
    toast('Defaults loaded in the form. Save to apply globally.', 'neutral')
  }

  const handleSave = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!canManage || hasErrors) return

    const normalizedAccent = accentInput.trim() ? (normalizeHexColor(accentInput) ?? '') : ''
    try {
      const response = await updateMutation.mutateAsync({
        data: {
          enabled: form.enabled,
          name: form.name.trim(),
          tagline: form.tagline.trim(),
          variant: form.variant,
          showProgressBar: form.showProgressBar,
          transitionOnRouteChange: form.transitionOnRouteChange,
          accentColor: normalizedAccent,
        },
      })
      const next = normalizePlatformPreloader(response)
      setSaved(next)
      setForm(next)
      setAccentInput(next.accentColor ?? '')
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: getGetPreloaderQueryKey() }),
        queryClient.invalidateQueries({ queryKey: publicConfigQueryKey }),
      ])
      toast('Platform pre-loader settings saved.', 'ok')
    } catch (error) {
      toast(error instanceof Error && error.message ? error.message : 'Failed to save pre-loader settings.', 'danger')
    }
  }

  return (
    <Card className="p-5 md:p-6">
      <form onSubmit={handleSave} className="space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-3 border-b border-line pb-4">
          <div className="flex items-start gap-3">
            <div className="rounded-xl bg-brand-soft p-2.5 text-brand">
              <Sparkles className="h-5 w-5" />
            </div>
            <div>
              <h3 className="text-base font-semibold text-ink">Global Pre-loader Experience</h3>
              <p className="mt-1 text-sm text-ink-2">
                Smoothly holds pages behind a customizable pre-loader while initial data settles. Individual schools can override or disable it inside their own workspace without affecting the rest of the platform.
              </p>
            </div>
          </div>
          <Badge tone={form.enabled ? 'ok' : 'neutral'}>
            {form.enabled ? 'Enabled Platform-Wide' : 'Disabled Platform-Wide'}
          </Badge>
        </div>

        <div className="grid gap-6 lg:grid-cols-2">
          <div className="space-y-5">
            <div className="flex items-center justify-between gap-4 rounded-xl border border-line bg-surface-2/40 p-4">
              <div>
                <p className="text-sm font-medium text-ink">Enable platform pre-loader</p>
                <p className="text-xs text-ink-3">Default setting for public pages and schools using platform inheritance.</p>
              </div>
              <Switch
                id="preloader-enabled"
                label="Enable platform pre-loader"
                checked={form.enabled}
                onCheckedChange={(checked) => setForm((c) => ({ ...c, enabled: checked }))}
                disabled={!canManage}
              />
            </div>

            <Field
              id="preloader-name"
              label="Pre-loader display name"
              required
              hint="Defaults to School OS. Change anytime without altering tenant school names."
              error={nameError}
            >
              {(aria) => (
                <Input
                  {...aria}
                  value={form.name}
                  onChange={(e) => setForm((c) => ({ ...c, name: e.target.value }))}
                  placeholder="School OS"
                  disabled={!canManage}
                />
              )}
            </Field>

            <Field
              id="preloader-tagline"
              label="Loading subtitle"
              hint="Optional short status message shown under the pre-loader name."
              error={taglineError}
            >
              {(aria) => (
                <Input
                  {...aria}
                  value={form.tagline}
                  onChange={(e) => setForm((c) => ({ ...c, tagline: e.target.value }))}
                  placeholder="Preparing your workspace..."
                  disabled={!canManage}
                />
              )}
            </Field>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field id="preloader-variant" label="Animation style">
                {(aria) => (
                  <Select
                    {...aria}
                    value={form.variant}
                    onChange={(e) => setForm((c) => ({ ...c, variant: e.target.value as PreloaderVariant }))}
                    disabled={!canManage}
                  >
                    {PRELOADER_VARIANTS.map((variant) => (
                      <option key={variant} value={variant}>
                        {VARIANT_LABELS[variant]}
                      </option>
                    ))}
                  </Select>
                )}
              </Field>

              <Field
                id="preloader-accent"
                label="Accent color (optional)"
                hint="Leave blank to inherit the Platform Theme color."
                error={accentError}
              >
                {(aria) => (
                  <div className="flex gap-2">
                    <input
                      type="color"
                      aria-label="Pre-loader accent color picker"
                      value={normalizeHexColor(accentInput)?.toLowerCase() ?? '#039c88'}
                      onChange={(e) => setAccentInput(e.target.value)}
                      disabled={!canManage}
                      className="h-10 w-12 shrink-0 cursor-pointer rounded-lg border border-line bg-surface p-1"
                    />
                    <Input
                      {...aria}
                      value={accentInput}
                      onChange={(e) => setAccentInput(e.target.value)}
                      placeholder="Theme default"
                      className="font-mono uppercase"
                      disabled={!canManage}
                    />
                  </div>
                )}
              </Field>
            </div>

            <div className="space-y-3 rounded-xl border border-line p-4">
              <div className="flex items-center justify-between gap-4">
                <div>
                  <p className="text-sm font-medium text-ink">Show progress indicator bar</p>
                  <p className="text-xs text-ink-3">Displays an animated shimmer progress bar below the tagline.</p>
                </div>
                <Switch
                  id="preloader-progress"
                  label="Show progress indicator bar"
                  checked={form.showProgressBar}
                  onCheckedChange={(checked) => setForm((c) => ({ ...c, showProgressBar: checked }))}
                  disabled={!canManage}
                />
              </div>

              <div className="flex items-center justify-between gap-4 border-t border-line pt-3">
                <div>
                  <p className="text-sm font-medium text-ink">Hold route changes until pages settle</p>
                  <p className="text-xs text-ink-3">Waits for initial route data before revealing newly navigated pages.</p>
                </div>
                <Switch
                  id="preloader-route-transition"
                  label="Hold route changes until pages settle"
                  checked={form.transitionOnRouteChange}
                  onCheckedChange={(checked) => setForm((c) => ({ ...c, transitionOnRouteChange: checked }))}
                  disabled={!canManage}
                />
              </div>
            </div>
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-ink-3">
                <Palette className="h-3.5 w-3.5" />
                Live preview
              </p>
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => setReplayKey((k) => k + 1)}
              >
                <Eye className="h-3.5 w-3.5" />
                Replay animation
              </Button>
            </div>

            <PreloaderLivePreview config={previewConfig} replayKey={replayKey} />

            <p className="text-xs text-ink-3">
              Changes take effect immediately across unauthenticated platform pages and schools set to <strong>Inherit platform default</strong>.
            </p>
          </div>
        </div>

        {canManage && <div className="flex flex-wrap justify-end gap-2 border-t border-line pt-4">
          <Button type="button" variant="ghost" onClick={handleRestoreDefaults} disabled={updateMutation.isPending}>
            <RotateCcw className="h-4 w-4" />
            Restore defaults
          </Button>
          <Button type="button" variant="secondary" onClick={handleCancel} disabled={updateMutation.isPending}>
            Cancel
          </Button>
          <Button type="submit" loading={updateMutation.isPending} disabled={hasErrors}>
            <Save className="h-4 w-4" />
            Save pre-loader settings
          </Button>
        </div>}
      </form>
    </Card>
  )
}
