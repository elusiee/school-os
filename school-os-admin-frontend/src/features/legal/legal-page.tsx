import { useState } from 'react'
import {
  Scale,
  Plus,
  Search,
  CheckCircle2,
  FileText,
  Shield,
  Eye,
  Edit2,
  Upload,
  UserCheck,
  Calendar,
  Lock,
} from 'lucide-react'
import {
  useDocuments,
  useCreateDocument,
  useDocument1,
  useCreateVersion2,
  useUpdateDraft1,
  usePreview,
  usePublish4,
  useSettings,
  useUpdateSetting,
  useDataRequests,
  useDataRequest1,
  useUpdateDataRequest,
  useAcceptances,
  getDocumentsQueryKey,
  getDataRequestsQueryKey,
} from '@/lib/api/generated/endpoints/platform-legal-controller/platform-legal-controller'
import type {
  DocumentSummaryResponse,
  CreateDocumentRequest,
  CreateVersionRequest,
  UpdateRequestRequest,
  AcceptanceResponse,
  PublicDocumentSummary,
} from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function LegalPage() {
  const { has } = useAdminPermissions()
  const canViewLegal = has('PLATFORM_LEGAL_VIEW')
  const canManageLegal = has('PLATFORM_LEGAL_MANAGE')
  const canPublishLegal = has('PLATFORM_LEGAL_PUBLISH')
  const canManagePrivacy = has('PLATFORM_PRIVACY_MANAGE')
  const [activeTab, setActiveTab] = useState<'documents' | 'dsr' | 'acceptances' | 'settings'>(
    canViewLegal ? 'documents' : 'dsr'
  )
  const [search, setSearch] = useState('')

  // Documents state
  const [createDocOpen, setCreateDocOpen] = useState(false)
  const [selectedDocId, setSelectedDocId] = useState<string | null>(null)
  const [createVersionOpen, setCreateVersionOpen] = useState(false)
  const [previewVersionId, setPreviewVersionId] = useState<string | null>(null)
  const [publishTargetVersionId, setPublishTargetVersionId] = useState<string | null>(null)

  // DSR State
  const [selectedDsrId, setSelectedDsrId] = useState<string | null>(null)
  const [dsrUpdateForm, setDsrUpdateForm] = useState<UpdateRequestRequest>({
    status: 'IN_REVIEW',
    identityVerified: true,
    resolutionNote: '',
  })

  const { push: toast } = useToasts()

  // Queries
  const docsQuery = useDocuments({ query: { enabled: activeTab === 'documents' && canViewLegal } })
  const docDetailQuery = useDocument1(selectedDocId ?? '', {
    query: { enabled: !!selectedDocId && canViewLegal },
  })
  const previewQuery = usePreview(previewVersionId ?? '', {
    query: { enabled: !!previewVersionId && canViewLegal },
  })
  const dsrQuery = useDataRequests({ pageable: { page: 0, size: 50 } }, { query: { enabled: activeTab === 'dsr' && canManagePrivacy } })
  const acceptancesQuery = useAcceptances({ pageable: { page: 0, size: 50 } }, { query: { enabled: activeTab === 'acceptances' && canViewLegal } })
  const legalSettingsQuery = useSettings({ query: { enabled: activeTab === 'settings' && canViewLegal } })

  // Mutations
  const createDocMutation = useCreateDocument()
  const createVersionMutation = useCreateVersion2()
  const publishMutation = usePublish4()
  const updateDsrMutation = useUpdateDataRequest()
  const updateSettingMutation = useUpdateSetting()

  // New Document form
  const [docForm, setDocForm] = useState<CreateDocumentRequest>({
    key: '',
    title: '',
    description: '',
    category: 'TERMS',
    acceptanceScope: 'ORGANIZATION',
    requiresAcceptance: true,
    publicDocument: true,
    content: '',
  })

  // New Version form
  const [versionForm, setVersionForm] = useState<CreateVersionRequest>({
    versionLabel: '1.0.0',
    content: '',
    changeSummary: '',
  })

  const handleCreateDocumentSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!canManageLegal || !docForm.key || !docForm.title) return

    try {
      await createDocMutation.mutateAsync({ data: docForm })
      toast(`Legal agreement "${docForm.title}" drafted.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getDocumentsQueryKey() })
      setCreateDocOpen(false)
      setDocForm({
        key: '',
        title: '',
        description: '',
        category: 'TERMS',
        acceptanceScope: 'ORGANIZATION',
        requiresAcceptance: true,
        publicDocument: true,
        content: '',
      })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to draft legal document.', 'danger')
    }
  }

  const handleCreateVersionSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!canManageLegal || !selectedDocId || !versionForm.versionLabel) return

    try {
      await createVersionMutation.mutateAsync({
        documentId: selectedDocId,
        data: versionForm,
      })
      toast(`Version ${versionForm.versionLabel} revision created.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getDocumentsQueryKey() })
      setCreateVersionOpen(false)
      setVersionForm({ versionLabel: '', content: '', changeSummary: '' })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to create document version.', 'danger')
    }
  }

  const handlePublishVersion = async () => {
    if (!canPublishLegal || !publishTargetVersionId) return
    try {
      await publishMutation.mutateAsync({ versionId: publishTargetVersionId })
      toast('Legal agreement revision published globally.', 'ok')
      queryClient.invalidateQueries({ queryKey: getDocumentsQueryKey() })
      setPublishTargetVersionId(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to publish version.', 'danger')
    }
  }

  const handleUpdateDsrSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!canManagePrivacy || !selectedDsrId) return

    try {
      await updateDsrMutation.mutateAsync({
        requestId: selectedDsrId,
        data: dsrUpdateForm,
      })
      toast('Data Subject Request status updated.', 'ok')
      queryClient.invalidateQueries({ queryKey: getDataRequestsQueryKey() })
      setSelectedDsrId(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to update request.', 'danger')
    }
  }

  // Document Columns
  const docColumns: Column<DocumentSummaryResponse>[] = [
    {
      header: 'Legal Document',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setSelectedDocId(row.id ?? null)}
            className="text-left font-semibold text-ink hover:text-brand hover:underline"
          >
            {row.title}
          </button>
          <p className="text-xs font-mono text-ink-3">{row.key}</p>
        </div>
      ),
    },
    {
      header: 'Scope & Category',
      cell: (row) => (
        <div className="flex gap-1.5">
          <Badge tone="brand">{row.category}</Badge>
          <Badge tone="neutral">{row.acceptanceScope}</Badge>
        </div>
      ),
    },
    {
      header: 'Enforcement',
      cell: (row) => (
        <Badge tone={row.requiresAcceptance ? 'warn' : 'neutral'}>
          {row.requiresAcceptance ? 'Mandatory Gate' : 'Advisory / Notice'}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setSelectedDocId(row.id ?? null)}
          >
            <Eye className="h-4 w-4 mr-1" />
            Revisions
          </Button>
        </div>
      ),
    },
  ]

  // DSR Columns
  const dsrColumns: Column<any>[] = [
    {
      header: 'Request ID & Subject',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.requestType ?? 'DATA_EXPORT'}</span>
          <p className="text-xs text-ink-3">{row.subjectEmail ?? row.id}</p>
        </div>
      ),
    },
    {
      header: 'School Organization',
      cell: (row) => <span className="text-sm text-ink-2">{row.organizationName || 'Global'}</span>,
    },
    {
      header: 'Identity Verified',
      cell: (row) => (
        <Badge tone={row.identityVerified ? 'ok' : 'danger'}>
          {row.identityVerified ? 'Verified' : 'Pending Proof'}
        </Badge>
      ),
    },
    {
      header: 'Status',
      cell: (row) => (
        <Badge tone={row.status === 'COMPLETED' ? 'ok' : row.status === 'REJECTED' ? 'danger' : 'warn'}>
          {row.status ?? 'PENDING'}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <Button
          variant="secondary"
          size="sm"
          onClick={() => {
            setSelectedDsrId(row.id)
            setDsrUpdateForm({
              status: row.status ?? 'IN_REVIEW',
              identityVerified: row.identityVerified ?? true,
              resolutionNote: row.resolutionNote ?? '',
            })
          }}
        >
          Review & Resolve
        </Button>
      ),
    },
  ]

  // Acceptances Columns
  const acceptanceColumns: Column<AcceptanceResponse>[] = [
    {
      header: 'Acceptance Record',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">{row.title ?? row.documentKey}</span>
          <p className="text-xs text-ink-3">v{row.versionLabel}</p>
        </div>
      ),
    },
    {
      header: 'School Tenant',
      cell: (row) => <span className="text-sm text-ink-2">{row.organizationName ?? '-'}</span>,
    },
    {
      header: 'Signer',
      cell: (row) => (
        <div>
          <p className="text-xs text-ink">{row.userEmail ?? 'Tenant Admin'}</p>
          <p className="text-xs font-mono text-ink-3">IP: {row.ipAddress ?? '-'}</p>
        </div>
      ),
    },
    {
      header: 'Accepted At',
      cell: (row) => (
        <span className="text-xs text-ink-3">
          {row.acceptedAt ? new Date(row.acceptedAt).toLocaleString() : '-'}
        </span>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Legal, Privacy & Compliance Governance"
        description="Terms of Service versions, Privacy Policy updates, GDPR / FERPA Data Subject Requests (DSR), and immutable tenant acceptance records."
      />

      {/* Tabs */}
      <div className="flex border-b border-line">
        {[
          { id: 'documents' as const, label: 'Legal Agreements', icon: FileText, visible: canViewLegal },
          { id: 'dsr' as const, label: 'Data Subject Privacy Requests (DSR)', icon: Shield, visible: canManagePrivacy },
          { id: 'acceptances' as const, label: 'Tenant Acceptance Trail', icon: UserCheck, visible: canViewLegal },
          { id: 'settings' as const, label: 'Compliance Policies', icon: Scale, visible: canViewLegal },
        ].filter((tab) => tab.visible).map((tab) => {
          const Icon = tab.icon
          const active = activeTab === tab.id
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => setActiveTab(tab.id)}
              className={`flex items-center gap-2 border-b-2 px-5 py-3 text-sm font-medium transition-colors ${
                active
                  ? 'border-brand text-brand font-semibold'
                  : 'border-transparent text-ink-3 hover:text-ink'
              }`}
            >
              <Icon className="h-4 w-4" />
              {tab.label}
            </button>
          )
        })}
      </div>

      {/* Tab 1: Documents */}
      {activeTab === 'documents' && (
        <div className="space-y-4">
          <div className="flex justify-between items-center">
            <h3 className="text-sm font-semibold text-ink">Platform Legal Contracts</h3>
            {canManageLegal && <Button onClick={() => setCreateDocOpen(true)}>
              <Plus className="h-4 w-4 mr-1.5" />
              New Agreement
            </Button>}
          </div>

          <DataTable
            columns={docColumns}
            rows={docsQuery.data ?? []}
            loading={docsQuery.isLoading}
            rowKey={(r) => r.id ?? r.key ?? Math.random().toString()}
          />
        </div>
      )}

      {/* Tab 2: DSR Requests */}
      {activeTab === 'dsr' && (
        <div className="space-y-4">
          <h3 className="text-sm font-semibold text-ink">Data Subject Privacy Requests (GDPR / NDPR / FERPA)</h3>
          <DataTable
            columns={dsrColumns}
            rows={(dsrQuery.data as any)?.content ?? (dsrQuery.data as any) ?? []}
            loading={dsrQuery.isLoading}
            rowKey={(r) => r.id ?? Math.random().toString()}
          />
        </div>
      )}

      {/* Tab 3: Acceptances */}
      {activeTab === 'acceptances' && (
        <div className="space-y-4">
          <h3 className="text-sm font-semibold text-ink">Tenant Legal Sign-off Audit</h3>
          <DataTable
            columns={acceptanceColumns}
            rows={(acceptancesQuery.data as any)?.content ?? (acceptancesQuery.data as any) ?? []}
            loading={acceptancesQuery.isLoading}
            rowKey={(r) => r.id ?? Math.random().toString()}
          />
        </div>
      )}

      {/* Tab 4: Legal Settings */}
      {activeTab === 'settings' && (
        <Card className="max-w-xl p-6 space-y-4">
          <h3 className="text-sm font-semibold text-ink border-b border-line pb-2">
            Global Compliance Enforcement Parameters
          </h3>
          <p className="text-xs text-ink-3">
            Active platform configuration for mandatory legal agreement acceptance grace periods.
          </p>
          <pre className="max-h-60 overflow-auto rounded-lg border border-line bg-surface-2 p-3 text-xs font-mono text-ink">
            {JSON.stringify(legalSettingsQuery.data ?? { status: 'Legal enforcement rules operational.' }, null, 2)}
          </pre>
        </Card>
      )}

      {/* Create Document Modal */}
      <Modal
        open={createDocOpen}
        onOpenChange={setCreateDocOpen}
        title="Draft Legal Agreement"
        description="Initialize a new legal document contract for platform users."
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setCreateDocOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleCreateDocumentSubmit} loading={createDocMutation.isPending}>
              Create Agreement
            </Button>
          </>
        }
      >
        <form onSubmit={handleCreateDocumentSubmit} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="docKey" label="Document Key" required hint="e.g. TERMS_OF_SERVICE">
              {(a) => (
                <Input
                  {...a}
                  value={docForm.key}
                  onChange={(e) => setDocForm((p) => ({ ...p, key: e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, '') }))}
                  placeholder="TERMS_OF_SERVICE"
                />
              )}
            </Field>

            <Field id="docTitle" label="Document Title" required>
              {(a) => (
                <Input
                  {...a}
                  value={docForm.title}
                  onChange={(e) => setDocForm((p) => ({ ...p, title: e.target.value }))}
                  placeholder="e.g. Master Platform Terms of Service"
                />
              )}
            </Field>
          </div>

          <Field id="docDesc" label="Description / Summary">
            {(a) => (
              <Input
                {...a}
                value={docForm.description ?? ''}
                onChange={(e) => setDocForm((p) => ({ ...p, description: e.target.value }))}
                placeholder="Governs institutional access and student data privacy..."
              />
            )}
          </Field>

          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="docCat" label="Category" required>
              {(a) => (
                <Select
                  {...a}
                  value={docForm.category}
                  onChange={(e) => setDocForm((p) => ({ ...p, category: e.target.value }))}
                >
                  <option value="TERMS">Terms of Service</option>
                  <option value="PRIVACY">Privacy Policy</option>
                  <option value="DPA">Data Processing Addendum (DPA)</option>
                  <option value="SECURITY">Security & Safeguards</option>
                </Select>
              )}
            </Field>

            <Field id="docScope" label="Acceptance Scope" required>
              {(a) => (
                <Select
                  {...a}
                  value={docForm.acceptanceScope}
                  onChange={(e) => setDocForm((p) => ({ ...p, acceptanceScope: e.target.value as any }))}
                >
                  <option value="ORGANIZATION">School Tenant Administrators</option>
                  <option value="USER">All End Users & Guardians</option>
                  <option value="NONE">Informational Only (No Gate)</option>
                </Select>
              )}
            </Field>
          </div>

          <Field id="docContent" label="Initial Markdown Content">
            {(a) => (
              <Textarea
                {...a}
                value={docForm.content ?? ''}
                onChange={(e) => setDocForm((p) => ({ ...p, content: e.target.value }))}
                placeholder="# Master Service Agreement..."
                className="min-h-32 font-mono text-xs"
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Document Detail & Version Modal */}
      <Modal
        open={!!selectedDocId}
        onOpenChange={(open) => !open && setSelectedDocId(null)}
        title={docDetailQuery.data?.title ?? 'Agreement Revisions'}
        description={`Identifier: ${docDetailQuery.data?.key ?? selectedDocId}`}
        size="lg"
        footer={
          <div className="flex justify-between w-full">
            {canManageLegal && <Button onClick={() => setCreateVersionOpen(true)}>
              <Plus className="h-4 w-4 mr-1.5" />
              Draft New Revision
            </Button>}
            <Button variant="secondary" onClick={() => setSelectedDocId(null)}>
              Close
            </Button>
          </div>
        }
      >
        <div className="space-y-4">
          <div className="rounded-xl border border-line bg-surface-2 p-4 text-xs space-y-1">
            <p className="font-semibold text-ink">{docDetailQuery.data?.title}</p>
            <p className="text-ink-2">{docDetailQuery.data?.description}</p>
          </div>

          <h4 className="text-xs font-semibold uppercase tracking-wider text-ink-3">
            Revision History
          </h4>

          <div className="space-y-2">
            {(docDetailQuery.data?.versions ?? []).map((ver) => (
              <div
                key={ver.id}
                className="flex items-center justify-between rounded-lg border border-line bg-surface p-3"
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-semibold text-ink text-sm">v{ver.versionLabel}</span>
                    <Badge tone={ver.status === 'PUBLISHED' ? 'ok' : 'warn'}>
                      {ver.status}
                    </Badge>
                  </div>
                  <p className="text-xs text-ink-3 mt-0.5">{ver.changeSummary || 'Regular update'}</p>
                </div>

                <div className="flex items-center gap-2">
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => setPreviewVersionId(ver.id!)}
                  >
                    <Eye className="h-4 w-4 mr-1" />
                    Preview
                  </Button>
                  {canPublishLegal && ver.status !== 'PUBLISHED' && (
                    <Button
                      size="sm"
                      onClick={() => setPublishTargetVersionId(ver.id!)}
                    >
                      <Upload className="h-4 w-4 mr-1" />
                      Publish
                    </Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      </Modal>

      {/* Create Version Draft Modal */}
      <Modal
        open={createVersionOpen}
        onOpenChange={setCreateVersionOpen}
        title="Draft New Document Version"
        description="Create a revision draft before publishing live."
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setCreateVersionOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleCreateVersionSubmit} loading={createVersionMutation.isPending}>
              Create Draft
            </Button>
          </>
        }
      >
        <form onSubmit={handleCreateVersionSubmit} className="space-y-4">
          <Field id="verLabel" label="Version Label" required hint="e.g. 2.0.0">
            {(a) => (
              <Input
                {...a}
                value={versionForm.versionLabel}
                onChange={(e) => setVersionForm((p) => ({ ...p, versionLabel: e.target.value }))}
                placeholder="2.0.0"
              />
            )}
          </Field>

          <Field id="verSummary" label="Change Summary">
            {(a) => (
              <Input
                {...a}
                value={versionForm.changeSummary ?? ''}
                onChange={(e) => setVersionForm((p) => ({ ...p, changeSummary: e.target.value }))}
                placeholder="Updated data retention clauses for compliance..."
              />
            )}
          </Field>

          <Field id="verContent" label="Revision Markdown Body" required>
            {(a) => (
              <Textarea
                {...a}
                value={versionForm.content ?? ''}
                onChange={(e) => setVersionForm((p) => ({ ...p, content: e.target.value }))}
                className="min-h-48 font-mono text-xs"
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Preview Modal */}
      <Modal
        open={!!previewVersionId}
        onOpenChange={(open) => !open && setPreviewVersionId(null)}
        title="Agreement Markdown Preview"
        description="Formatted preview of the legal text."
        size="lg"
        footer={
          <Button variant="secondary" onClick={() => setPreviewVersionId(null)}>
            Close
          </Button>
        }
      >
        <div className="max-h-[60vh] overflow-y-auto rounded-xl border border-line bg-surface p-5 text-sm whitespace-pre-wrap font-sans text-ink">
          {previewQuery.data ? String(previewQuery.data) : 'Loading agreement text...'}
        </div>
      </Modal>

      {/* Publish Version Confirm Dialog */}
      <ConfirmDialog
        open={!!publishTargetVersionId}
        onOpenChange={(open) => !open && setPublishTargetVersionId(null)}
        title="Publish Legal Agreement Revision"
        description="Publishing this revision will make it active immediately and mandate acceptance by tenant users where configured."
        confirmLabel="Publish Revision Live"
        onConfirm={handlePublishVersion}
      />

      {/* DSR Update Modal */}
      <Modal
        open={!!selectedDsrId}
        onOpenChange={(open) => !open && setSelectedDsrId(null)}
        title="Resolve Data Subject Request"
        description="Record resolution status and verification audit trail."
        footer={
          <>
            <Button variant="secondary" onClick={() => setSelectedDsrId(null)}>
              Cancel
            </Button>
            <Button onClick={handleUpdateDsrSubmit} loading={updateDsrMutation.isPending}>
              Update DSR
            </Button>
          </>
        }
      >
        <form onSubmit={handleUpdateDsrSubmit} className="space-y-4">
          <Field id="dsrStatus" label="Resolution Status" required>
            {(a) => (
              <Select
                {...a}
                value={dsrUpdateForm.status}
                onChange={(e) => setDsrUpdateForm((p) => ({ ...p, status: e.target.value as any }))}
              >
                <option value="IN_REVIEW">In Review</option>
                <option value="COMPLETED">Completed (Data Exported / Purged)</option>
                <option value="REJECTED">Rejected</option>
              </Select>
            )}
          </Field>

          <Field id="dsrNote" label="Resolution Notes / Compliance Audit Log">
            {(a) => (
              <Textarea
                {...a}
                value={dsrUpdateForm.resolutionNote ?? ''}
                onChange={(e) => setDsrUpdateForm((p) => ({ ...p, resolutionNote: e.target.value }))}
                placeholder="User identity confirmed via school headmaster; records archived."
              />
            )}
          </Field>
        </form>
      </Modal>
    </div>
  )
}

