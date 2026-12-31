import { useEffect, useMemo, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, Info, RotateCcw } from 'lucide-react'
import { useBrand } from './brand-context'
import { useBranches } from '@/app/workspace'
import { applyBrandTheme, buildBrandPayload, DATE_FORMATS, FONTS, formatAdmissionNumber, parseBrand, readableOn, resetBrandAppearance, themeProblems, type BrandConfig } from './brand'
import { CURRENCIES, TIMEZONES, validateBrand, type BrandErrors } from './validate'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { useSchoolEntitlements } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { formatDate, formatDateTime, formatMoney } from '@/lib/format'
import { getGetMyOrganizationQueryKey, useUpdateMyOrganization, useUpdateSettings } from '@/lib/api/generated/endpoints/organization-controller/organization-controller'
import { listTenantExports, requestTenantExport, requestTenantDeletion, cancelTenantDeletion, downloadTenantExport, tenantLifecycleExportsKey } from '@/lib/api/tenant-lifecycle'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Combobox, Segmented, Select, Switch, Tabs } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import type { OrganizationUpdateRequest } from '@/lib/api/generated/model'
import { LogoSection } from '@/features/branding/logo-section'
import { ReportCardBrandingSettings } from './report-card-branding-settings'
import { StudentIdCardSettings } from './student-id-card-settings'
import { WorkspacePreloaderSection } from './workspace-preloader-section'
import { ModuleSettingsSection } from './module-settings-section'
import { ForbiddenPage } from '@/components/layout/forbidden'

type Tab = 'details' | 'appearance' | 'documents' | 'regional' | 'admissions' | 'modules' | 'danger'

function Section({ title, description, children }: { title: string; description?: string; children: React.ReactNode }) {
  return (
    <Card className="mb-5 p-5">
      <h2 className="text-sm font-semibold text-ink">{title}</h2>
      {description && <p className="mt-0.5 text-sm text-ink-2">{description}</p>}
      <div className="mt-4 space-y-4">{children}</div>
    </Card>
  )
}

function Row({ label, hint, children, htmlFor }: { label: string; hint?: string; children: React.ReactNode; htmlFor?: string }) {
  return (
    <div className="flex items-center justify-between gap-4">
      <div><label htmlFor={htmlFor} className="text-sm font-medium text-ink">{label}</label>{hint && <p className="text-xs text-ink-3">{hint}</p>}</div>
      {children}
    </div>
  )
}

function ColorField({ id, label, value, onChange, hint }: { id: string; label: string; value: string; onChange: (v: string) => void; hint?: string }) {
  const [text, setText] = useState(value)
  useEffect(() => setText(value), [value])
  return (
    <Field id={id} label={label} hint={hint} error={/^#[0-9a-f]{6}$/i.test(text) ? undefined : 'Use a color like #039C88'}>
      {(a) => (
        <div className="flex items-center gap-2">
          <input type="color" aria-label={`${label} picker`} value={value} onChange={(e) => onChange(e.target.value)} className="h-10 w-12 cursor-pointer rounded-lg border border-line bg-surface p-1" />
          <Input {...a} value={text} maxLength={7} className="font-mono uppercase" onChange={(e) => { setText(e.target.value); if (/^#[0-9a-f]{6}$/i.test(e.target.value)) onChange(e.target.value.toLowerCase()) }} />
        </div>
      )}
    </Field>
  )
}

// ---------------- identity (organizations/me) ----------------
const identitySchema = z.object({
  name: z.string().trim().min(1, 'Enter the school name'),
  email: z.string().trim().email('Enter a valid email address').or(z.literal('')),
  phone: z.string().trim().optional(),
  address: z.string().trim().optional(),
})
type IdentityValues = z.infer<typeof identitySchema>

function IdentityForm({ canEdit }: { canEdit: boolean }) {
  const { organization } = useBrand()
  const slug = useAuth((s) => s.tenantSlug)!
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const update = useUpdateMyOrganization()
  const { register, handleSubmit, formState: { errors, isDirty } } = useForm<IdentityValues>({
    resolver: zodResolver(identitySchema),
    defaultValues: { name: organization?.name ?? '', email: organization?.email ?? '', phone: organization?.phone ?? '', address: organization?.address ?? '' },
  })

  const save = async (v: IdentityValues) => {
    try {
      await update.mutateAsync({ data: { name: v.name, email: v.email || undefined, phone: v.phone || undefined, address: v.address || undefined } })
      await qc.invalidateQueries({ queryKey: getGetMyOrganizationQueryKey() })
      toast('School details saved.', 'ok')
    } catch (e) { toast(normalizeError(e).message, 'danger') }
  }

  return (
    <form onSubmit={handleSubmit(save)} noValidate>
      <fieldset disabled={!canEdit} className="space-y-0">
        <Section title="School identity" description="The basics people see on invoices, messages and documents.">
          <Field id="name" label="School name" required error={errors.name?.message}>{(a) => <Input {...a} {...register('name')} />}</Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="email" label="Email" error={errors.email?.message}>{(a) => <Input {...a} type="email" inputMode="email" {...register('email')} />}</Field>
            <Field id="phone" label="Phone" error={errors.phone?.message}>{(a) => <Input {...a} type="tel" {...register('phone')} />}</Field>
          </div>
          <Field id="address" label="Address" error={errors.address?.message}>{(a) => <Input {...a} {...register('address')} />}</Field>
        </Section>
        <Section title="School address (URL)" description="The short name your school signs in with. It is set when the school is created and cannot be changed here.">
          <Field id="slug" label="School address">
            {(a) => <div className="flex items-center gap-2"><span className="text-sm text-ink-3">/</span><Input {...a} className="font-mono" value={organization?.slug ?? slug} readOnly disabled /></div>}
          </Field>
        </Section>
      </fieldset>
      {canEdit && <div className="flex justify-end"><Button type="submit" loading={update.isPending} disabled={!isDirty}>Save school details</Button></div>}
    </form>
  )
}

// ---------------- branding (organizations/settings) ----------------
function Preview({ draft }: { draft: BrandConfig }) {
  const t = draft.theme
  const sideInk = readableOn(t.sidebarColor)
  const right = draft.layout.sidebar.position === 'right'
  return (
    <div aria-hidden className={`flex h-44 overflow-hidden rounded-xl border border-line text-[10px] ${right ? 'flex-row-reverse' : ''}`} style={{ background: t.backgroundColor, fontFamily: FONTS[draft.typography.fontFamily] }}>
      <div className="w-24 shrink-0 space-y-1.5 p-2.5" style={{ background: t.sidebarColor, color: sideInk }}>
        <p className="font-semibold">{draft.school.shortName || 'School'}</p>
        <p className="rounded px-1.5 py-1 font-medium" style={{ background: `${sideInk}22`, boxShadow: `inset 3px 0 0 ${t.accentColor}` }}>Dashboard</p>
        <p className="px-1.5 opacity-70">Students</p><p className="px-1.5 opacity-70">Finance</p>
      </div>
      <div className="flex-1 space-y-2 p-3 text-slate-800">
        <p className="text-xs font-semibold">Dashboard</p>
        <div className="flex gap-2">
          <span className="rounded-md px-2.5 py-1.5 font-medium" style={{ background: t.primaryColor, color: readableOn(t.primaryColor) }}>Enroll student</span>
          <span className="rounded-md px-2.5 py-1.5 font-medium" style={{ background: t.secondaryColor, color: readableOn(t.secondaryColor) }}>Secondary</span>
        </div>
        <div className="rounded-md bg-white/80 p-2">Students <b style={{ color: t.primaryColor }}>1,284</b></div>
      </div>
    </div>
  )
}

function BrandingEditor({ tab, canEdit }: { tab: Exclude<Tab, 'details'>; canEdit: boolean }) {
  const { brand, rawBranding, organization } = useBrand()
  const slug = useAuth((s) => s.tenantSlug)!
  const { active, branches } = useBranches()
  const [draft, setDraft] = useState<BrandConfig>(() => {
    const b = structuredClone(brand)
    if (!b.school.name.trim() && organization?.name?.trim()) {
      b.school.name = organization.name.trim()
    }
    return b
  })
  const [errors, setErrors] = useState<BrandErrors>({})
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const save = useUpdateSettings()
  const dirty = useMemo(() => JSON.stringify(draft) !== JSON.stringify(brand), [draft, brand])
  const patch = (fn: (d: BrandConfig) => void) => setDraft((d) => { const n = structuredClone(d); fn(n); return n })

  // Live preview: the whole app wears the draft colours until it is saved or discarded.
  useEffect(() => {
    const dark = document.documentElement.classList.contains('dark')
    applyBrandTheme(draft, dark)
    return () => applyBrandTheme(brand, dark)
  }, [draft, brand])

  useEffect(() => {
    if (!dirty) return
    const warn = (e: BeforeUnloadEvent) => { e.preventDefault() }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])

  const onSave = async () => {
    const found = validateBrand(draft)
    const problems = themeProblems(draft.theme)
    setErrors(found)
    if (Object.keys(found).length || problems.length) { toast(problems[0] ?? 'Fix the highlighted fields first.', 'danger'); return }
    try {
      const schoolName = draft.school.name.trim() || organization?.name?.trim() || 'School'
      // The backend asks for the school name on every update of the school record, so it always goes along.
      await save.mutateAsync({
        data: {
          name: organization?.name?.trim() || schoolName,
          brandingConfig: buildBrandPayload(rawBranding, {
            ...draft,
            school: { ...draft.school, name: schoolName },
          }, schoolName) as OrganizationUpdateRequest['brandingConfig'],
        },
      })
      await qc.invalidateQueries({ queryKey: getGetMyOrganizationQueryKey() })
      toast('Settings saved.', 'ok')
    } catch (e) { toast(normalizeError(e).message, 'danger') }
  }

  const t = draft.theme
  const loc = draft.localization
  const adm = draft.admissionConfig
  const problems = themeProblems(t)
  const sample = '2026-10-07'
  const now = new Date()

  return (
    <div>
      <div inert={!canEdit} className={canEdit ? '' : 'opacity-75'}>
        {tab === 'appearance' && (
          <>
            <div className="mb-3 flex justify-end">
              <Button
                variant="secondary"
                size="sm"
                onClick={() => {
                  setDraft((current) => resetBrandAppearance(current))
                  toast('Appearance reset in the form. Save changes to apply it for everyone.', 'neutral')
                }}
              >
                <RotateCcw className="h-4 w-4" aria-hidden />
                Restore appearance defaults
              </Button>
            </div>
            <Section title="Colors" description="These re-skin the whole workspace for everyone in your school. Check the preview as you go.">
              <div className="grid gap-4 sm:grid-cols-2">
                <ColorField id="primary" label="Main color" hint="Buttons, links and active items" value={t.primaryColor} onChange={(v) => patch((d) => { d.theme.primaryColor = v })} />
                <ColorField id="accent" label="Accent color" hint="Small highlights" value={t.accentColor} onChange={(v) => patch((d) => { d.theme.accentColor = v })} />
                <ColorField id="secondary" label="Secondary color" hint="Supporting elements" value={t.secondaryColor} onChange={(v) => patch((d) => { d.theme.secondaryColor = v })} />
                <ColorField id="sidebar" label="Sidebar color" hint="Text color adjusts automatically" value={t.sidebarColor} onChange={(v) => patch((d) => { d.theme.sidebarColor = v })} />
                <ColorField id="background" label="Page background" value={t.backgroundColor} onChange={(v) => patch((d) => { d.theme.backgroundColor = v })} />
              </div>
              {problems.map((p) => <p key={p} role="alert" className="flex gap-2 text-sm text-danger"><AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden />{p}</p>)}
              <Preview draft={draft} />
              <p className="flex items-center gap-1.5 text-xs text-ink-3"><Info className="h-3.5 w-3.5" aria-hidden />Dark mode keeps its own surfaces and uses your main color only when it stays readable.</p>
            </Section>
            <Section title="Typography and layout">
              <Row label="Font" htmlFor="font"><div className="w-48"><Select id="font" value={draft.typography.fontFamily} onChange={(e) => patch((d) => { d.typography.fontFamily = e.target.value })}>{Object.keys(FONTS).map((f) => <option key={f}>{f}</option>)}</Select></div></Row>
              <Row label="Sidebar position"><Segmented label="Sidebar position" value={draft.layout.sidebar.position} onChange={(v) => patch((d) => { d.layout.sidebar.position = v })} options={[{ value: 'left', label: 'Left' }, { value: 'right', label: 'Right' }]} /></Row>
              <Row label="Allow collapsing the sidebar" hint="People can shrink it to icons"><Switch label="Allow collapsing the sidebar" checked={draft.layout.sidebar.collapsible} onCheckedChange={(v) => patch((d) => { d.layout.sidebar.collapsible = v })} /></Row>
              <Row label="Show school name and logo in the sidebar" hint="Turn off to show the product name instead"><Switch label="Show school branding" checked={draft.portal.showSchoolBranding} onCheckedChange={(v) => patch((d) => { d.portal.showSchoolBranding = v })} /></Row>
            </Section>
            <WorkspacePreloaderSection
              draft={draft}
              schoolDisplayName={draft.school.name.trim() || organization?.name?.trim() || 'School OS'}
              errors={errors}
              onPatch={patch}
            />
          </>
        )}

        {tab === 'documents' && (
          <>
            <Section title="School names" description="Shown in the sidebar and on report cards.">
              <Field id="schoolName" label="Display name" error={errors.schoolName}>{(a) => <Input {...a} value={draft.school.name} onChange={(e) => patch((d) => { d.school.name = e.target.value })} />}</Field>
              <div className="grid gap-4 sm:grid-cols-2">
                <Field id="shortName" label="Short name" hint="Up to 12 characters" error={errors.shortName}>{(a) => <Input {...a} value={draft.school.shortName} onChange={(e) => patch((d) => { d.school.shortName = e.target.value })} />}</Field>
                <Field id="principalName" label="Principal's name" hint="Printed under the principal signature" error={errors.principalName}>{(a) => <Input {...a} value={draft.principalName} onChange={(e) => patch((d) => { d.principalName = e.target.value })} />}</Field>
              </div>
              <Field id="motto" label="Motto" error={errors.motto}>{(a) => <Input {...a} value={draft.school.motto} onChange={(e) => patch((d) => { d.school.motto = e.target.value })} />}</Field>
            </Section>
            <Section title="Report card design" description="What appears on every printed report card.">
              <Row label="Show school logo"><Switch label="Show logo" checked={draft.documents.reportCard.showLogo} onCheckedChange={(v) => patch((d) => { d.documents.reportCard.showLogo = v })} /></Row>
              <Row label="Show school motto"><Switch label="Show motto" checked={draft.documents.reportCard.showSchoolMotto} onCheckedChange={(v) => patch((d) => { d.documents.reportCard.showSchoolMotto = v })} /></Row>
              <Row label="Show watermark"><Switch label="Show watermark" checked={draft.documents.reportCard.showWatermark} onCheckedChange={(v) => patch((d) => { d.documents.reportCard.showWatermark = v })} /></Row>
              <Field id="watermark" label="Watermark text" hint="Faint text across the page" error={errors.watermark}>{(a) => <Input {...a} value={draft.assets.watermark} onChange={(e) => patch((d) => { d.assets.watermark = e.target.value })} />}</Field>
            </Section>
            <Section title="School logo" description="Shown on the sign-in page, in the sidebar and on report cards.">
              <LogoSection />
            </Section>
            <StudentIdCardSettings canEdit={canEdit} />
            <ReportCardBrandingSettings branchId={active?.id} canEdit={canEdit} />
            <Section title="Report card fee clearance policy" description="Control whether parents with unpaid or partially paid fees can view published report cards.">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <p className="text-sm text-ink-2">Configured by the School Owner under Payment settings.</p>
                <Button variant="secondary" size="sm" asChild>
                  <Link to={`/${slug}/admin/payment-settings#report-card-fee-policy` as never}>Manage fee clearance policy</Link>
                </Button>
              </div>
            </Section>
          </>
        )}

        {tab === 'regional' && (
          <Section title="Language and region" description="How dates, times and money appear across the app.">
            <div className="grid gap-4 sm:grid-cols-2">
              <Field id="locale" label="Locale" hint="For example en-NG" error={errors.locale}>{(a) => <Input {...a} value={loc.locale} onChange={(e) => patch((d) => { d.localization.locale = e.target.value })} />}</Field>
              <Field id="timezone" label="Time zone" error={errors.timezone}>{(a) => <Combobox id={a.id} invalid={a['aria-invalid']} value={loc.timezone} onChange={(v) => v && patch((d) => { d.localization.timezone = v })} options={TIMEZONES.map((z) => ({ value: z, label: z }))} />}</Field>
              <Field id="currency" label="Currency" error={errors.currency}>
                {(a) => <Select {...a} value={loc.currency} onChange={(e) => { const c = CURRENCIES.find((x) => x.code === e.target.value); patch((d) => { d.localization.currency = e.target.value; if (c) d.localization.currencySymbol = c.symbol }) }}>
                  {!CURRENCIES.some((c) => c.code === loc.currency) && <option>{loc.currency}</option>}
                  {CURRENCIES.map((c) => <option key={c.code} value={c.code}>{c.code} · {c.name}</option>)}
                </Select>}
              </Field>
              <Field id="symbol" label="Currency symbol" error={errors.currencySymbol}>{(a) => <Input {...a} value={loc.currencySymbol} onChange={(e) => patch((d) => { d.localization.currencySymbol = e.target.value })} />}</Field>
              <Field id="dateFormat" label="Date format">{(a) => <Select {...a} value={loc.dateFormat} onChange={(e) => patch((d) => { d.localization.dateFormat = e.target.value as BrandConfig['localization']['dateFormat'] })}>{DATE_FORMATS.map((f) => <option key={f}>{f}</option>)}</Select>}</Field>
              <div className="space-y-1.5"><p className="text-sm font-medium text-ink">Time format</p><Segmented label="Time format" value={loc.timeFormat} onChange={(v) => patch((d) => { d.localization.timeFormat = v })} options={[{ value: '24-hour', label: '24-hour' }, { value: '12-hour', label: '12-hour' }]} /></div>
            </div>
            <div className="rounded-lg bg-surface-2 p-3 text-sm text-ink-2" aria-live="polite">
              <p className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-3">Preview</p>
              <p>{formatDate(sample, loc)} · {formatDateTime(now, loc)} · {formatMoney(125000.5, loc)}</p>
            </div>
          </Section>
        )}

        {tab === 'admissions' && (
          <>
            <Section title="How admission numbers are assigned" description="Choose one. This applies to every new student you enroll one by one.">
              <Segmented label="Admission numbering" value={adm.enabled ? 'auto' : 'manual'} onChange={(v) => patch((d) => { d.admissionConfig.enabled = v === 'auto' })}
                options={[{ value: 'auto', label: 'Automatic' }, { value: 'manual', label: 'I type each number' }]} />
              {adm.enabled
                ? <p className="text-sm text-ink-2">The system gives each new student the next number in the format below. People enrolling students don't type one.</p>
                : <p className="text-sm text-ink-2">The person enrolling a student types the admission number. It's checked against existing students, and a number that is already used can't be saved. Your automatic settings are kept in case you switch back.</p>}
            </Section>

            {adm.enabled && (
              <Section title="Automatic numbering" description="Set up the format once.">
                <Field id="format" label="Format" hint="Click a part to add it" error={errors.admissionFormat}>
                  {(a) => (<>
                    <Input {...a} className="font-mono" value={adm.format} onChange={(e) => patch((d) => { d.admissionConfig.format = e.target.value })} />
                    <div className="mt-2 flex flex-wrap gap-1.5">
                      {['{PREFIX}', '{SEPARATOR}', '{YEAR}', '{BRANCH}', '{SEQ}'].map((tok) => <button key={tok} type="button" onClick={() => patch((d) => { d.admissionConfig.format += tok })} className="rounded-md border border-line bg-surface-2 px-2 py-1 font-mono text-xs hover:border-brand">{tok}</button>)}
                    </div>
                  </>)}
                </Field>
                <div className="grid gap-4 sm:grid-cols-3">
                  <Field id="prefix" label="Prefix" error={errors.prefix}>{(a) => <Input {...a} value={adm.prefix} onChange={(e) => patch((d) => { d.admissionConfig.prefix = e.target.value })} />}</Field>
                  <Field id="separator" label="Separator" error={errors.separator}>{(a) => <Input {...a} value={adm.separator} onChange={(e) => patch((d) => { d.admissionConfig.separator = e.target.value })} />}</Field>
                  <Field id="padding" label="Number length" error={errors.paddingLength}>{(a) => <Input {...a} type="number" min={1} max={10} step={1} value={adm.paddingLength} onChange={(e) => patch((d) => { d.admissionConfig.paddingLength = Number(e.target.value) })} />}</Field>
                </div>
                <div className="space-y-1.5"><p className="text-sm font-medium text-ink">Start numbering again</p><Segmented label="Sequence reset" value={adm.sequenceReset} onChange={(v) => patch((d) => { d.admissionConfig.sequenceReset = v })} options={[{ value: 'YEARLY', label: 'Every year' }, { value: 'NEVER', label: 'Never' }]} /></div>
                <div className="space-y-1.5"><p className="text-sm font-medium text-ink">Counter scope</p><Segmented label="Counter scope" value={adm.counterScope} onChange={(v) => patch((d) => { d.admissionConfig.counterScope = v })} options={[{ value: 'GLOBAL', label: 'Global' }, { value: 'BRANCH', label: 'Per Branch' }]} /></div>
                <div className="space-y-1.5"><p className="text-sm font-medium text-ink">Current number</p>
                  {adm.counterScope === 'GLOBAL' ? (
                    <Field id="counter" label="Current number" hint="Managed by the system. It keeps counting as students are admitted, and can't be changed here.">{(a) => <Input {...a} readOnly disabled value={adm.currentSequenceCounter} />}</Field>
                  ) : (
                    <Field id="counter" label="Current number" hint="Managed per branch by the system. Each campus has its own independent sequence.">{(a) => <Input {...a} readOnly disabled value="Per branch" />}</Field>
                  )}
                </div>
                <div className="rounded-lg bg-surface-2 p-3 text-sm" aria-live="polite">
                  <p className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-3">Next admission number preview</p>
                  <p className="font-mono text-base text-ink">{formatAdmissionNumber(adm, adm.currentSequenceCounter, undefined, active?.code || 'CAMPUS')}</p>
                  {adm.format.includes('{BRANCH}') && (
                    <p className="mt-1 text-xs text-ink-3">
                      Preview reflects branch code <span className="font-mono font-medium text-ink">{active?.code || 'CAMPUS'}</span> for {active?.name ?? 'active campus'}.
                    </p>
                  )}
                  {adm.counterScope === 'BRANCH' && adm.format.includes('{BRANCH}') && (
                    <p className="mt-1 text-xs text-ink-3">
                      Current sequence for <span className="font-mono font-medium text-ink">{active?.code || 'CAMPUS'}</span>: {adm.currentSequenceCounter}
                    </p>
                  )}
                </div>
                {adm.format.includes('{BRANCH}') && (
                  <div className="rounded-lg border border-line bg-surface-2 p-3 text-sm text-ink-2 space-y-1">
                    <p className="font-medium text-ink flex items-center gap-1.5">
                      <Info className="h-4 w-4 text-brand shrink-0" aria-hidden />
                      Branch formatting enabled
                    </p>
                    <p className="text-xs">
                      When using <code className="font-mono font-bold text-ink">{'{BRANCH}'}</code>, each campus must have its unique code configured under Campuses.
                    </p>
                    {branches.some((b) => !b.code?.trim()) && (
                      <p className="text-xs text-danger font-medium">
                        Campuses without a code: {branches.filter((b) => !b.code?.trim()).map((b) => b.name).join(', ')}. Set them in Campuses before admitting students.
                      </p>
                    )}
                  </div>
                )}
              </Section>
            )}
          </>
        )}
      </div>

      {canEdit && dirty && (
        <div role="region" aria-label="Unsaved changes" className="sticky bottom-0 -mx-4 mt-4 flex items-center justify-between gap-3 border-t border-line bg-surface px-4 py-3 sm:-mx-6 sm:px-6 lg:-mx-8 lg:px-8">
          <p className="text-sm text-ink-2">You have unsaved changes. The preview applies to you only until you save.</p>
          <div className="flex gap-2"><Button variant="secondary" onClick={() => { setDraft(structuredClone(brand)); setErrors({}) }}>Discard</Button><Button loading={save.isPending} onClick={onSave}>Save changes</Button></div>
        </div>
      )}
    </div>
  )
}

export function OrganizationPage() {
  const { has, hasSchoolWide } = usePermissions()
  const { loading, organization } = useBrand()
  const slug = useAuth((s) => s.tenantSlug)!
  const canExport = hasSchoolWide('SCHOOL_EXPORT')
  const canDelete = hasSchoolWide('SCHOOL_DELETE')
  const showDetails = has('SCHOOL_VIEW')
  const showBranding = has('SCHOOL_SETTINGS_VIEW')
  const showModules = has('MODULE_SETTINGS_VIEW')
  const entitlements = useSchoolEntitlements()
  const planAllowsDetails = entitlements.allows(ENTITLEMENTS.ORGANIZATION_SETTINGS)
  const planAllowsBranding = entitlements.allows(ENTITLEMENTS.BRANDING)
  const canEditDetails = has('SCHOOL_UPDATE') && planAllowsDetails
  const canEditBranding = has('SCHOOL_SETTINGS_UPDATE') && planAllowsBranding
  const tabs = useMemo(() => [
    ...(showDetails ? [{ value: 'details' as Tab, label: 'School details' }] : []),
    ...(showBranding ? [{ value: 'appearance' as Tab, label: 'Appearance' }, { value: 'documents' as Tab, label: 'Names & documents' }, { value: 'regional' as Tab, label: 'Language & region' }, { value: 'admissions' as Tab, label: 'Admissions' }] : []),
    ...(showModules ? [{ value: 'modules' as Tab, label: 'Modules' }] : []),
    ...((canExport || canDelete) ? [{ value: 'danger' as Tab, label: 'Danger zone' }] : []),
  ], [showDetails, showBranding, showModules, canExport, canDelete])
  const requestedTab = typeof window !== 'undefined' ? (new URLSearchParams(window.location.search).get('tab') as Tab | null) : null
  const [tab, setTab] = useState<Tab>(() => (requestedTab && tabs.some((t) => t.value === requestedTab) ? requestedTab : tabs[0]?.value ?? 'details'))
  if (tabs.length === 0) return <ForbiddenPage />
  const readOnly = (tab === 'danger' || tab === 'modules') ? false : tab === 'details' ? !canEditDetails : !canEditBranding
  const planBlocked = entitlements.ready && tab !== 'danger' && tab !== 'modules'
    && (tab === 'details' ? has('SCHOOL_UPDATE') && !planAllowsDetails : has('SCHOOL_SETTINGS_UPDATE') && !planAllowsBranding)

  return (
    <>
      <PageHeader title="Organization settings" description="Your school's identity, look and regional settings." actions={readOnly ? <Badge tone="warn">View only</Badge> : undefined} />
      <Tabs label="Settings sections" value={tab} onChange={setTab} tabs={tabs} />
      {loading ? <div className="space-y-4"><Skeleton className="h-40 w-full" /><Skeleton className="h-40 w-full" /></div>
        : !organization && (tab === 'details' || tab === 'danger') ? (
          <div className="rounded-lg border border-warn bg-warn-soft p-4 text-sm text-warn">
            Organization details are unavailable right now. Data export and deletion rights are not affected by
            subscription status; please retry or contact platform support if this persists.
          </div>
        )
        : tab === 'details' ? <IdentityForm key={organization?.id} canEdit={canEditDetails} />
        : tab === 'modules' ? <ModuleSettingsSection />
        : tab === 'danger' ? <DangerZone slug={slug} organization={organization!} canExport={canExport} canDelete={canDelete} />
        : <BrandingEditor key={JSON.stringify(organization?.brandingConfig ?? null)} tab={tab} canEdit={canEditBranding} />}
      {planBlocked
        ? <p className="mt-2 text-sm text-warn">Your school's current subscription does not include these settings. View your plan to see what is available.</p>
        : readOnly && <p className="mt-2 text-sm text-ink-3">You can see these settings but not change them. Ask a school administrator if something needs updating.</p>}
    </>
  )
}

const GRACE_DAYS = 30

function formatRelativeDate(iso: string | undefined | null) {
  if (!iso) return '—'
  const d = new Date(iso)
  return d.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

// ---------------- danger zone (organizations/me) ----------------
function usePollExports(enabled: boolean) {
  const { data: exports, isPending, refetch } = useQuery({ queryKey: tenantLifecycleExportsKey, queryFn: listTenantExports, enabled, refetchInterval: enabled ? 5000 : false })
  return { exports, isPending, refetch }
}

function DangerZone({ slug, organization, canExport, canDelete }: { slug: string; organization: { name?: string | null; slug?: string | null; lifecycleStatus?: string | null; deletionScheduledFor?: string | null; deletionReason?: string | null }; canExport: boolean; canDelete: boolean }) {
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const { exports, isPending: exportLoading, refetch: refetchExports } = usePollExports(canExport)
  const [exportOpen, setExportOpen] = useState(false)
  const [exporting, setExporting] = useState(false)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [confirm, setConfirm] = useState<{ confirmSlug: string; reason: string; password: string; code: string }>({ confirmSlug: '', reason: '', password: '', code: '' })
  const [stepError, setStepError] = useState<string | null>(null)

  const requestExport = async () => {
    setStepError(null)
    setExporting(true)
    try {
      await requestTenantExport()
      toast('Export started. It will be ready shortly.', 'ok')
      await qc.invalidateQueries({ queryKey: tenantLifecycleExportsKey })
    } catch (e) { setStepError(normalizeError(e).message) } finally { setExporting(false) }
  }

  const handleDownload = (id: string) => {
    setExporting(true)
    downloadTenantExport(id).then((blob) => {
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `${slug}-data-${new Date().toISOString().slice(0, 10)}.zip`
      document.body.appendChild(a)
      a.click()
      document.body.removeChild(a)
      URL.revokeObjectURL(url)
      toast('Download started.', 'ok')
    }).catch((e) => toast(normalizeError(e).message, 'danger')).finally(() => setExporting(false))
  }

  const requestDeletion = async () => {
    setStepError(null)
    setDeleting(true)
    try {
      await requestTenantDeletion({ confirmSlug: confirm.confirmSlug, reason: confirm.reason, password: confirm.password, code: confirm.code || undefined })
      toast('Deletion scheduled. You have 30 days to cancel.', 'ok')
      setDeleteOpen(false)
      setConfirm({ confirmSlug: '', reason: '', password: '', code: '' })
      await qc.invalidateQueries({ queryKey: getGetMyOrganizationQueryKey() })
    } catch (e) { setStepError(normalizeError(e).message) } finally { setDeleting(false) }
  }

  const cancelDeletion = async () => {
    setStepError(null)
    setDeleting(true)
    try {
      await cancelTenantDeletion()
      toast('Deletion cancelled. Your school is active again.', 'ok')
      await qc.invalidateQueries({ queryKey: getGetMyOrganizationQueryKey() })
    } catch (e) { setStepError(normalizeError(e).message) } finally { setDeleting(false) }
  }

  const pending = organization.lifecycleStatus === 'PENDING_DELETION'
  const scheduledFor = formatRelativeDate(organization.deletionScheduledFor)

  return (
    <Section title="Danger zone" description="Permanent actions. Nothing here can be undone without a backup.">
      {canExport && (
        <>
          <Section title="Download your data" description="Request a complete archive of your school's data. It includes every row and file we can restore from.">
            <div className="space-y-3">
              <p className="text-sm text-ink-2">Limited to one archive per hour. Previous archives stay available for download.</p>
              <div className="flex items-center gap-2">
                <Button onClick={requestExport} disabled={exporting} loading={exporting}>
                  Request data export
                </Button>
                {exportLoading && <span className="text-xs text-ink-3">Preparing…</span>}
              </div>
              <div className="border border-line rounded-lg p-3 bg-surface-2">
                <div className="flex items-center justify-between mb-2 text-sm font-medium text-ink">
                  <span>Exports</span>
                  <Button variant="ghost" size="sm" onClick={() => { refetchExports(); toast('Refreshed.', 'neutral') }}>Refresh</Button>
                </div>
                {(exports?.length ?? 0) === 0 ? (
                  <p className="text-xs text-ink-3">No exports yet.</p>
                ) : (
                  <div className="space-y-2">
                    {(exports ?? []).map((e) => (
                      <div key={e.id} className="flex items-center justify-between gap-3 p-2 border border-line rounded-md text-xs">
                        <div>
                          <div className="font-medium text-ink">{e.status === 'READY' ? 'Ready' : e.status === 'FAILED' ? 'Failed' : 'Preparing'}</div>
                          <div className="text-[10px] text-ink-3">{e.createdAt ? new Date(e.createdAt).toLocaleString() : '—'}</div>
                        </div>
                        <div className="flex items-center gap-2">
                          {e.status === 'READY' && (
                            <Button variant="secondary" size="sm" onClick={() => handleDownload(e.id!)} disabled={exporting} loading={exporting}>Download</Button>
                          )}
                          {e.status === 'FAILED' && <span className="text-[10px] text-danger">{e.failureReason ?? 'Export failed'}</span>}
                          {e.status !== 'READY' && e.status !== 'FAILED' && <span className="text-[10px] text-ink-3">Not ready</span>}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </Section>
        </>
      )}
      {canDelete && (
        <>
          {pending ? (
            <Section title="Deletion scheduled" description="Your school is set for deletion. It keeps working until the date below. Cancel to stop it.">
              <div className="space-y-3">
                <div className="p-3 border border-amber-300/40 bg-amber-50 rounded-lg text-sm">
                  <div className="flex items-center gap-2"><AlertTriangle className="h-4 w-4 text-amber-600 shrink-0" /><span className="font-medium text-amber-900">Scheduled for deletion on {scheduledFor}</span></div>
                  <p className="mt-1 text-xs text-amber-800">{organization.deletionReason ?? 'No reason given.'}</p>
                </div>
                <Button variant="secondary" onClick={() => { setDeleteOpen(true) }}>Cancel deletion</Button>
              </div>
            </Section>
          ) : (
            <Section title="Delete this school" description="Erases all data for {slug}. Requires typed confirmation, your password, and a 2FA code if you have one.">
              <div className="space-y-3">
                <p className="text-sm text-ink-2">This removes all students, staff, grades, finance, attendance and files. Permissions, legal records and payment history are kept by the platform.</p>
                <Button variant="danger" onClick={() => { setDeleteOpen(true) }}>Delete school</Button>
              </div>
            </Section>
          )}
        </>
      )}
      {!canExport && !canDelete && (
        <p className="text-xs text-ink-3">You do not have permission to export or delete this school.</p>
      )}

      <Modal
        open={exportOpen || deleteOpen}
        onOpenChange={(o) => { if (!o) { setExportOpen(false); setDeleteOpen(false); setStepError(null) } }}
        title={exportOpen ? 'Request data export' : pending ? 'Cancel deletion' : 'Delete school'}
        description={exportOpen
          ? 'We will build a ZIP archive of every row and file for your school. You will be able to download it when it is ready.'
          : pending
            ? 'Cancelling keeps your school active. The scheduled deletion will be removed.'
            : `Type "${slug}" to confirm you want to delete this school and all of its data.`}
        size="sm"
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => { setExportOpen(false); setDeleteOpen(false); setStepError(null) }}>Cancel</Button>
            {exportOpen && (
              <Button onClick={requestExport} disabled={exporting} loading={exporting}>Request export</Button>
            )}
            {deleteOpen && (
              <form onSubmit={(e) => { e.preventDefault(); requestDeletion() }} className="mt-4 space-y-3 w-full">
                {!pending && (
                  <>
                    <Field id="confirm-slug" label="Type the school address" required error={confirm.confirmSlug !== slug ? 'Type the exact school address to confirm.' : undefined}>
                      {(a) => <Input {...a} {...{ value: confirm.confirmSlug, onChange: (e) => setConfirm({ ...confirm, confirmSlug: e.target.value }) }} placeholder={slug} />}
                    </Field>
                  </>
                )}
                <Field id="deletion-reason" label="Reason (optional)">
                  {(a) => <Input {...a} {...{ value: confirm.reason, onChange: (e) => setConfirm({ ...confirm, reason: e.target.value }) }} placeholder="Why are you closing the school?" />}
                </Field>
                <Field id="deletion-password" label="Current password" required error={!confirm.password ? 'Enter your current password.' : undefined}>
                  {(a) => <Input {...a} {...{ value: confirm.password, onChange: (e) => setConfirm({ ...confirm, password: e.target.value }) }} type="password" />}
                </Field>
                <Field id="deletion-code" label="2FA code (if enabled)" hint="Only if you have two-factor authentication on this account.">
                  {(a) => <Input {...a} {...{ value: confirm.code, onChange: (e) => setConfirm({ ...confirm, code: e.target.value }) }} />}
                </Field>
                {stepError && <p role="alert" className="text-sm text-danger">{stepError}</p>}
                <div className="flex justify-end gap-2">
                  <Button variant="secondary" type="button" onClick={() => setDeleteOpen(false)}>Cancel</Button>
                  <Button type="submit" disabled={deleting} loading={deleting}>{pending ? 'Cancel deletion' : 'Delete school'}</Button>
                </div>
              </form>
            )}
          </div>
        }
      >
        {deleteOpen && pending && (
          <div className="p-3 border border-amber-300/40 bg-amber-50 rounded-lg text-sm text-amber-900">
            <div className="flex items-center gap-2"><AlertTriangle className="h-4 w-4 shrink-0" /><span className="font-semibold">Scheduled for deletion on {scheduledFor}</span></div>
            <p className="mt-1 text-xs text-amber-800">{organization.deletionReason ?? 'No reason given.'}</p>
          </div>
        )}
      </Modal>
    </Section>
  )
}
