import { useState } from 'react'
import { Eye, Sparkles } from 'lucide-react'
import type { BrandConfig } from './brand'
import type { BrandErrors } from './validate'
import { PRELOADER_VARIANTS, safePreloaderLogo, type PreloaderVariant, type SchoolPreloaderMode } from './preloader'
import { usePreloaderOptional } from './preloader-context'
import { PreloaderArtwork } from '@/components/layout/preloader-overlay'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Segmented, Select, Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'

const VARIANT_LABELS: Record<PreloaderVariant, string> = {
  RING: 'Orbital ring',
  PULSE: 'Pulse emblem',
  MINIMAL: 'Editorial minimal',
}

export function WorkspacePreloaderSection({
  draft,
  schoolDisplayName,
  errors,
  onPatch,
}: {
  draft: BrandConfig
  schoolDisplayName: string
  errors: BrandErrors
  onPatch: (fn: (d: BrandConfig) => void) => void
}) {
  const [replayKey, setReplayKey] = useState(0)
  const preloaderCtx = usePreloaderOptional()
  const pre = draft.preloader
  const effectiveLogo = pre.showSchoolLogo ? safePreloaderLogo(draft.assets.logo) : null
  const previewAccent = pre.accentColor.trim() || draft.theme.primaryColor
  const previewName = pre.name.trim() || schoolDisplayName || 'School OS'

  const handleModeChange = (mode: SchoolPreloaderMode) => {
    onPatch((d) => {
      d.preloader.mode = mode
      if (mode === 'CUSTOM' && !d.preloader.name.trim()) {
        d.preloader.name = schoolDisplayName || 'School OS'
      }
    })
  }

  return (
    <Card className="mb-5 p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-sm font-semibold text-ink">
            <Sparkles className="h-4 w-4 text-brand" aria-hidden />
            Workspace pre-loader
          </h2>
          <p className="mt-0.5 text-sm text-ink-2">
            Customize the loading screen shown while your school's pages and data load. Changes apply only to this school workspace.
          </p>
        </div>
        <Badge tone={pre.mode === 'CUSTOM' ? 'brand' : pre.mode === 'DISABLED' ? 'neutral' : 'ok'}>
          {pre.mode === 'CUSTOM' ? 'Custom school pre-loader' : pre.mode === 'DISABLED' ? 'Disabled for this school' : 'Using platform default'}
        </Badge>
      </div>

      <div className="mt-4 space-y-5">
        <div className="space-y-1.5">
          <p className="text-sm font-medium text-ink">Pre-loader behavior</p>
          <Segmented
            label="Pre-loader behavior"
            value={pre.mode}
            onChange={handleModeChange}
            options={[
              { value: 'INHERIT', label: 'Platform default' },
              { value: 'CUSTOM', label: 'Customize' },
              { value: 'DISABLED', label: 'Off for school' },
            ]}
          />
        </div>

        {pre.mode === 'INHERIT' && (
          <p className="rounded-xl border border-line bg-surface-2/40 px-4 py-3 text-xs text-ink-2">
            This school currently inherits the platform-wide pre-loader configuration
            {preloaderCtx?.effective.source === 'platform' && preloaderCtx.effective.name
              ? ` (“${preloaderCtx.effective.name}”, ${preloaderCtx.effective.enabled ? 'enabled' : 'disabled'}).`
              : '.'}
          </p>
        )}

        {pre.mode === 'DISABLED' && (
          <p className="rounded-xl border border-line bg-surface-2/40 px-4 py-3 text-xs text-ink-2">
            The full-screen pre-loader is turned off for this school's workspace and school login routes, without affecting any other school.
          </p>
        )}

        {pre.mode === 'CUSTOM' && (
          <div className="grid gap-5 lg:grid-cols-2">
            <div className="space-y-4">
              <Field
                id="preloaderName"
                label="Pre-loader display name"
                hint="Defaults to your school name or School OS."
                error={errors.preloaderName}
              >
                {(a) => (
                  <Input
                    {...a}
                    value={pre.name}
                    placeholder={schoolDisplayName || 'School OS'}
                    onChange={(e) => onPatch((d) => { d.preloader.name = e.target.value })}
                  />
                )}
              </Field>

              <Field
                id="preloaderTagline"
                label="Loading message"
                hint="Optional short subtitle shown beneath the name."
                error={errors.preloaderTagline}
              >
                {(a) => (
                  <Input
                    {...a}
                    value={pre.tagline}
                    placeholder="Preparing your workspace..."
                    onChange={(e) => onPatch((d) => { d.preloader.tagline = e.target.value })}
                  />
                )}
              </Field>

              <div className="grid gap-4 sm:grid-cols-2">
                <Field id="preloaderVariant" label="Animation style">
                  {(a) => (
                    <Select
                      {...a}
                      value={pre.variant}
                      onChange={(e) => onPatch((d) => { d.preloader.variant = e.target.value as PreloaderVariant })}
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
                  id="preloaderAccentColor"
                  label="Accent color (optional)"
                  hint="Leave blank to use your Main color."
                  error={errors.preloaderAccentColor}
                >
                  {(a) => (
                    <div className="flex items-center gap-2">
                      <input
                        type="color"
                        aria-label="Pre-loader accent color picker"
                        value={/^#[0-9a-f]{6}$/i.test(pre.accentColor.trim()) ? pre.accentColor.trim() : draft.theme.primaryColor}
                        onChange={(e) => onPatch((d) => { d.preloader.accentColor = e.target.value })}
                        className="h-10 w-12 shrink-0 cursor-pointer rounded-lg border border-line bg-surface p-1"
                      />
                      <Input
                        {...a}
                        value={pre.accentColor}
                        maxLength={9}
                        placeholder="School main color"
                        className="font-mono uppercase"
                        onChange={(e) => onPatch((d) => { d.preloader.accentColor = e.target.value })}
                      />
                    </div>
                  )}
                </Field>
              </div>

              <div className="space-y-3 rounded-xl border border-line p-3.5">
                <div className="flex items-center justify-between gap-4">
                  <div>
                    <label htmlFor="preloader-logo" className="text-sm font-medium text-ink">Show school logo</label>
                    <p className="text-xs text-ink-3">
                      {draft.assets.logo
                        ? 'Displays your uploaded school logo inside the emblem.'
                        : 'Upload a logo under Documents to show it here.'}
                    </p>
                  </div>
                  <Switch
                    id="preloader-logo"
                    label="Show school logo"
                    checked={pre.showSchoolLogo}
                    onCheckedChange={(v) => onPatch((d) => { d.preloader.showSchoolLogo = v })}
                  />
                </div>

                <div className="flex items-center justify-between gap-4 border-t border-line pt-3">
                  <div>
                    <label htmlFor="preloader-progress" className="text-sm font-medium text-ink">Show progress bar</label>
                    <p className="text-xs text-ink-3">Displays an animated indicator beneath the subtitle.</p>
                  </div>
                  <Switch
                    id="preloader-progress"
                    label="Show progress bar"
                    checked={pre.showProgressBar}
                    onCheckedChange={(v) => onPatch((d) => { d.preloader.showProgressBar = v })}
                  />
                </div>

                <div className="flex items-center justify-between gap-4 border-t border-line pt-3">
                  <div>
                    <label htmlFor="preloader-routes" className="text-sm font-medium text-ink">Wait for pages to settle</label>
                    <p className="text-xs text-ink-3">Holds page transitions until initial route data finishes loading.</p>
                  </div>
                  <Switch
                    id="preloader-routes"
                    label="Wait for pages to settle"
                    checked={pre.transitionOnRouteChange}
                    onCheckedChange={(v) => onPatch((d) => { d.preloader.transitionOnRouteChange = v })}
                  />
                </div>
              </div>
            </div>

            <div className="space-y-2.5">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold uppercase tracking-wide text-ink-3">Preview</p>
                <Button type="button" variant="ghost" size="sm" onClick={() => setReplayKey((k) => k + 1)}>
                  <Eye className="h-3.5 w-3.5" aria-hidden />
                  Replay
                </Button>
              </div>
              <div
                key={replayKey}
                className="relative flex min-h-64 items-center justify-center overflow-hidden rounded-2xl border border-line p-6"
                style={{ background: draft.theme.backgroundColor }}
              >
                <PreloaderArtwork
                  compact
                  name={previewName}
                  tagline={pre.tagline}
                  variant={pre.variant}
                  accentColor={previewAccent}
                  showProgressBar={pre.showProgressBar}
                  logoUrl={effectiveLogo}
                />
              </div>
            </div>
          </div>
        )}
      </div>
    </Card>
  )
}
