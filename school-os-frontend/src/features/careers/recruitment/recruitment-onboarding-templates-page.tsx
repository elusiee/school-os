import { useEffect, useMemo, useState } from 'react'
import { onboardingApi, type OnboardingTemplate, type OnboardingTemplateVersion, type OnboardingTemplateVersionDetail } from '../onboarding-api'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Textarea } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'

type PendingAction = string | null

export function RecruitmentOnboardingTemplatesPage() {
  const { hasAny } = usePermissions()
  const canManage = hasAny(['CAREER_ONBOARDING_TEMPLATE_MANAGE'])
  const { push } = useToasts()
  const [items, setItems] = useState<OnboardingTemplate[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [name, setName] = useState('')
  const [creating, setCreating] = useState(false)
  const [actionBusyId, setActionBusyId] = useState<PendingAction>(null)
  const [editTarget, setEditTarget] = useState<OnboardingTemplate | null>(null)
  const [editName, setEditName] = useState('')
  const [editBusy, setEditBusy] = useState(false)
  const [publishTarget, setPublishTarget] = useState<OnboardingTemplate | null>(null)

  const [selectedTemplateId, setSelectedTemplateId] = useState<string | null>(null)
  const [versions, setVersions] = useState<OnboardingTemplateVersion[]>([])
  const [versionsLoading, setVersionsLoading] = useState(false)
  const [versionsError, setVersionsError] = useState<unknown>(null)
  const [selectedVersionId, setSelectedVersionId] = useState<string | null>(null)
  const [versionDetail, setVersionDetail] = useState<OnboardingTemplateVersionDetail | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError] = useState<unknown>(null)

  const [categoryModal, setCategoryModal] = useState<{ open: boolean; mode: 'add' | 'edit'; categoryId?: string; name: string; initialName: string }>({ open: false, mode: 'add', name: '', initialName: '' })
  const [categoryBusy, setCategoryBusy] = useState(false)
  const [categoryDiscardOpen, setCategoryDiscardOpen] = useState(false)
  const [itemModal, setItemModal] = useState<{ open: boolean; mode: 'add' | 'edit'; categoryId?: string; itemId?: string; title: string; description: string; required: boolean; initialTitle: string; initialDescription: string; initialRequired: boolean }>({ open: false, mode: 'add', title: '', description: '', required: true, initialTitle: '', initialDescription: '', initialRequired: true })
  const [itemBusy, setItemBusy] = useState(false)
  const [itemDiscardOpen, setItemDiscardOpen] = useState(false)
  const [deleteCategoryTarget, setDeleteCategoryTarget] = useState<{ id: string; name: string } | null>(null)
  const [archiveItemTarget, setArchiveItemTarget] = useState<{ id: string; title: string } | null>(null)
  const [reorderBusy, setReorderBusy] = useState(false)
 
  const selectedTemplate = useMemo(() => items.find((t) => t.id === selectedTemplateId) ?? null, [items, selectedTemplateId])
  const latestDraft = useMemo(() => versions.find((v) => v.status === 'DRAFT'), [versions])
  const isSelectedVersionDraft = useMemo(() => {
    if (!versionDetail) return false
    return versionDetail.version.status === 'DRAFT'
  }, [versionDetail])
  const canEditStructure = canManage && !!selectedTemplate && !selectedTemplate.archived && isSelectedVersionDraft

  const loadTemplates = async () => {
    setLoading(true)
    setError(null)
    try {
      setItems(await onboardingApi.listTemplates())
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }

  const loadVersions = async (templateId: string) => {
    setVersionsLoading(true)
    setVersionsError(null)
    try {
      const vs = await onboardingApi.listTemplateVersions(templateId)
      setVersions(vs)
      const draft = vs.find((v) => v.status === 'DRAFT')
      const first = draft ?? vs[0] ?? null
      setSelectedVersionId(first ? first.id : null)
    } catch (e) {
      setVersionsError(e)
      setVersions([])
      setSelectedVersionId(null)
    } finally {
      setVersionsLoading(false)
    }
  }

  const loadVersionDetail = async (templateId: string, versionId: string) => {
    setDetailLoading(true)
    setDetailError(null)
    try {
      const d = await onboardingApi.getTemplateVersionDetail(templateId, versionId)
      setVersionDetail(d)
    } catch (e) {
      setDetailError(e)
      setVersionDetail(null)
    } finally {
      setDetailLoading(false)
    }
  }

  useEffect(() => {
    void loadTemplates()
  }, [])

  useEffect(() => {
    if (!selectedTemplateId) {
      setVersions([])
      setVersionsError(null)
      setSelectedVersionId(null)
      setVersionDetail(null)
      return
    }
    void loadVersions(selectedTemplateId)
  }, [selectedTemplateId])

  useEffect(() => {
    if (!selectedTemplateId || !selectedVersionId) {
      setVersionDetail(null)
      setDetailError(null)
      return
    }
    void loadVersionDetail(selectedTemplateId, selectedVersionId)
  }, [selectedTemplateId, selectedVersionId])

  if (!hasAny(['CAREER_ONBOARDING_TEMPLATE_MANAGE', 'CAREER_ONBOARDING_VIEW', 'CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_APPROVE'])) {
    return (
      <div className="p-6">
        <ErrorState error={new Error('You do not have permission to view templates.')} />
      </div>
    )
  }

  if (loading) {
    return (
      <div className="p-6">
        <PageHeader title="Onboarding templates" description="Manage onboarding templates. Publish creates an immutable version used by new handoffs." />
        <Card className="p-6 text-sm text-ink-2">Loading templates…</Card>
      </div>
    )
  }

  if (error) {
    return (
      <div className="p-6">
        <PageHeader title="Onboarding templates" description="Manage onboarding templates. Publish creates an immutable version used by new handoffs." />
        <ErrorState error={error} onRetry={() => void loadTemplates()} />
      </div>
    )
  }

  return (
    <div className="space-y-6 p-6">
      <PageHeader
        title="Onboarding templates"
        description="Manage onboarding templates. Publish creates an immutable version used by new handoffs."
      />

      {canManage && (
        <Card className="p-5 space-y-4">
          <div className="text-sm font-medium text-ink">Create a template</div>
          <div className="grid gap-4 sm:max-w-lg">
            <Field id="new-template-name" label="Template name" required>
              {(a) => (
                <Input
                  {...a}
                  value={name}
                  placeholder="e.g. New hire onboarding"
                  onChange={(e) => setName(e.target.value)}
                />
              )}
            </Field>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button
              loading={creating}
              onClick={async () => {
                const trimmed = name.trim()
                if (!trimmed) {
                  push('Enter a template name.')
                  return
                }
                setCreating(true)
                try {
                  await onboardingApi.createTemplate({ name: trimmed })
                  setName('')
                  await loadTemplates()
                  push('Template created.')
                } catch (e: unknown) {
                  const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
                  push(msg || 'Could not create template.')
                } finally {
                  setCreating(false)
                }
              }}
            >
              Create template
            </Button>
          </div>
        </Card>
      )}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
        <Card className="p-5">
          <div className="mb-4 text-sm font-medium text-ink">Templates</div>
          {items.length === 0 ? (
            <EmptyState title="No templates" description="Create a template to customize onboarding checklists." />
          ) : (
            <div className="space-y-2">
              {items.map((t) => (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => setSelectedTemplateId(t.id)}
                  className={`w-full rounded-lg border px-4 py-3 text-left transition-colors ${selectedTemplateId === t.id ? 'border-brand bg-brand-soft/30' : 'border-line bg-surface hover:bg-surface-2'}`}
                >
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-medium text-ink">{t.name}</span>
                    <Badge tone={t.archived ? 'neutral' : 'ok'}>{t.archived ? 'Archived' : 'Active'}</Badge>
                  </div>
                </button>
              ))}
            </div>
          )}
        </Card>

        <div className="space-y-4">
          {!selectedTemplate ? (
            <Card className="p-6 text-sm text-ink-2">Select a template to view versions and edit its latest draft.</Card>
          ) : (
            <>
              <Card className="p-5 space-y-4">
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-lg font-semibold text-ink">{selectedTemplate.name}</h2>
                      <Badge tone={selectedTemplate.archived ? 'neutral' : 'ok'}>{selectedTemplate.archived ? 'Archived' : 'Active'}</Badge>
                    </div>
                    <p className="mt-1 text-xs text-ink-3">Template ID: {selectedTemplate.id}</p>
                  </div>
                  {canManage && (
                    <div className="flex flex-wrap gap-2">
                      <Button size="sm" variant="secondary" onClick={() => { setEditTarget(selectedTemplate); setEditName(selectedTemplate.name) }}>Edit name</Button>
                      {!selectedTemplate.archived && (
                        <>
                          <Button
                            size="sm"
                            variant="secondary"
                            loading={actionBusyId === `draft-${selectedTemplate.id}`}
                            onClick={async () => {
                              setActionBusyId(`draft-${selectedTemplate.id}`)
                              try {
                                await onboardingApi.createDraftTemplate(selectedTemplate.id)
                                push('Draft created from the latest published version (if available).')
                                await loadVersions(selectedTemplate.id)
                              } catch (e: unknown) {
                                const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
                                push(msg || 'Could not create draft.')
                              } finally {
                                setActionBusyId(null)
                              }
                            }}
                          >
                            Create draft
                          </Button>
                          {latestDraft && (
                            <Button size="sm" variant="secondary" onClick={() => setPublishTarget(selectedTemplate)}>Publish draft</Button>
                          )}
                        </>
                      )}
                    </div>
                  )}
                </div>
              </Card>

              <Card className="p-5 space-y-4">
                <div className="text-sm font-medium text-ink">Versions</div>
                {versionsLoading && <div className="text-sm text-ink-2">Loading versions…</div>}
                {versionsError ? <ErrorState error={versionsError} onRetry={() => { if (selectedTemplateId) void loadVersions(selectedTemplateId) }} /> : null}
                {!versionsLoading && !versionsError && versions.length === 0 && <div className="text-sm text-ink-2">No versions found.</div>}
                {!versionsLoading && !versionsError && versions.length > 0 && (
                  <div className="flex flex-wrap gap-2">
                    {versions.map((v) => (
                      <button
                        key={v.id}
                        type="button"
                        onClick={() => setSelectedVersionId(v.id)}
                        className={`rounded-lg border px-3 py-2 text-left text-sm ${selectedVersionId === v.id ? 'border-brand bg-brand-soft/30 text-ink' : 'border-line bg-surface text-ink-2 hover:bg-surface-2'}`}
                      >
                        <div className="font-medium">v{v.versionNumber}</div>
                        <div className="text-xs">{v.status}</div>
                      </button>
                    ))}
                  </div>
                )}
              </Card>

              {selectedVersionId && (
                <Card className="p-5 space-y-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="text-sm font-medium text-ink">Version details</div>
                    {versionDetail && (
                      <Badge tone={versionDetail.version.status === 'DRAFT' ? 'warn' : 'neutral'}>
                        {versionDetail.version.status === 'DRAFT' ? 'Draft (editable)' : 'Published (read-only)'}
                      </Badge>
                    )}
                  </div>
                  {detailLoading && <div className="text-sm text-ink-2">Loading version…</div>}
                  {detailError ? <ErrorState error={detailError} onRetry={() => { if (selectedTemplateId && selectedVersionId) void loadVersionDetail(selectedTemplateId, selectedVersionId) }} /> : null}
                  {!detailLoading && !detailError && versionDetail && (
                    <>
                      {!isSelectedVersionDraft && (
                        <div className="rounded-lg border border-line bg-surface-2 p-3 text-sm text-ink-2">
                          This is a published version and is read-only. Create or edit the latest draft to make changes.
                        </div>
                      )}
                      <div className="space-y-4">
                        {versionDetail.categories.length === 0 && (
                          <div className="text-sm text-ink-2">No categories in this version.</div>
                        )}
                        {versionDetail.categories.map((entry, cIdx) => {
                          const cat = entry.category
                          const catId = cat.id
                          return (
                            <div key={catId} className="rounded-lg border border-line p-4 space-y-3">
                              <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                                <div>
                                  <div className="font-medium text-ink">{cat.name}</div>
                                  <div className="text-xs text-ink-3">Order: {cat.sortOrder}</div>
                                </div>
                                {canEditStructure && (
                                  <div className="flex flex-wrap gap-2">
                                    <Button size="sm" variant="secondary" onClick={() => setCategoryModal({ open: true, mode: 'edit', categoryId: catId, name: cat.name, initialName: cat.name })}>Edit</Button>
                                    <Button size="sm" variant="secondary" disabled={cIdx === 0 || reorderBusy} onClick={async () => {
                                      if (!selectedTemplateId || !versionDetail || reorderBusy || cIdx === 0) return
                                      const prev = versionDetail
                                      const ids = prev.categories.map((x) => x.category.id)
                                      const tmp = ids[cIdx - 1]; ids[cIdx - 1] = ids[cIdx]; ids[cIdx] = tmp
                                      const nextCats = [...prev.categories]
                                      const tcat = nextCats[cIdx - 1]; nextCats[cIdx - 1] = nextCats[cIdx]; nextCats[cIdx] = tcat
                                      setVersionDetail({ ...prev, categories: nextCats })
                                      setReorderBusy(true)
                                      try {
                                        await onboardingApi.reorderCategories(selectedTemplateId, ids)
                                      } catch (e: unknown) {
                                        setVersionDetail(prev)
                                        const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
                                        push(msg || 'Could not reorder categories.')
                                      } finally {
                                        setReorderBusy(false)
                                      }
                                    }}>Move up</Button>
                                    <Button size="sm" variant="secondary" disabled={cIdx === versionDetail.categories.length - 1 || reorderBusy} onClick={async () => {
                                      if (!selectedTemplateId || !versionDetail || reorderBusy || cIdx === versionDetail.categories.length - 1) return
                                      const prev = versionDetail
                                      const ids = prev.categories.map((x) => x.category.id)
                                      const tmp = ids[cIdx + 1]; ids[cIdx + 1] = ids[cIdx]; ids[cIdx] = tmp
                                      const nextCats = [...prev.categories]
                                      const tcat = nextCats[cIdx + 1]; nextCats[cIdx + 1] = nextCats[cIdx]; nextCats[cIdx] = tcat
                                      setVersionDetail({ ...prev, categories: nextCats })
                                      setReorderBusy(true)
                                      try {
                                        await onboardingApi.reorderCategories(selectedTemplateId, ids)
                                      } catch (e: unknown) {
                                        setVersionDetail(prev)
                                        const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
                                        push(msg || 'Could not reorder categories.')
                                      } finally {
                                        setReorderBusy(false)
                                      }
                                    }}>Move down</Button>
                                    <Button size="sm" variant="danger" onClick={() => setDeleteCategoryTarget({ id: catId, name: cat.name })}>Delete</Button>
                                  </div>
                                )}
                              </div>
                              <div className="space-y-2">
                                {entry.items.filter(i => !i.archived).length === 0 && <div className="text-sm text-ink-3">No active items in this category.</div>}
                                {entry.items.filter(i => !i.archived).map((it, iIdx) => (
                                  <div key={it.id} className="flex flex-col gap-2 rounded-md border border-line bg-surface-2/40 p-3 sm:flex-row sm:items-center sm:justify-between">
                                    <div>
                                      <div className="text-sm font-medium text-ink">{it.title}{it.required ? <span className="ml-1 text-danger">*</span> : null}</div>
                                      {it.description && <div className="text-xs text-ink-3">{it.description}</div>}
                                      <div className="mt-1 text-xs text-ink-3">{it.required ? 'Mandatory' : 'Optional'}</div>
                                    </div>
                                    {canEditStructure && (
                                      <div className="flex flex-wrap gap-2">
                                        <Button size="sm" variant="secondary" onClick={() => setItemModal({ open: true, mode: 'edit', categoryId: catId, itemId: it.id, title: it.title, description: it.description || '', required: it.required, initialTitle: it.title, initialDescription: it.description || '', initialRequired: it.required })}>Edit</Button>
                                        <Button size="sm" variant="secondary" disabled={iIdx === 0 || reorderBusy} onClick={async () => {
                                          if (!selectedTemplateId || !versionDetail || reorderBusy || iIdx === 0) return
                                          const prev = versionDetail
                                          const activeItems = entry.items.filter(i => !i.archived)
                                          const ids = activeItems.map(i => i.id)
                                          const tmp = ids[iIdx - 1]; ids[iIdx - 1] = ids[iIdx]; ids[iIdx] = tmp
                                          // optimistic: rebuild items array keeping archived positions
                                          const newActives = [...activeItems]
                                          const ta = newActives[iIdx - 1]; newActives[iIdx - 1] = newActives[iIdx]; newActives[iIdx] = ta
                                          let ai = 0
                                          const newItems = entry.items.map((it) => (it.archived ? it : newActives[ai++]))
                                          const nextCats = prev.categories.map((c) => c.category.id === catId ? { ...c, items: newItems } : c)
                                          setVersionDetail({ ...prev, categories: nextCats })
                                          setReorderBusy(true)
                                          try {
                                            await onboardingApi.reorderItems(selectedTemplateId, catId, ids)
                                          } catch (e: unknown) {
                                            setVersionDetail(prev)
                                            const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
                                            push(msg || 'Could not reorder items.')
                                          } finally {
                                            setReorderBusy(false)
                                          }
                                        }}>Move up</Button>
                                        <Button size="sm" variant="secondary" disabled={iIdx === entry.items.filter(i => !i.archived).length - 1 || reorderBusy} onClick={async () => {
                                          if (!selectedTemplateId || !versionDetail || reorderBusy) return
                                          const activeItems = entry.items.filter(i => !i.archived)
                                          if (iIdx === activeItems.length - 1) return
                                          const prev = versionDetail
                                          const ids = activeItems.map(i => i.id)
                                          const tmp = ids[iIdx + 1]; ids[iIdx + 1] = ids[iIdx]; ids[iIdx] = tmp
                                          const newActives = [...activeItems]
                                          const ta = newActives[iIdx + 1]; newActives[iIdx + 1] = newActives[iIdx]; newActives[iIdx] = ta
                                          let ai = 0
                                          const newItems = entry.items.map((it) => (it.archived ? it : newActives[ai++]))
                                          const nextCats = prev.categories.map((c) => c.category.id === catId ? { ...c, items: newItems } : c)
                                          setVersionDetail({ ...prev, categories: nextCats })
                                          setReorderBusy(true)
                                          try {
                                            await onboardingApi.reorderItems(selectedTemplateId, catId, ids)
                                          } catch (e: unknown) {
                                            setVersionDetail(prev)
                                            const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
                                            push(msg || 'Could not reorder items.')
                                          } finally {
                                            setReorderBusy(false)
                                          }
                                        }}>Move down</Button>
                                        <Button size="sm" variant="danger" onClick={() => setArchiveItemTarget({ id: it.id, title: it.title })}>Archive</Button>
                                      </div>
                                    )}
                                  </div>
                                ))}
                                {canEditStructure && (
                                  <Button size="sm" variant="secondary" onClick={() => setItemModal({ open: true, mode: 'add', categoryId: catId, title: '', description: '', required: true, initialTitle: '', initialDescription: '', initialRequired: true })}>Add item</Button>
                                )}
                              </div>
                            </div>
                          )
                        })}
                      </div>
                      {canEditStructure && (
                        <div className="pt-2">
                          <Button variant="secondary" onClick={() => setCategoryModal({ open: true, mode: 'add', name: '', initialName: '' })}>Add category</Button>
                        </div>
                      )}
                    </>
                  )}
                </Card>
              )}
            </>
          )}
        </div>
      </div>

      {/* Modals and ConfirmDialogs for edit/create category/item, delete/archive */}
      <Modal open={editTarget !== null} onOpenChange={(o) => { if (!o && !editBusy) setEditTarget(null) }} title="Edit template name" description="Update the display name for this onboarding template." size="sm"
        footer={<>
          <Button variant="secondary" disabled={editBusy} onClick={() => setEditTarget(null)}>Cancel</Button>
          <Button loading={editBusy} onClick={async () => {
            if (!editTarget) return
            const trimmed = editName.trim()
            if (!trimmed) { push('Enter a template name.'); return }
            setEditBusy(true)
            try {
              await onboardingApi.updateTemplate(editTarget.id, { name: trimmed })
              push('Template updated.')
              setEditTarget(null)
              await loadTemplates()
            } catch (e: unknown) {
              const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
              push(msg || 'Could not update template.')
            } finally { setEditBusy(false) }
          }}>Save</Button>
        </>}
      >
        <Field id="edit-template-name" label="Template name" required>{(a) => <Input {...a} value={editName} onChange={(e) => setEditName(e.target.value)} />}</Field>
      </Modal>

      <ConfirmDialog
        open={publishTarget !== null}
        onOpenChange={(o) => { if (!o) setPublishTarget(null) }}
        title="Publish latest draft?"
        description="Publishing creates an immutable version used by new handoffs. This action uses the existing backend publish endpoint for the latest draft."
        confirmLabel="Publish"
        onConfirm={async () => {
          if (!publishTarget) return
          setActionBusyId(`publish-${publishTarget.id}`)
          try {
            await onboardingApi.publishTemplate(publishTarget.id)
            push('Latest draft published (if one existed).')
            await loadTemplates()
            if (selectedTemplateId === publishTarget.id) await loadVersions(publishTarget.id)
          } catch (e: unknown) {
            const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
            push(msg || 'Publish failed.')
            throw e
          } finally { setActionBusyId(null) }
        }}
      />

      {/* Category add/edit modal */}
      <Modal open={categoryModal.open} onOpenChange={(o) => {
        if (!o && !categoryBusy) {
          const dirty = categoryModal.name.trim() !== categoryModal.initialName.trim()
          if (dirty) { setCategoryDiscardOpen(true); return }
          setCategoryModal(s => ({ ...s, open: false }))
        }
      }} title={categoryModal.mode === 'add' ? 'Add category' : 'Edit category'} size="sm"
        footer={<>
          <Button variant="secondary" disabled={categoryBusy} onClick={() => {
            const dirty = categoryModal.name.trim() !== categoryModal.initialName.trim()
            if (dirty) { setCategoryDiscardOpen(true); return }
            setCategoryModal(s => ({ ...s, open: false }))
          }}>Cancel</Button>
          <Button loading={categoryBusy} onClick={async () => {
            if (!selectedTemplateId || !versionDetail) return
            const trimmed = categoryModal.name.trim()
            if (!trimmed) { push('Enter a category name.'); return }
            setCategoryBusy(true)
            try {
              if (categoryModal.mode === 'add') {
                await onboardingApi.addCategory(selectedTemplateId, { name: trimmed })
                push('Category added.')
              } else if (categoryModal.categoryId) {
                await onboardingApi.updateCategory(selectedTemplateId, categoryModal.categoryId, { name: trimmed })
                push('Category updated.')
              }
              setCategoryModal(s => ({ ...s, open: false }))
              await loadVersionDetail(selectedTemplateId, versionDetail.version.id)
            } catch (e: unknown) {
              const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
              push(msg || 'Could not save category.')
            } finally { setCategoryBusy(false) }
          }}>Save</Button>
        </>}
      >
        <Field id="cat-name" label="Category name" required>{(a) => <Input {...a} value={categoryModal.name} onChange={(e) => setCategoryModal(s => ({ ...s, name: e.target.value }))} />}</Field>
      </Modal>
      <ConfirmDialog
        open={categoryDiscardOpen}
        onOpenChange={setCategoryDiscardOpen}
        title="Discard unsaved changes?"
        description="You have unsaved changes to this category. Discard them?"
        confirmLabel="Discard"
        danger
        onConfirm={async () => {
          setCategoryModal(s => ({ ...s, open: false }))
        }}
      />

      <ConfirmDialog
        open={deleteCategoryTarget !== null}
        onOpenChange={(o) => { if (!o) setDeleteCategoryTarget(null) }}
        title="Delete category?"
        description={`Delete "${deleteCategoryTarget?.name ?? ''}" and its items from the draft? This cannot be undone.`}
        confirmLabel="Delete"
        danger
        onConfirm={async () => {
          if (!selectedTemplateId || !versionDetail || !deleteCategoryTarget) return
          try {
            await onboardingApi.deleteCategory(selectedTemplateId, deleteCategoryTarget.id)
            push('Category deleted.')
            await loadVersionDetail(selectedTemplateId, versionDetail.version.id)
          } catch (e: unknown) {
            const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
            push(msg || 'Could not delete category.')
            throw e
          }
        }}
      />

      {/* Item add/edit modal */}
      <Modal open={itemModal.open} onOpenChange={(o) => {
        if (!o && !itemBusy) {
          const dirty = itemModal.title.trim() !== itemModal.initialTitle.trim() || itemModal.description !== itemModal.initialDescription || itemModal.required !== itemModal.initialRequired
          if (dirty) { setItemDiscardOpen(true); return }
          setItemModal(s => ({ ...s, open: false }))
        }
      }} title={itemModal.mode === 'add' ? 'Add checklist item' : 'Edit checklist item'} size="md"
        footer={<>
          <Button variant="secondary" disabled={itemBusy} onClick={() => {
            const dirty = itemModal.title.trim() !== itemModal.initialTitle.trim() || itemModal.description !== itemModal.initialDescription || itemModal.required !== itemModal.initialRequired
            if (dirty) { setItemDiscardOpen(true); return }
            setItemModal(s => ({ ...s, open: false }))
          }}>Cancel</Button>
          <Button loading={itemBusy} onClick={async () => {
            if (!selectedTemplateId || !versionDetail || !itemModal.categoryId) return
            const trimmed = itemModal.title.trim()
            if (!trimmed) { push('Enter an item title.'); return }
            setItemBusy(true)
            try {
              if (itemModal.mode === 'add') {
                await onboardingApi.addItem(selectedTemplateId, itemModal.categoryId, { title: trimmed, description: itemModal.description.trim() || undefined, required: itemModal.required })
                push('Item added.')
              } else if (itemModal.itemId) {
                await onboardingApi.updateItem(selectedTemplateId, itemModal.itemId, { title: trimmed, description: itemModal.description.trim() || undefined, required: itemModal.required })
                push('Item updated.')
              }
              setItemModal(s => ({ ...s, open: false }))
              await loadVersionDetail(selectedTemplateId, versionDetail.version.id)
            } catch (e: unknown) {
              const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
              push(msg || 'Could not save item.')
              // keep dirty state on failure (modal stays open)
            } finally { setItemBusy(false) }
          }}>Save</Button>
        </>}
      >
        <div className="space-y-4">
          <Field id="item-title" label="Title" required>{(a) => <Input {...a} value={itemModal.title} onChange={(e) => setItemModal(s => ({ ...s, title: e.target.value }))} />}</Field>
          <Field id="item-desc" label="Description">{(a) => <Textarea {...a} value={itemModal.description} onChange={(e) => setItemModal(s => ({ ...s, description: e.target.value }))} rows={3} />}</Field>
          <div className="flex items-center gap-2">
            <input id="item-required" type="checkbox" checked={itemModal.required} onChange={(e) => setItemModal(s => ({ ...s, required: e.target.checked }))} className="h-4 w-4" />
            <label htmlFor="item-required" className="text-sm text-ink">Mandatory item</label>
          </div>
        </div>
      </Modal>
      <ConfirmDialog
        open={itemDiscardOpen}
        onOpenChange={setItemDiscardOpen}
        title="Discard unsaved changes?"
        description="You have unsaved changes to this checklist item. Discard them?"
        confirmLabel="Discard"
        danger
        onConfirm={async () => {
          setItemModal(s => ({ ...s, open: false }))
        }}
      />

      <ConfirmDialog
        open={archiveItemTarget !== null}
        onOpenChange={(o) => { if (!o) setArchiveItemTarget(null) }}
        title="Archive checklist item?"
        description={`Archive "${archiveItemTarget?.title ?? ''}"? It will be hidden from active lists in this draft context.`}
        confirmLabel="Archive"
        danger
        onConfirm={async () => {
          if (!selectedTemplateId || !versionDetail || !archiveItemTarget) return
          try {
            await onboardingApi.updateItem(selectedTemplateId, archiveItemTarget.id, { archived: true })
            push('Item archived.')
            await loadVersionDetail(selectedTemplateId, versionDetail.version.id)
          } catch (e: unknown) {
            const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
            push(msg || 'Could not archive item.')
            throw e
          }
        }}
      />
    </div>
  )
}
