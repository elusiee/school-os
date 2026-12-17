import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { Palette, RotateCcw, Save } from 'lucide-react'
import {
  getGetThemeQueryKey,
  useGetTheme,
  useUpdateTheme,
} from '@/lib/api/generated/endpoints/platform-setting-controller/platform-setting-controller'
import type { PlatformThemeResponse } from '@/lib/api/generated/model'
import { publicConfigQueryKey } from '@/lib/api/platform-theme'
import { queryClient } from '@/lib/api/query-client'
import {
  applyPlatformTheme,
  DEFAULT_PLATFORM_THEME,
  normalizeHexColor,
  normalizePlatformTheme,
  PLATFORM_THEME_FONTS,
  type PlatformThemeFont,
} from '@/lib/platform-theme'
import { usePlatformThemePreview } from '@/stores/platform-theme'
import { useTheme } from '@/stores/theme'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/controls'
import { Card, Field, Input } from '@/components/ui/primitives'

type ColorKey = 'primaryColor' | 'accentColor' | 'secondaryColor' | 'backgroundColor' | 'sidebarColor'

const COLOR_FIELDS: { key: ColorKey; label: string; hint: string }[] = [
  { key: 'primaryColor', label: 'Main color', hint: 'Primary brand color used for buttons and navigation highlights.' },
  { key: 'accentColor', label: 'Accent color', hint: 'Secondary highlight for callouts and badges.' },
  { key: 'secondaryColor', label: 'Secondary color', hint: 'Supporting brand color for charts and links.' },
  { key: 'backgroundColor', label: 'Background color', hint: 'Canvas color behind public pages.' },
  { key: 'sidebarColor', label: 'Sidebar color', hint: 'Background color of the public navigation rail.' },
]

function errorMessage(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

function ColorField({
  id,
  label,
  hint,
  value,
  error,
  disabled,
  onChange,
}: {
  id: string
  label: string
  hint: string
  value: string
  error?: string
  disabled: boolean
  onChange: (value: string) => void
}) {
  return (
    <Field id={id} label={label} hint={hint} error={error}>
      {(aria) => (
        <div className="flex gap-2">
          <input
            type="color"
            aria-label={`${label} color picker`}
            value={normalizeHexColor(value)?.toLowerCase() ?? '#000000'}
            onChange={(event) => onChange(event.target.value)}
            disabled={disabled}
            className="h-10 w-14 shrink-0 cursor-pointer rounded-lg border border-line bg-surface p-1"
          />
          <Input
            {...aria}
            value={value}
            onChange={(event) => onChange(event.target.value)}
            placeholder="#000000"
            className="font-mono uppercase"
            disabled={disabled}
          />
        </div>
      )}
    </Field>
  )
}

export function PlatformThemeSection() {
  const canManage = useAdminPermissions().has('SYSTEM_MANAGE')
  const { push: toast } = useToasts()
  const resolvedMode = useTheme((state) => state.resolved)
  const setPreview = usePlatformThemePreview((state) => state.setPreview)

  const themeQuery = useGetTheme({ query: { staleTime: 60_000 } })
  const updateMutation = useUpdateTheme()

  const initialTheme = useMemo(
    () => normalizePlatformTheme(themeQuery.data ?? DEFAULT_PLATFORM_THEME),
    [themeQuery.data]
  )
  const [savedTheme, setSavedTheme] = useState<PlatformThemeResponse>(initialTheme)
  const [form, setForm] = useState<PlatformThemeResponse>(initialTheme)

  useEffect(() => {
    if (!themeQuery.data) return
    const next = normalizePlatformTheme(themeQuery.data)
    setSavedTheme(next)
    setForm(next)
  }, [themeQuery.data])

  const colorErrors = useMemo(() => {
    const errors: Partial<Record<ColorKey, string>> = {}
    for (const field of COLOR_FIELDS) {
      if (!normalizeHexColor(form[field.key])) {
        errors[field.key] = 'Enter a valid hex color, for example #039C88.'
      }
    }
    return errors
  }, [form])

  const nameError = form.productName.trim() ? undefined : 'Product name is required.'
  const hasErrors = Boolean(nameError) || Object.keys(colorErrors).length > 0

  const previewTheme = useMemo(() => {
    const colorsValid = COLOR_FIELDS.every((field) => Boolean(normalizeHexColor(form[field.key])))
    return colorsValid && form.productName.trim() ? normalizePlatformTheme(form) : savedTheme
  }, [form, savedTheme])

  const savedThemeRef = useRef(savedTheme)
  const resolvedModeRef = useRef(resolvedMode)

  useEffect(() => {
    savedThemeRef.current = savedTheme
  }, [savedTheme])

  useEffect(() => {
    resolvedModeRef.current = resolvedMode
  }, [resolvedMode])

  useEffect(() => {
    setPreview(previewTheme)
    applyPlatformTheme(previewTheme, resolvedMode)
  }, [previewTheme, resolvedMode, setPreview])

  // Cancel and unmount both restore the saved platform theme rather than leaving a draft applied.
  useEffect(
    () => () => {
      setPreview(null)
      applyPlatformTheme(savedThemeRef.current, resolvedModeRef.current)
    },
    [setPreview]
  )

  const handleCancel = () => {
    setForm(savedTheme)
    setPreview(null)
    applyPlatformTheme(savedTheme, resolvedMode)
  }

  const handleRestoreDefaults = () => {
    const defaults = normalizePlatformTheme(DEFAULT_PLATFORM_THEME)
    setForm(defaults)
    toast('Defaults loaded in the form. Save to apply them globally.', 'neutral')
  }

  const handleSave = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!canManage || hasErrors) return

    const payload = normalizePlatformTheme(form)
    try {
      const response = await updateMutation.mutateAsync({ data: payload })
      const next = normalizePlatformTheme(response ?? payload)
      setSavedTheme(next)
      setForm(next)
      setPreview(next)
      applyPlatformTheme(next, resolvedMode)

      await Promise.all([
        queryClient.invalidateQueries({ queryKey: getGetThemeQueryKey() }),
        queryClient.invalidateQueries({ queryKey: publicConfigQueryKey }),
      ])
      toast('Platform theme saved successfully.', 'ok')
    } catch (error) {
      toast(errorMessage(error, 'Failed to save the platform theme.'), 'danger')
    }
  }

  return (
    <Card className="p-5 md:p-6">
      <form onSubmit={handleSave} className="space-y-6">
        <div className="flex items-start gap-3 border-b border-line pb-4">
          <div className="rounded-xl bg-brand-soft p-2.5 text-brand">
            <Palette className="h-5 w-5" />
          </div>
          <div>
            <h3 className="text-base font-semibold text-ink">Global Platform Theme</h3>
            <p className="mt-1 text-sm text-ink-2">
              Sets the theme for public, unauthenticated School OS pages and documentation. Individual schools keep
              their own branding; personal light/dark preferences are unaffected.
            </p>
          </div>
        </div>

        <div className="grid gap-6 lg:grid-cols-2">
          <div className="space-y-5">
            <Field id="theme-product-name" label="Product name" required error={nameError}>
              {(aria) => (
                <Input
                  {...aria}
                  value={form.productName}
                  onChange={(event) => setForm((current) => ({ ...current, productName: event.target.value }))}
                  placeholder="School OS"
                  disabled={!canManage}
                />
              )}
            </Field>

            {COLOR_FIELDS.map((field) => (
              <ColorField
                key={field.key}
                id={`theme-${field.key}`}
                label={field.label}
                hint={field.hint}
                value={form[field.key]}
                error={colorErrors[field.key]}
                disabled={!canManage}
                onChange={(value) => setForm((current) => ({ ...current, [field.key]: value }))}
              />
            ))}
          </div>

          <div className="space-y-5">
            <Field id="theme-font" label="Font family" hint="Applied to all public platform surfaces.">
              {(aria) => (
                <Select
                  {...aria}
                  value={form.fontFamily}
                  onChange={(event) =>
                    setForm((current) => ({ ...current, fontFamily: event.target.value as PlatformThemeFont }))
                  }
                  disabled={!canManage}
                >
                  {PLATFORM_THEME_FONTS.map((font) => (
                    <option key={font} value={font}>
                      {font}
                    </option>
                  ))}
                </Select>
              )}
            </Field>

            <div className="space-y-2">
              <p className="text-xs font-semibold uppercase tracking-wider text-ink-3">Live preview</p>
              <div className="overflow-hidden rounded-xl border border-line" aria-label="Platform theme preview">
                <div
                  className="flex items-center justify-between gap-3 px-4 py-3"
                  style={{
                    backgroundColor: 'var(--sidebar-bg)',
                    color: 'var(--sidebar-ink)',
                    borderBottom: '1px solid var(--sidebar-line)',
                  }}
                >
                  <span className="truncate text-sm font-semibold">{previewTheme.productName}</span>
                  <span
                    className="shrink-0 rounded-full px-2.5 py-1 text-[11px] font-semibold"
                    style={{ backgroundColor: 'var(--brand)', color: 'var(--brand-ink)' }}
                  >
                    Primary
                  </span>
                </div>
                <div className="space-y-4 p-4" style={{ backgroundColor: 'var(--bg)', color: 'var(--ink)' }}>
                  <p className="text-sm" style={{ fontFamily: 'var(--font-sans)' }}>
                    The quick brown fox jumps over the lazy dog.
                  </p>
                  <div className="grid grid-cols-3 gap-2">
                    {[
                      { label: 'Main', color: 'var(--brand)' },
                      { label: 'Accent', color: 'var(--accent)' },
                      { label: 'Secondary', color: 'var(--secondary)' },
                    ].map((swatch) => (
                      <div key={swatch.label} className="rounded-lg border border-line p-2">
                        <div className="mb-1.5 h-8 rounded-md" style={{ backgroundColor: swatch.color }} />
                        <span className="text-[11px] font-medium text-ink-2">{swatch.label}</span>
                      </div>
                    ))}
                  </div>
                  <div className="flex flex-wrap gap-2">
                    <span
                      className="rounded-lg px-3 py-1.5 text-xs font-medium"
                      style={{ backgroundColor: 'var(--sidebar-active-bg)', color: 'var(--sidebar-active-ink)' }}
                    >
                      Active nav item
                    </span>
                    <span
                      className="rounded-lg px-3 py-1.5 text-xs font-medium"
                      style={{ backgroundColor: 'var(--sidebar-hover)', color: 'var(--sidebar-ink-2)' }}
                    >
                      Hovered nav item
                    </span>
                  </div>
                </div>
              </div>
            </div>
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
            Save platform theme
          </Button>
        </div>}
      </form>
    </Card>
  )
}
