import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, Check, Copy, Eye, FilePlus2, LayoutTemplate, Loader2, Lock, Plus, Save, Send, Settings2, SlidersHorizontal, Users } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { useBrand } from '@/features/settings/brand-context'
import { useSectionOptions, useSessionTerm, sectionLabel } from '@/features/academics/options'
import { useGetCampuses } from '@/lib/api/generated/endpoints/branch-controller/branch-controller'
import { useListClasses } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Combobox, Select, Switch, type ComboOption } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Modal, ConfirmDialog, PromptDialog } from '@/components/ui/dialog'
import {
  activateTemplate, createTemplate, deactivateTemplate, deleteAssignment, duplicateTemplate, getTemplate,
  getTraitScores, listAssignments, listCustomSections, listScales, listTemplates, listTraitCategories,
  renameTemplate, saveAssignment, saveCustomSection, saveCustomValue, saveScale, saveStaticValue, saveTemplateConfig,
  saveTrait, saveTraitCategory, saveTraitScores, setScaleActive,
  type CustomField, type CustomSection, type RatingScale, type RenderData, type ReportCardConfig,
  type TemplateAssignment, type TemplateDetail, type TemplateSummary, type TraitCategory,
} from '@/lib/api/report-card-designer'
import { blankConfig, configFromTemplate, sampleRenderData } from './sample-preview'
import type { PdfFonts } from '../report-card-document'
import { fetchSchoolLogoDataUrl } from '../pdf-image'
import { getRenderer } from '../renderer-registry'

type Tab = 'gallery' | 'design' | 'assessment' | 'custom' | 'assignments' | 'entry'
const SECTION_KEYS = [
  'SCHOOL_HEADER', 'SESSION_TERM', 'STUDENT_PROFILE', 'ACADEMIC_RESULTS', 'ACADEMIC_SUMMARY',
  'GRADING_LEGEND', 'ATTENDANCE', 'AFFECTIVE_ASSESSMENT', 'PSYCHOMOTOR_ASSESSMENT',
  'TEACHER_REMARKS', 'PRINCIPAL_REMARKS', 'SIGNATURES', 'STAMP', 'NEXT_TERM', 'CUSTOM_SECTIONS', 'FOOTER', 'WATERMARK',
]
const LABELS: Record<string, string> = {
  SCHOOL_HEADER: 'School identity & header', SESSION_TERM: 'Session and term', STUDENT_PROFILE: 'Student information',
  ACADEMIC_RESULTS: 'Academic results', ACADEMIC_SUMMARY: 'Academic summary', GRADING_LEGEND: 'Grading scale',
  ATTENDANCE: 'Attendance', AFFECTIVE_ASSESSMENT: 'Affective assessment', PSYCHOMOTOR_ASSESSMENT: 'Psychomotor assessment',
  TEACHER_REMARKS: 'Teacher remarks', PRINCIPAL_REMARKS: 'Principal remarks', SIGNATURES: 'Signatures',
  STAMP: 'School stamp', NEXT_TERM: 'Next term information', CUSTOM_SECTIONS: 'Custom sections', FOOTER: 'Footer', WATERMARK: 'Watermark',
}

export function ReportCardDesignerPage() {
  const { has } = usePermissions()
  const slug = useAuth((s) => s.tenantSlug)!
  const canManage = has('REPORT_CARD_TEMPLATE_UPDATE') || has('REPORT_CARD_TEMPLATE_CREATE') || has('REPORT_CARD_TEMPLATE_ACTIVATE')
  const canAssign = has('REPORT_CARD_TEMPLATE_ASSIGN')
  const canAssess = has('REPORT_CARD_ASSESSMENT_MANAGE')
  const canEnter = has('REPORT_CARD_CUSTOM_DATA_ENTRY')
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const { brand } = useBrand()
  const sections = useSectionOptions()
  const [tab, setTab] = useState<Tab>('gallery')
  const [selected, setSelected] = useState('')
  const [draft, setDraft] = useState<RenderData['config'] | null>(null)
  const [dirty, setDirty] = useState(false)
  const [preview, setPreview] = useState<{ url: string; label: string } | null>(null)
  const [previewBusy, setPreviewBusy] = useState(false)
  const lastPreview = useRef<string | undefined>(undefined)

  const templatesQ = useQuery({ queryKey: ['rc-templates'], queryFn: listTemplates, retry: false })
  const detailQ = useQuery({ queryKey: ['rc-template', selected], queryFn: () => getTemplate(selected), enabled: !!selected, retry: false })
  const assignmentsQ = useQuery({ queryKey: ['rc-assignments'], queryFn: listAssignments, enabled: tab === 'assignments', retry: false })
  const branchesQ = useGetCampuses({ query: { enabled: tab === 'assignments', staleTime: 60_000, retry: false } })
  const classesQ = useListClasses(undefined, { query: { enabled: tab === 'assignments', staleTime: 60_000, retry: false } })
  const categoriesQ = useQuery({ queryKey: ['rc-categories'], queryFn: listTraitCategories, enabled: tab === 'assessment' || tab === 'entry', retry: false })
  const scalesQ = useQuery({ queryKey: ['rc-scales'], queryFn: listScales, enabled: tab === 'assessment' || tab === 'entry', retry: false })
  const customQ = useQuery({ queryKey: ['rc-custom-sections'], queryFn: listCustomSections, enabled: tab === 'custom' || tab === 'entry', retry: false })

  useEffect(() => {
    if (detailQ.data) { setDraft(configFromTemplate(detailQ.data.config)); setDirty(false) }
  }, [detailQ.data])

  const patch = (update: (current: RenderData['config']) => RenderData['config']) => {
    setDraft((current) => { const next = update(current ?? blankConfig()); return next })
    setDirty(true)
  }

  const refresh = () => Promise.all([
    qc.invalidateQueries({ queryKey: ['rc-templates'] }),
    qc.invalidateQueries({ queryKey: ['rc-template', selected] }),
    qc.invalidateQueries({ queryKey: ['rc-assignments'] }),
    qc.invalidateQueries({ queryKey: ['rc-categories'] }),
    qc.invalidateQueries({ queryKey: ['rc-custom-sections'] }),
  ])

  const create = useMutation({
    mutationFn: ({ name, baseKey }: { name: string; baseKey?: string }) => createTemplate(name, undefined, baseKey),
    onSuccess: async (result) => { await refresh(); setSelected(result.template.id); setTab('design'); toast('Template created.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  const duplicate = useMutation({
    mutationFn: ({ id, name }: { id: string; name: string }) => duplicateTemplate(id, name),
    onSuccess: async (result) => { await refresh(); setSelected(result.template.id); setTab('design'); toast('Template duplicated. You can customise the copy.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  const save = useMutation({
    mutationFn: ({ publish }: { publish: boolean }) => saveTemplateConfig(selected, draft!, publish),
    onSuccess: async () => { await refresh(); setDirty(false); toast('Template saved.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  const activate = useMutation({
    mutationFn: (id: string) => activateTemplate(id),
    onSuccess: async () => { await refresh(); toast('Template activated.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  const deactivate = useMutation({
    mutationFn: (id: string) => deactivateTemplate(id),
    onSuccess: async () => { await refresh(); toast('Template deactivated.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  const rename = useMutation({
    mutationFn: ({ id, name }: { id: string; name: string }) => renameTemplate(id, name),
    onSuccess: async () => { await refresh(); toast('Template renamed.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })

  const showPreview = async (config: RenderData['config'], name: string, templateKey?: string) => {
    setPreviewBusy(true)
    try {
      const [{ pdf }, { createElement }, { registerPdfFonts }] = await Promise.all([
        import('@react-pdf/renderer'), import('react'), import('../pdf-fonts'),
      ])
      const fonts: PdfFonts = registerPdfFonts()
      const sample = sampleRenderData(config, name)
      const logo = brand.assets.logo ?? await fetchSchoolLogoDataUrl() ?? null
      const previewBrand = logo === brand.assets.logo ? brand : { ...brand, assets: { ...brand.assets, logo } }
      const Renderer = getRenderer(templateKey || 'LEGACY')
      const blob = await pdf(createElement(Renderer, {
        data: sample, brand: previewBrand, schoolName: brand.school.name || 'Sample School', fonts, signatoryImages: {}, templateKey: templateKey || 'LEGACY',
      } as never) as never).toBlob()
      if (lastPreview.current) URL.revokeObjectURL(lastPreview.current)
      lastPreview.current = URL.createObjectURL(blob)
      setPreview({ url: lastPreview.current, label: name })
    } catch (e) {
      toast(normalizeError(e).message || 'Could not build the preview.', 'danger')
    } finally { setPreviewBusy(false) }
  }
  useEffect(() => () => { if (lastPreview.current) URL.revokeObjectURL(lastPreview.current) }, [])

  const tabs: { key: Tab; label: string; icon: typeof LayoutTemplate }[] = [
    { key: 'gallery', label: 'Templates', icon: LayoutTemplate },
    { key: 'design', label: 'Designer', icon: SlidersHorizontal },
    { key: 'assessment', label: 'Assessments', icon: Users },
    { key: 'custom', label: 'Custom sections', icon: FilePlus2 },
    { key: 'assignments', label: 'Assignments', icon: Settings2 },
    { key: 'entry', label: 'Student data', icon: Eye },
  ]

  return (
    <>
      <PageHeader
        title="Report card designer"
        description="Choose a template, customise it, or design your own. Preview and PDF use the same rendering engine."
        actions={has('SCHOOL_SETTINGS_UPDATE') ? (
          <Button variant="secondary" size="sm" asChild>
            <Link to={`/${slug}/admin/payment-settings#report-card-fee-policy` as never}>
              <Lock className="h-4 w-4" aria-hidden />
              Fee clearance policy
            </Link>
          </Button>
        ) : undefined}
      />
      <nav aria-label="Report card designer sections" className="mb-5 flex flex-wrap gap-1 rounded-xl border border-line bg-surface p-1">
        {tabs.map((t) => <button key={t.key} type="button" onClick={() => setTab(t.key)} aria-current={tab === t.key}
          className={`inline-flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium ${tab === t.key ? 'bg-brand-soft text-brand' : 'text-ink-2 hover:bg-surface-2'}`}>
          <t.icon className="h-4 w-4" aria-hidden />{t.label}</button>)}
      </nav>

      {tab === 'gallery' && <GalleryTab templates={templatesQ.data} loading={templatesQ.isPending} error={templatesQ.error}
        onRetry={() => templatesQ.refetch()} onSelect={(id) => { setSelected(id); setTab('design') }}
        onCreate={(name, baseKey) => { if (name?.trim()) create.mutate({ name: name.trim(), baseKey }) }}
        onDuplicate={(t, name) => { if (name?.trim()) duplicate.mutate({ id: t.id, name: name.trim() }) }}
        onActivate={(id) => activate.mutate(id)} onDeactivate={(id) => deactivate.mutate(id)}
        onRename={(t, name) => { if (name?.trim()) rename.mutate({ id: t.id, name: name.trim() }) }}
        onPreview={(t) => getTemplate(t.id).then((d) => showPreview(configFromTemplate(d.config), t.name, t.builtInKey || undefined))}
        busy={create.isPending || duplicate.isPending || activate.isPending || deactivate.isPending}
        canManage={canManage} />}

      {tab === 'design' && (!selected ? <EmptyState title="Choose a template" description="Select a template from the gallery to start designing." action={<Button onClick={() => setTab('gallery')}>Open templates</Button>} />
        : detailQ.isPending ? <Skeleton className="h-96 w-full" />
        : detailQ.isError ? <ErrorState error={detailQ.error} onRetry={() => detailQ.refetch()} />
        : draft ? <DesignerTab detail={detailQ.data!} draft={draft} patch={patch} dirty={dirty}
            categories={categoriesQ.data} customSections={customQ.data}
            onSave={(publish) => save.mutate({ publish })} saving={save.isPending}
            onPreview={() => showPreview(draft, detailQ.data!.template.name, detailQ.data?.template?.builtInKey || undefined)} previewBusy={previewBusy}
            canManage={canManage} /> : null)}

      {tab === 'assessment' && <AssessmentTab categories={categoriesQ.data} scales={scalesQ.data}
        loading={categoriesQ.isPending || scalesQ.isPending} canManage={canAssess} onRefresh={refresh} />}

      {tab === 'custom' && <CustomSectionsTab sections={customQ.data} scales={scalesQ.data} templates={templatesQ.data} loading={customQ.isPending}
        canManage={canManage} onRefresh={refresh} />}

      {tab === 'assignments' && <AssignmentsTab assignments={assignmentsQ.data} templates={templatesQ.data}
        sections={sections.options}
        branches={(branchesQ.data ?? []).filter((branch) => branch.id).map((branch) => ({ value: branch.id!, label: branch.name ?? 'Branch' }))}
        classOptions={(classesQ.data ?? []).filter((item) => item.id && item.isActive !== false).map((item) => ({ value: item.id!, label: item.name ?? 'Class' }))}
        loading={assignmentsQ.isPending || branchesQ.isPending || classesQ.isPending} canAssign={canAssign}
        onSaved={async () => { await refresh(); toast('Assignment saved.', 'ok') }}
        onDelete={async (id) => { await deleteAssignment(id); await refresh(); toast('Assignment removed.', 'ok') }} />}

      {tab === 'entry' && <StudentDataTab categories={categoriesQ.data} scales={scalesQ.data} sections={customQ.data}
        sectionOptions={sections.options} canEnter={canEnter} onSaved={refresh} />}

      {preview && <div className="fixed inset-0 z-50 flex flex-col bg-black/50 p-4" role="dialog" aria-label={`Design preview: ${preview.label}`}>
        <div className="mx-auto flex w-full max-w-5xl flex-1 flex-col overflow-hidden rounded-xl bg-surface">
          <div className="flex items-center justify-between gap-3 border-b border-line px-4 py-3">
            <div><p className="font-semibold text-ink">Design preview — sample data</p><p className="text-xs text-ink-3">{preview.label}. This preview is not a published report card.</p></div>
            <Button variant="secondary" size="sm" onClick={() => { URL.revokeObjectURL(preview.url); lastPreview.current = undefined; setPreview(null) }}>Close</Button>
          </div>
          <iframe title={`Design preview for ${preview.label}`} src={`${preview.url}#toolbar=0&navpanes=0`} className="min-h-0 flex-1 w-full" />
        </div>
      </div>}
    </>
  )
}

function GalleryTab({ templates, loading, error, onRetry, onSelect, onCreate, onDuplicate, onActivate, onDeactivate, onRename, onPreview, busy, canManage }: {
  templates?: TemplateSummary[]; loading: boolean; error: unknown; onRetry: () => void
  onSelect: (id: string) => void; onCreate: (name: string, baseKey?: string) => void; onDuplicate: (t: TemplateSummary, name: string) => void
  onActivate: (id: string) => void; onDeactivate: (id: string) => void; onRename: (t: TemplateSummary, name: string) => void
  onPreview: (t: TemplateSummary) => void; busy: boolean; canManage: boolean
}) {
  const [createPrompt, setCreatePrompt] = useState<{ open: boolean; baseKey?: string }>({ open: false })
  const [duplicatePrompt, setDuplicatePrompt] = useState<{ open: boolean; template?: TemplateSummary }>({ open: false })
  const [renamePrompt, setRenamePrompt] = useState<{ open: boolean; template?: TemplateSummary }>({ open: false })
  if (loading) return <Skeleton className="h-64 w-full" />
  if (error) return <ErrorState error={error} onRetry={onRetry} />
  return (
    <div className="space-y-5">
      <Card className="flex flex-wrap items-center justify-between gap-3 p-4">
        <div><p className="font-semibold text-ink">Start from a ready-made design or from scratch</p><p className="text-sm text-ink-2">Preview any template first. Built-in templates can be duplicated and customised.</p></div>
        {canManage
          ? <div className="flex gap-2"><Button variant="secondary" onClick={() => setCreatePrompt({ open: true, baseKey: 'MODERN' })} loading={busy}><Copy className="h-4 w-4" aria-hidden />Use Modern</Button>
              <Button onClick={() => setCreatePrompt({ open: true })} loading={busy}><FilePlus2 className="h-4 w-4" aria-hidden />Create my own</Button></div>
          : <p className="text-sm text-ink-3">Read-only access. Ask an administrator for template permissions to create or customise a design.</p>}
      </Card>
      <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        {(templates ?? []).map((t) => (
          <Card key={t.id} className="flex flex-col gap-3 p-4">
            <div className="flex items-start justify-between gap-2">
              <div><p className="font-semibold text-ink">{t.name}</p><p className="mt-1 text-xs text-ink-3">{t.description || 'A school report-card template.'}</p></div>
              {t.active && <Badge tone="ok">Active</Badge>}
            </div>
            <p className="text-xs text-ink-3">Version {Math.max(t.activeVersionNumber, t.draftVersionNumber)} · {t.builtInKey ? 'Built in' : 'Custom'}</p>
            <div className="mt-auto flex flex-wrap gap-2">
              <Button size="sm" variant="secondary" onClick={() => onPreview(t)}><Eye className="h-4 w-4" aria-hidden />Preview</Button>
              {canManage && <Button size="sm" variant="secondary" onClick={() => onSelect(t.id)}>Design</Button>}
              {canManage && <Button size="sm" variant="secondary" onClick={() => setDuplicatePrompt({ open: true, template: t })} loading={busy}>Duplicate</Button>}
              {!t.builtInKey && canManage && <Button size="sm" variant="ghost" onClick={() => setRenamePrompt({ open: true, template: t })}>Rename</Button>}
              {canManage && (t.active
                ? <Button size="sm" variant="ghost" onClick={() => onDeactivate(t.id)} loading={busy}>Deactivate</Button>
                : <Button size="sm" onClick={() => onActivate(t.id)} loading={busy}>Activate</Button>)}
            </div>
          </Card>
        ))}
        {!loading && (templates ?? []).length === 0 && <EmptyState title="No templates yet" description="Create your first report-card template." />}
      </div>

      <PromptDialog
        open={createPrompt.open}
        onOpenChange={(open) => setCreatePrompt({ open, baseKey: createPrompt.baseKey })}
        title="Create new template"
        description="Enter a name for the new report-card template."
        placeholder="Template name"
        defaultValue={createPrompt.baseKey ? `Copy of ${createPrompt.baseKey}` : 'My report card'}
        onSubmit={(name) => { onCreate(name); setCreatePrompt({ open: false }) }}
      />
      <PromptDialog
        open={duplicatePrompt.open}
        onOpenChange={(open) => setDuplicatePrompt({ open, template: duplicatePrompt.template })}
        title="Duplicate template"
        description="Enter a name for the duplicated template."
        placeholder="Template name"
        defaultValue={duplicatePrompt.template ? `Copy of ${duplicatePrompt.template.name}` : ''}
        onSubmit={(name) => { if (duplicatePrompt.template) onDuplicate(duplicatePrompt.template, name); setDuplicatePrompt({ open: false }) }}
      />
      <PromptDialog
        open={renamePrompt.open}
        onOpenChange={(open) => setRenamePrompt({ open, template: renamePrompt.template })}
        title="Rename template"
        description="Enter a new name for the template."
        placeholder="Template name"
        defaultValue={renamePrompt.template?.name ?? ''}
        onSubmit={(name) => { if (renamePrompt.template) onRename(renamePrompt.template, name); setRenamePrompt({ open: false }) }}
      />
    </div>
  )
}

function DesignerTab({ detail, draft, patch, dirty, categories, customSections, onSave, saving, onPreview, previewBusy, canManage }: {
  detail: TemplateDetail; draft: RenderData['config']; patch: (fn: (c: RenderData['config']) => RenderData['config']) => void
  dirty: boolean; categories?: TraitCategory[]; customSections?: CustomSection[]
  onSave: (publish: boolean) => void; saving: boolean; onPreview: () => void; previewBusy: boolean; canManage: boolean
}) {
  const setEnum = (key: keyof RenderData['config'], value: string) => patch((c) => ({ ...c, [key]: value } as RenderData['config']))
  const toggleField = (key: 'studentFields' | 'summaryFields', value: string) => patch((c) => {
    const list = c[key] as string[]
    return { ...c, [key]: list.includes(value) ? list.filter((v) => v !== value) : [...list, value] } as RenderData['config']
  })
  const move = (key: string, direction: number) => patch((c) => {
    const list = [...c.sections].sort((a, b) => a.order - b.order)
    const i = list.findIndex((s) => s.key === key)
    const j = i + direction
    if (i < 0 || j < 0 || j >= list.length) return c
    ;[list[i], list[j]] = [list[j], list[i]]
    return { ...c, sections: list.map((s, index) => ({ ...s, order: index })) }
  })
  const enumSelect = (id: string, label: string, key: keyof RenderData['config'], values: string[]) => (
    <Field id={id} label={label}>{(a) => <Select {...a} value={String(draft[key])} onChange={(e) => setEnum(key, e.target.value)}>
      {values.map((v) => <option key={v} value={v}>{v.charAt(0) + v.slice(1).toLowerCase()}</option>)}
    </Select>}</Field>
  )
  return (
    <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_340px]">
      <div className="space-y-5">
        <Card className="p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div><p className="font-semibold text-ink">{detail.template.name}</p><p className="text-xs text-ink-3">Draft version {detail.template.draftVersionNumber} · Active version {detail.template.activeVersionNumber || 'none'}</p></div>
            <div className="flex flex-wrap gap-2">
              {dirty && <Badge tone="warn">Unsaved changes</Badge>}
              <Button variant="secondary" size="sm" onClick={onPreview} loading={previewBusy}><Eye className="h-4 w-4" aria-hidden />Preview</Button>
              {canManage && <Button size="sm" onClick={() => onSave(false)} loading={saving} disabled={!dirty}><Save className="h-4 w-4" aria-hidden />Save draft</Button>}
              {canManage && <Button size="sm" onClick={() => onSave(true)} loading={saving}><Send className="h-4 w-4" aria-hidden />Publish version</Button>}
            </div>
          </div>
        </Card>

        <Card className="space-y-4 p-4">
          <h2 className="font-semibold text-ink">Appearance and page</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {enumSelect('rc-page-size', 'Page size', 'pageSize', ['A4', 'LETTER'])}
            {enumSelect('rc-orientation', 'Orientation', 'orientation', ['PORTRAIT', 'LANDSCAPE'])}
            {enumSelect('rc-margin', 'Margins', 'margin', ['COMPACT', 'NORMAL', 'WIDE'])}
            {enumSelect('rc-layout', 'Layout preset', 'layoutPreset', ['COMPACT', 'COMFORTABLE', 'SPACIOUS'])}
            {enumSelect('rc-spacing', 'Section spacing', 'sectionSpacing', ['COMPACT', 'NORMAL', 'SPACIOUS'])}
            {enumSelect('rc-font', 'Font', 'font', ['INTER', 'BRICOLAGE', 'SERIF'])}
            {enumSelect('rc-font-size', 'Font size', 'fontSize', ['SMALL', 'NORMAL', 'LARGE'])}
            {enumSelect('rc-header', 'Header style', 'headerStyle', ['BANNER', 'MINIMAL', 'CENTERED'])}
            {enumSelect('rc-footer-style', 'Footer style', 'footerStyle', ['SIMPLE', 'DETAILED', 'NONE'])}
            {enumSelect('rc-table', 'Table style', 'tableStyle', ['PLAIN', 'STRIPED', 'BORDERED'])}
            {enumSelect('rc-border', 'Borders', 'borderStyle', ['NONE', 'LIGHT', 'STRONG'])}
            {enumSelect('rc-signature-layout', 'Signature layout', 'signatureLayout', ['TWO_COLUMN', 'THREE_COLUMN', 'STACKED'])}
          </div>
          <div className="grid gap-4 sm:grid-cols-3">
            {(['primaryColor', 'secondaryColor', 'accentColor'] as const).map((key) => (
              <Field key={key} id={`rc-${key}`} label={key.replace('Color', ' colour')}>
                {(a) => <div className="flex items-center gap-2"><input {...a} type="color" value={draft[key]} onChange={(e) => patch((c) => ({ ...c, [key]: e.target.value }))} className="h-10 w-14 rounded border border-line bg-surface" />
                  <Input value={draft[key]} onChange={(e) => patch((c) => ({ ...c, [key]: e.target.value }))} aria-label={`${key} hex value`} /></div>}
              </Field>
            ))}
          </div>
        </Card>

        <Card className="p-4">
          <h2 className="font-semibold text-ink">Sections and order</h2>
          <p className="mt-1 text-xs text-ink-3">Use the arrows to reorder sections. Disabled sections are hidden from the card and PDF.</p>
          <div className="mt-3 divide-y divide-line">
            {[...draft.sections].sort((a, b) => a.order - b.order).map((section) => (
              <div key={section.key} className="flex flex-wrap items-center gap-3 py-2.5">
                <Switch checked={section.enabled} onCheckedChange={(v) => patch((c) => ({ ...c, sections: c.sections.map((s) => s.key === section.key ? { ...s, enabled: v } : s) }))} label={`Show ${LABELS[section.key] ?? section.key}`} />
                <span className="min-w-40 flex-1 text-sm text-ink">{LABELS[section.key] ?? section.key}</span>
                <Input value={section.title ?? ''} placeholder="Custom heading (optional)" onChange={(e) => patch((c) => ({ ...c, sections: c.sections.map((s) => s.key === section.key ? { ...s, title: e.target.value || null } : s) }))} className="h-9 max-w-64" aria-label={`Heading for ${LABELS[section.key] ?? section.key}`} />
                <Button variant="ghost" size="icon" aria-label={`Move ${section.key} up`} onClick={() => move(section.key, -1)}><ArrowUp className="h-4 w-4" /></Button>
                <Button variant="ghost" size="icon" aria-label={`Move ${section.key} down`} onClick={() => move(section.key, 1)}><ArrowDown className="h-4 w-4" /></Button>
              </div>
            ))}
          </div>
        </Card>

        <Card className="space-y-4 p-4">
          <h2 className="font-semibold text-ink">Fields and information</h2>
          <div className="grid gap-5 sm:grid-cols-2">
            <div><p className="mb-2 text-sm font-medium">Student fields</p><div className="flex flex-wrap gap-2">
              {['NAME', 'ADMISSION_NUMBER', 'PHOTO', 'CLASS', 'SECTION', 'GENDER', 'DATE_OF_BIRTH', 'AGE', 'SESSION', 'TERM'].map((f) => (
                <label key={f} className="inline-flex items-center gap-1.5 rounded-lg border border-line px-2 py-1 text-xs">
                  <input type="checkbox" checked={draft.studentFields.includes(f)} onChange={() => toggleField('studentFields', f)} />{f.replaceAll('_', ' ')}</label>))}
            </div></div>
            <div><p className="mb-2 text-sm font-medium">Academic summary</p><div className="flex flex-wrap gap-2">
              {['TOTAL', 'AVERAGE', 'PERCENTAGE', 'POSITION', 'CLASS_SIZE', 'SUBJECT_COUNT', 'GPA'].map((f) => (
                <label key={f} className="inline-flex items-center gap-1.5 rounded-lg border border-line px-2 py-1 text-xs">
                  <input type="checkbox" checked={draft.summaryFields.includes(f)} onChange={() => toggleField('summaryFields', f)} />{f.replaceAll('_', ' ')}</label>))}
            </div></div>
          </div>
          <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {[
              ['showAssessments', 'Assessment columns', draft.academicResults.showAssessments],
              ['showTotal', 'Total score', draft.academicResults.showTotal],
              ['showGrade', 'Grade', draft.academicResults.showGrade],
              ['showRemark', 'Grade remark', draft.academicResults.showRemark],
              ['showTeacher', 'Teacher name', draft.academicResults.showTeacher],
            ].map(([key, label, value]) => <label key={String(key)} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={!!value} onChange={(e) => patch((c) => ({ ...c, academicResults: { ...c.academicResults, [String(key)]: e.target.checked } }))} />{label}</label>)}
          </div>
        </Card>

        <Card className="space-y-4 p-4">
          <h2 className="font-semibold text-ink">Grading, attendance and remarks</h2>
          <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.gradingLegend.enabled} onChange={(e) => patch((c) => ({ ...c, gradingLegend: { ...c.gradingLegend, enabled: e.target.checked } }))} />Show grading legend</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.gradingLegend.showDescription} onChange={(e) => patch((c) => ({ ...c, gradingLegend: { ...c.gradingLegend, showDescription: e.target.checked } }))} />Grade descriptions</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.attendance.enabled} onChange={(e) => patch((c) => ({ ...c, attendance: { ...c.attendance, enabled: e.target.checked } }))} />Show attendance</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.attendance.showRate} onChange={(e) => patch((c) => ({ ...c, attendance: { ...c.attendance, showRate: e.target.checked } }))} />Attendance rate</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.teacherRemarks.enabled} onChange={(e) => patch((c) => ({ ...c, teacherRemarks: { enabled: e.target.checked } }))} />Teacher remarks</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.principalRemarks.enabled} onChange={(e) => patch((c) => ({ ...c, principalRemarks: { enabled: e.target.checked } }))} />Principal remarks</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.stamp.enabled} onChange={(e) => patch((c) => ({ ...c, stamp: { ...c.stamp, enabled: e.target.checked } }))} />School stamp</label>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.footer.showPageNumber} onChange={(e) => patch((c) => ({ ...c, footer: { ...c.footer, showPageNumber: e.target.checked } }))} />Page numbers</label>
          </div>
        </Card>

        <Card className="space-y-4 p-4">
          <h2 className="font-semibold text-ink">Watermark, next term and footer</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.watermark.enabled} onChange={(e) => patch((c) => ({ ...c, watermark: { ...c.watermark, enabled: e.target.checked } }))} />Enable text watermark</label>
            <Field id="rc-watermark-text" label="Watermark text">{(a) => <Input {...a} value={draft.watermark.text ?? ''} onChange={(e) => patch((c) => ({ ...c, watermark: { ...c.watermark, text: e.target.value || null } }))} />}</Field>
            <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.nextTerm.enabled} onChange={(e) => patch((c) => ({ ...c, nextTerm: { ...c.nextTerm, enabled: e.target.checked } }))} />Show next term information</label>
            <Field id="rc-next-term" label="Next term text">{(a) => <Input {...a} value={draft.nextTerm.text ?? ''} onChange={(e) => patch((c) => ({ ...c, nextTerm: { ...c.nextTerm, text: e.target.value || null } }))} />}</Field>
          </div>
          <Field id="rc-footer-text" label="Footer text">{(a) => <Input {...a} value={draft.footer.text ?? ''} onChange={(e) => patch((c) => ({ ...c, footer: { ...c.footer, text: e.target.value || null } }))} />}</Field>
        </Card>

        <Card className="space-y-3 p-4">
          <h2 className="font-semibold text-ink">Assessment categories and custom sections</h2>
          <p className="text-xs text-ink-3">Select the configured sections this template should display.</p>
          <div className="grid gap-2 sm:grid-cols-2">
            {(categories ?? []).map((c) => <label key={c.id} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.traitCategories.includes(c.id)} onChange={() => patch((old) => ({ ...old, traitCategories: old.traitCategories.includes(c.id) ? old.traitCategories.filter((x) => x !== c.id) : [...old.traitCategories, c.id] }))} />{c.name} <Badge>{c.kind}</Badge></label>)}
            {(customSections ?? []).map((s) => <label key={s.id} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={draft.customSections.includes(s.id)} onChange={() => patch((old) => ({ ...old, customSections: old.customSections.includes(s.id) ? old.customSections.filter((x) => x !== s.id) : [...old.customSections, s.id] }))} />{s.name}</label>)}
          </div>
        </Card>
      </div>

      <div className="space-y-4 xl:sticky xl:top-4 xl:self-start">
        <Card className="p-4"><h2 className="font-semibold text-ink">Template versions</h2>
          <div className="mt-3 space-y-2">{detail.versions.map((v) => <div key={v.id} className="flex items-center justify-between rounded-lg border border-line px-3 py-2 text-sm"><span>Version {v.versionNumber}</span><Badge tone={v.status === 'PUBLISHED' ? 'ok' : 'neutral'}>{v.status}</Badge></div>)}</div>
          <p className="mt-3 text-xs text-ink-3">Published versions are immutable. Finalised report cards keep the version they were issued with.</p>
        </Card>
        <Card className="p-4"><h2 className="font-semibold text-ink">Preview</h2><p className="mt-1 text-xs text-ink-3">Design preview uses clearly labelled sample data and the same renderer as the PDF.</p>
          <Button className="mt-3 w-full" variant="secondary" onClick={onPreview} loading={previewBusy}><Eye className="h-4 w-4" aria-hidden />Preview design</Button>
        </Card>
      </div>
    </div>
  )
}

function AssessmentTab({ categories, scales, loading, canManage, onRefresh }: {
  categories?: TraitCategory[]; scales?: RatingScale[]; loading: boolean; canManage: boolean; onRefresh: () => Promise<unknown>
}) {
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const [categoryName, setCategoryName] = useState('')
  const [categoryKind, setCategoryKind] = useState('AFFECTIVE')
  const [traitNames, setTraitNames] = useState('')
  const [scaleName, setScaleName] = useState('')
  const [scaleValues, setScaleValues] = useState('A = Outstanding\nB = Very good\nC = Good')
  const [activeCategory, setActiveCategory] = useState('')
  const save = useMutation({
    mutationFn: async () => {
      if (categoryName.trim()) {
        const created = await saveTraitCategory(null, { name: categoryName.trim(), kind: categoryKind as TraitCategory['kind'], description: null, sequence: 0, active: true })
        for (const name of traitNames.split('\n').map((n) => n.trim()).filter(Boolean)) {
          await saveTrait(created.id, null, { name, sequence: 0, applicableLevels: [], active: true })
        }
      }
      if (scaleName.trim()) {
        const values = scaleValues.split('\n').map((line, i) => {
          const [value, ...rest] = line.split('=').map((s) => s.trim())
          return { value, label: rest.join(' ') || value, description: null, order: i }
        }).filter((v) => v.value)
        await saveScale({ name: scaleName.trim(), description: null, kind: 'DESCRIPTIVE', values, active: true })
      }
    },
    onSuccess: async () => { await onRefresh(); await qc.invalidateQueries({ queryKey: ['rc-categories'] }); await qc.invalidateQueries({ queryKey: ['rc-scales'] }); setCategoryName(''); setTraitNames(''); setScaleName(''); toast('Assessment configuration saved.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  if (loading) return <Skeleton className="h-64 w-full" />
  return (
    <div className="grid gap-5 lg:grid-cols-2">
      <Card className="space-y-4 p-4">
        <h2 className="font-semibold text-ink">Trait categories</h2>
        <div className="space-y-2">{(categories ?? []).map((c) => <div key={c.id} className="rounded-lg border border-line p-3">
          <button type="button" onClick={() => setActiveCategory(activeCategory === c.id ? '' : c.id)} className="flex w-full items-center justify-between text-left">
            <span className="font-medium text-ink">{c.name} <Badge>{c.kind}</Badge></span><span className="text-xs text-ink-3">{c.traits.length} traits</span></button>
          {activeCategory === c.id && <ul className="mt-2 space-y-1">{c.traits.map((t) => <li key={t.id} className="text-sm text-ink-2">• {t.name}</li>)}</ul>}
        </div>)}</div>
        {!categories?.length && <EmptyState title="No trait categories" description="Add an affective or psychomotor category for your school." />}
      </Card>
      <Card className="space-y-4 p-4">
        <h2 className="font-semibold text-ink">Rating scales</h2>
        <div className="space-y-2">{(scales ?? []).map((s) => <div key={s.id} className="flex items-center justify-between rounded-lg border border-line p-3 text-sm">
          <span>{s.name} <Badge>v{s.versionNumber}</Badge></span><span className="text-ink-3">{s.values.map((v) => v.value).join(', ')}</span></div>)}</div>
      </Card>
      {canManage && <Card className="space-y-4 p-4 lg:col-span-2">
        <h2 className="font-semibold text-ink">Add assessment configuration</h2>
        <div className="grid gap-4 md:grid-cols-2">
          <div className="space-y-3">
            <Field id="rc-category-name" label="Category name">{(a) => <Input {...a} value={categoryName} onChange={(e) => setCategoryName(e.target.value)} placeholder="e.g. Affective traits" />}</Field>
            <Field id="rc-category-kind" label="Category kind">{(a) => <Select {...a} value={categoryKind} onChange={(e) => setCategoryKind(e.target.value)}><option value="AFFECTIVE">Affective</option><option value="PSYCHOMOTOR">Psychomotor</option><option value="CUSTOM">Custom</option></Select>}</Field>
            <Field id="rc-traits" label="Traits (one per line)" hint="Schools define their own traits.">{(a) => <Textarea {...a} value={traitNames} onChange={(e) => setTraitNames(e.target.value)} placeholder={'Punctuality\nNeatness\nCooperation'} />}</Field>
          </div>
          <div className="space-y-3">
            <Field id="rc-scale-name" label="Rating scale name">{(a) => <Input {...a} value={scaleName} onChange={(e) => setScaleName(e.target.value)} placeholder="e.g. Descriptive conduct scale" />}</Field>
            <Field id="rc-scale-values" label="Rating values (one per line)" hint="Format: value = description. Saving with an existing name creates a new version.">{(a) => <Textarea {...a} value={scaleValues} onChange={(e) => setScaleValues(e.target.value)} />}</Field>
          </div>
        </div>
        <Button onClick={() => save.mutate()} loading={save.isPending}>Save configuration</Button>
      </Card>}
    </div>
  )
}

function CustomSectionsTab({ sections, scales, templates, loading, canManage, onRefresh }: {
  sections?: CustomSection[]; scales?: RatingScale[]; templates?: TemplateSummary[]
  loading: boolean; canManage: boolean; onRefresh: () => Promise<unknown>
}) {
  const st = useSessionTerm()
  const [templateId, setTemplateId] = useState('')
  const [contentSection, setContentSection] = useState('')
  const [contentValues, setContentValues] = useState<Record<string, string>>({})
  const versionQ = useQuery({ queryKey: ['rc-template', templateId], queryFn: () => getTemplate(templateId), enabled: !!templateId, retry: false })
  const [name, setName] = useState('')
  const [heading, setHeading] = useState('')
  const [scope, setScope] = useState('STUDENT')
  const [fields, setFields] = useState('note | Long observation | LONG_TEXT | required')
  const toast = useToasts((s) => s.push)
  const save = useMutation({
    mutationFn: () => {
      const parsed: CustomField[] = fields.split('\n').map((line, i) => {
        const [key, label, type, flag] = line.split('|').map((s) => s.trim())
        return { key, label, type: type || 'SHORT_TEXT', required: flag === 'required', visible: true, order: i }
      }).filter((f) => f.key)
      const scale = scales?.[0]
      return saveCustomSection(null, { name: name.trim(), heading: heading || null, description: null, scopeType: scope as CustomSection['scopeType'], fields: parsed.map((f) => f.type === 'RATING' && scale ? { ...f, scaleId: scale.id } : f), sequence: 0, active: true })
    },
    onSuccess: async () => { await onRefresh(); setName(''); setHeading(''); setFields(''); toast('Custom section saved.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  const activeSection = sections?.find((s) => s.id === contentSection)
  const versionId = versionQ.data?.versions[0]?.id
  const saveContent = useMutation({
    mutationFn: () => {
      if (!activeSection) return Promise.resolve()
      if (activeSection.scopeType === 'STATIC') {
        if (!versionId) throw new Error('Choose a template version first.')
        return saveStaticValue(activeSection.id, versionId, contentValues).then(() => undefined)
      }
      if (!st.termId) throw new Error('Choose a term first.')
      return saveCustomValue(activeSection.id, { scopeType: 'TERM', termId: st.termId, values: contentValues }).then(() => undefined)
    },
    onSuccess: async () => { await onRefresh(); setContentValues({}); toast('Section content saved.', 'ok') },
    onError: (e) => toast(normalizeError(e).message || 'Could not save content.', 'danger'),
  })
  if (loading) return <Skeleton className="h-64 w-full" />
  return (
    <div className="grid gap-5 lg:grid-cols-2">
      <Card className="p-4"><h2 className="font-semibold text-ink">Custom sections</h2>
        <div className="mt-3 space-y-2">{(sections ?? []).map((s) => <div key={s.id} className="rounded-lg border border-line p-3">
          <div className="flex items-center justify-between"><span className="font-medium">{s.name}</span><Badge>{s.scopeType}</Badge></div>
          <p className="mt-1 text-xs text-ink-3">{s.fields.map((f) => `${f.label} (${f.type})`).join(' · ')}</p>
        </div>)}</div>
        {!sections?.length && <EmptyState title="No custom sections" description="Create a reusable section with your own fields." />}
      </Card>
      {canManage && <Card className="space-y-3 p-4">
        <h2 className="font-semibold text-ink">Create a custom section</h2>
        <Field id="cs-name" label="Section name" required>{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
        <Field id="cs-heading" label="Display heading">{(a) => <Input {...a} value={heading} onChange={(e) => setHeading(e.target.value)} />}</Field>
        <Field id="cs-scope" label="Content scope">{(a) => <Select {...a} value={scope} onChange={(e) => setScope(e.target.value)}><option value="STUDENT">Student-specific</option><option value="TERM">Term-specific</option><option value="STATIC">Template static</option></Select>}</Field>
        <Field id="cs-fields" label="Fields (one per line)" hint="Format: key | label | type | required. Types: SHORT_TEXT, LONG_TEXT, NUMBER, RATING, SELECT, DATE, CHECKBOX, TABLE, RICH_TEXT.">{(a) => <Textarea {...a} value={fields} onChange={(e) => setFields(e.target.value)} />}</Field>
        <Button onClick={() => save.mutate()} loading={save.isPending}>Save section</Button>
      </Card>}
      {canManage && <Card className="space-y-3 p-4 lg:col-span-2">
        <h2 className="font-semibold text-ink">Section content</h2>
        <p className="text-xs text-ink-3">Template-level static content is stored against a template version. Term-specific content is stored for one academic term. Student-specific values are entered in Student data.</p>
        <div className="grid gap-4 md:grid-cols-3">
          <Field id="content-section" label="Section">{(a) => <Select {...a} value={contentSection} onChange={(e) => { setContentSection(e.target.value); setContentValues({}) }} placeholder="Choose a section">
            {(sections ?? []).filter((s) => s.scopeType !== 'STUDENT').map((s) => <option key={s.id} value={s.id}>{s.name} ({s.scopeType})</option>)}
          </Select>}</Field>
          {activeSection?.scopeType === 'STATIC' && <Field id="content-template" label="Template version">{(a) => <Select {...a} value={templateId} onChange={(e) => setTemplateId(e.target.value)} placeholder="Choose a template">
            {(templates ?? []).filter((t) => !t.builtInKey).map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
          </Select>}</Field>}
          {activeSection?.scopeType === 'TERM' && <Field id="content-term" label="Term">{(a) => <Select {...a} value={st.termId} onChange={(e) => st.setTermId(e.target.value)}>{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>}
        </div>
        {activeSection && <div className="grid gap-3 md:grid-cols-2">
          {activeSection.fields.filter((f) => f.visible !== false).map((field) => <Field key={field.key} id={`content-${activeSection.id}-${field.key}`} label={field.label} required={field.required}>
            {(a) => field.type === 'LONG_TEXT' || field.type === 'RICH_TEXT'
              ? <Textarea {...a} value={contentValues[field.key] ?? ''} onChange={(e) => setContentValues((old) => ({ ...old, [field.key]: e.target.value }))} />
              : <Input {...a} value={contentValues[field.key] ?? ''} onChange={(e) => setContentValues((old) => ({ ...old, [field.key]: e.target.value }))} />}
          </Field>)}
        </div>}
        <Button onClick={() => saveContent.mutate()} loading={saveContent.isPending} disabled={!activeSection}>Save content</Button>
      </Card>}
    </div>
  )
}

function AssignmentsTab({ assignments, templates, sections, branches, classOptions, loading, canAssign, onSaved, onDelete }: {
  assignments?: Awaited<ReturnType<typeof listAssignments>>; templates?: TemplateSummary[]
  sections: ComboOption[]; branches: ComboOption[]; classOptions: ComboOption[]
  loading: boolean; canAssign: boolean; onSaved: () => Promise<void>; onDelete: (id: string) => Promise<void>
}) {
  const [scope, setScope] = useState<TemplateAssignment['scopeType']>('SCHOOL')
  const [templateId, setTemplateId] = useState('')
  const [sectionId, setSectionId] = useState('')
  const [branchId, setBranchId] = useState('')
  const [classId, setClassId] = useState('')
  const toast = useToasts((s) => s.push)
  const save = useMutation({
    mutationFn: () => saveAssignment({ scopeType: scope, templateId, priority: 0, active: true,
      classSectionId: scope === 'CLASS_SECTION' ? sectionId : null,
      classId: scope === 'CLASS' ? classId : null,
      branchId: scope === 'BRANCH' ? branchId : null }),
    onSuccess: async () => { await onSaved(); toast('Assignment saved.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  if (loading) return <Skeleton className="h-64 w-full" />
  return (
    <div className="grid gap-5 lg:grid-cols-2">
      <Card className="p-4"><h2 className="font-semibold text-ink">Current assignments</h2>
        <div className="mt-3 space-y-2">{(assignments ?? []).map((a) => <div key={a.id} className="flex items-center justify-between rounded-lg border border-line p-3 text-sm">
          <span><Badge>{a.scopeType}</Badge> {a.templateName ?? 'Template'} {
            a.classSectionId ? `· ${sections.find((s) => s.value === a.classSectionId)?.label ?? 'Class section'}`
              : a.classId ? `· ${classOptions.find((item) => item.value === a.classId)?.label ?? 'Class'}`
                : a.branchId ? `· ${branches.find((item) => item.value === a.branchId)?.label ?? 'Branch'}` : ''
          }</span>
          {canAssign && <Button size="sm" variant="ghost" onClick={() => void onDelete(a.id)}>Remove</Button>}
        </div>)}</div>
        {!assignments?.length && <EmptyState title="No assignments" description="A school-wide default is used until you assign templates." />}
        <p className="mt-3 text-xs text-ink-3">Precedence: class section → class → branch → school default.</p>
      </Card>
      {canAssign && <Card className="space-y-4 p-4">
        <h2 className="font-semibold text-ink">Assign a template</h2>
        <Field id="as-scope" label="Applies to">{(a) => <Select {...a} value={scope} onChange={(e) => setScope(e.target.value as TemplateAssignment['scopeType'])}>
          <option value="SCHOOL">Entire school</option><option value="BRANCH">Branch</option><option value="CLASS">Class</option><option value="CLASS_SECTION">Class section</option>
        </Select>}</Field>
        {scope === 'BRANCH' && <Field id="as-branch" label="Branch">{(a) => <Combobox {...a} value={branchId} onChange={setBranchId} options={branches} placeholder="Choose a branch" />}</Field>}
        {scope === 'CLASS' && <Field id="as-class" label="Class">{(a) => <Combobox {...a} value={classId} onChange={setClassId} options={classOptions} placeholder="Choose a class" />}</Field>}
        {scope === 'CLASS_SECTION' && <Field id="as-section" label="Class section">{(a) => <Combobox {...a} value={sectionId} onChange={setSectionId} options={sections} placeholder="Choose a class section" />}</Field>}
        <Field id="as-template" label="Template" required>{(a) => <Select {...a} value={templateId} onChange={(e) => setTemplateId(e.target.value)} placeholder="Choose a template">{(templates ?? []).map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}</Select>}</Field>
        <Button onClick={() => save.mutate()} loading={save.isPending} disabled={!templateId || (scope === 'BRANCH' && !branchId) || (scope === 'CLASS' && !classId) || (scope === 'CLASS_SECTION' && !sectionId)}>Save assignment</Button>
      </Card>}
    </div>
  )
}

function StudentDataTab({ categories, scales, sections, sectionOptions, canEnter, onSaved }: {
  categories?: TraitCategory[]; scales?: RatingScale[]; sections?: CustomSection[]; sectionOptions: ComboOption[]
  canEnter: boolean; onSaved: () => Promise<unknown>
}) {
  const st = useSessionTerm()
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const [studentId, setStudentId] = useState('')
  const [query, setQuery] = useState('')
  const students = useLoadDirectory({ criteria: { nameOrId: query || undefined, enrollmentStatus: 'ACTIVE' }, page: 0, size: 20 }, { query: { enabled: canEnter } })
  const options = useMemo<ComboOption[]>(() => (students.data?.content ?? []).filter((s) => s.id).map((s) => ({ value: s.id!, label: [s.firstName, s.lastName].filter(Boolean).join(' '), hint: s.admissionNumber })), [students.data])
  const scoresQ = useQuery({ queryKey: ['rc-scores', studentId, st.termId], queryFn: () => getTraitScores(studentId, st.termId), enabled: !!studentId && !!st.termId && canEnter, retry: false })
  const [values, setValues] = useState<Record<string, Record<string, string>>>({})
  const save = useMutation({
    mutationFn: async () => {
      const entries = Object.entries(values).flatMap(([traitId, v]) => ({
        traitId, scaleId: v.scaleId || scales?.[0]?.id || '', ratingValue: v.rating || '', remark: v.remark || '',
      })).filter((e) => e.ratingValue && e.scaleId)
      await saveTraitScores(studentId, st.termId, entries)
      for (const section of sections ?? []) {
        if (section.scopeType !== 'STUDENT') continue
        const sectionValues = values[section.id]
        if (sectionValues) await saveCustomValue(section.id, { scopeType: 'STUDENT', termId: st.termId, studentProfileId: studentId, values: sectionValues })
      }
    },
    onSuccess: async () => { await onSaved(); await qc.invalidateQueries({ queryKey: ['rc-scores', studentId, st.termId] }); toast('Student report information saved.', 'ok') },
    onError: (e) => toast(normalizeError(e).message, 'danger'),
  })
  if (!canEnter) return <EmptyState title="No data-entry access" description="You do not have permission to enter student-specific report information." />
  return (
    <Card className="space-y-5 p-4">
      <h2 className="font-semibold text-ink">Student-specific report information</h2>
      <div className="grid gap-4 sm:grid-cols-3">
        <Field id="de-session" label="Session">{(a) => <Select {...a} value={st.sessionId} onChange={(e) => st.setSessionId(e.target.value)}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
        <Field id="de-term" label="Term">{(a) => <Select {...a} value={st.termId} onChange={(e) => st.setTermId(e.target.value)}>{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
        <Field id="de-student" label="Student">{(a) => <Combobox {...a} value={studentId} onChange={setStudentId} options={options} onQueryChange={setQuery} placeholder="Search by name or number" />}</Field>
      </div>
      {!studentId || !st.termId ? <EmptyState title="Choose a student and term" description="Then enter the assessment ratings and custom information for that report." />
        : <>
          <div><p className="mb-2 font-medium">Trait assessments</p><div className="grid gap-3 md:grid-cols-2">
            {(categories ?? []).flatMap((c) => c.traits.map((trait) => <div key={trait.id} className="rounded-lg border border-line p-3">
              <p className="mb-2 text-sm font-medium">{trait.name} <Badge>{c.kind}</Badge></p>
              <div className="grid gap-2 sm:grid-cols-2">
                <Field id={`rating-${trait.id}`} label="Rating">{(a) => <Select {...a} value={values[trait.id]?.rating ?? scoresQ.data?.find((s) => s.traitId === trait.id)?.ratingValue ?? ''} onChange={(e) => setValues((old) => ({ ...old, [trait.id]: { ...old[trait.id], rating: e.target.value, scaleId: scales?.[0]?.id ?? '' } }))} placeholder="Choose">
                  {(scales ?? []).flatMap((s) => s.values.map((v) => <option key={`${s.id}-${v.value}`} value={v.value}>{v.label || v.value}</option>))}
                </Select>}</Field>
                <Field id={`remark-${trait.id}`} label="Remark">{(a) => <Input {...a} value={values[trait.id]?.remark ?? ''} onChange={(e) => setValues((old) => ({ ...old, [trait.id]: { ...old[trait.id], remark: e.target.value } }))} />}</Field>
              </div>
            </div>))}
          </div></div>
          <div><p className="mb-2 font-medium">Custom section values</p><div className="grid gap-3 md:grid-cols-2">
            {(sections ?? []).filter((s) => s.scopeType === 'STUDENT').map((section) => <div key={section.id} className="rounded-lg border border-line p-3">
              <p className="mb-2 text-sm font-medium">{section.name}</p>
              {section.fields.filter((f) => f.visible !== false).map((field) => <Field key={field.key} id={`${section.id}-${field.key}`} label={field.label} required={field.required}>
                {(a) => field.type === 'LONG_TEXT' || field.type === 'RICH_TEXT'
                  ? <Textarea {...a} value={values[section.id]?.[field.key] ?? ''} onChange={(e) => setValues((old) => ({ ...old, [section.id]: { ...old[section.id], [field.key]: e.target.value } }))} />
                  : <Input {...a} type={field.type === 'NUMBER' ? 'number' : field.type === 'DATE' ? 'date' : 'text'} value={values[section.id]?.[field.key] ?? ''} onChange={(e) => setValues((old) => ({ ...old, [section.id]: { ...old[section.id], [field.key]: e.target.value } }))} />}
              </Field>)}
            </div>)}
          </div></div>
          <Button onClick={() => save.mutate()} loading={save.isPending}>Save student information</Button>
        </>}
    </Card>
  )
}
