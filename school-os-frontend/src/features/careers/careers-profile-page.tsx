import { useEffect, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { Download, FileText, Upload, UserRound } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input, Textarea } from '@/components/ui/primitives'
import {
  careersDownloadDocumentBlob,
  careersListDocuments,
  careersUpdateMe,
  careersUploadDocument,
  type CareerCandidateDocument,
} from './careers-api'
import { useCareersAuth } from './careers-auth-store'
import { CareersPortalShell } from './careers-portal-shell'

export function CareersProfilePage() {
  const auth = useCareersAuth()
  const { accessToken, candidate, status, restore } = auth

  useEffect(() => {
    if (status === 'idle') void restore()
  }, [status, restore])

  const [phone, setPhone] = useState('')
  const [headline, setHeadline] = useState('')
  const [location, setLocation] = useState('')
  const [bio, setBio] = useState('')
  const [saving, setSaving] = useState(false)
  const [profileMsg, setProfileMsg] = useState<{ kind: 'ok' | 'err'; text: string } | null>(null)

  const [docs, setDocs] = useState<CareerCandidateDocument[]>([])
  const [docsLoading, setDocsLoading] = useState(false)
  const [docsError, setDocsError] = useState<string | null>(null)
  const [docBusy, setDocBusy] = useState<string | null>(null)

  useEffect(() => {
    if (candidate) {
      setPhone(candidate.phone ?? '')
      setHeadline(candidate.headline ?? '')
      setLocation(candidate.location ?? '')
      setBio(candidate.bio ?? '')
    }
  }, [candidate?.candidateId])

  const loadDocs = async () => {
    if (!auth.accessToken) return
    setDocsLoading(true)
    setDocsError(null)
    try {
      const list = await careersListDocuments(auth.accessToken)
      setDocs(list)
    } catch (e: unknown) {
      const err = e as { response?: { data?: { detail?: string } }; message?: string }
      setDocsError(err?.response?.data?.detail || err?.message || 'Could not load documents.')
    } finally {
      setDocsLoading(false)
    }
  }

  useEffect(() => {
    if (auth.accessToken) void loadDocs()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [auth.accessToken])

  const saveProfile = async () => {
    if (!auth.accessToken) return
    setSaving(true)
    setProfileMsg(null)
    try {
      const updated = await careersUpdateMe(auth.accessToken, {
        phone: phone.trim() || null,
        headline: headline.trim() || null,
        location: location.trim() || null,
        bio: bio.trim() || null,
      })
      useCareersAuth.setState({ candidate: updated })
      setProfileMsg({ kind: 'ok', text: 'Profile updated.' })
    } catch (e: unknown) {
      const err = e as { response?: { data?: { detail?: string } }; message?: string }
      setProfileMsg({ kind: 'err', text: err?.response?.data?.detail || err?.message || 'Could not update profile.' })
    } finally {
      setSaving(false)
    }
  }

  const upload = async (file: File | null) => {
    if (!file || !auth.accessToken) return
    setDocBusy('upload')
    setDocsError(null)
    try {
      await careersUploadDocument(auth.accessToken, file, 'CV')
      await loadDocs()
    } catch (e: unknown) {
      const err = e as { response?: { data?: { detail?: string } }; message?: string }
      setDocsError(err?.response?.data?.detail || err?.message || 'Could not upload document.')
    } finally {
      setDocBusy(null)
    }
  }

  const downloadDoc = async (doc: CareerCandidateDocument) => {
    if (!auth.accessToken) return
    setDocBusy(doc.id)
    setDocsError(null)
    try {
      const blob = await careersDownloadDocumentBlob(auth.accessToken, doc.id)
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = doc.originalFileName
      a.click()
      URL.revokeObjectURL(url)
    } catch (e: unknown) {
      const err = e as { response?: { data?: { detail?: string } }; message?: string }
      setDocsError(err?.response?.data?.detail || err?.message || 'Could not download document.')
    } finally {
      setDocBusy(null)
    }
  }

  if (!auth.accessToken && status !== 'idle' && status !== 'restoring') {
    return (
      <CareersPortalShell title="My profile" subtitle="Manage your candidate profile and reusable documents.">
        <div className="rounded-xl border border-line bg-surface p-8 text-center text-sm text-ink-2">
          Please <Link to="/careers/login" className="text-brand underline">sign in</Link> to view your profile.
        </div>
      </CareersPortalShell>
    )
  }

  const restoring = status === 'idle' || status === 'restoring'

  return (
    <CareersPortalShell
      title="My profile"
      subtitle={candidate?.email ? `Signed in as ${candidate.email}` : 'Manage your candidate profile and reusable documents.'}
      actions={
        <Button asChild variant="secondary" size="sm">
          <Link to="/careers/me/applications">My applications</Link>
        </Button>
      }
    >
      {restoring && <div className="rounded-xl border border-line bg-surface p-6 text-sm text-ink-2">Loading your session...</div>}

      {!restoring && auth.accessToken && (
        <div className="space-y-6">
          <div className="rounded-xl border border-line bg-surface p-6">
            <div className="mb-4 flex items-center gap-2 text-sm font-semibold text-ink">
              <UserRound className="h-4 w-4 text-ink-3" /> Profile details
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block text-sm">
                <span className="mb-1.5 block font-medium text-ink">First name</span>
                <Input value={candidate?.firstName ?? ''} readOnly disabled aria-readonly="true" />
              </label>
              <label className="block text-sm">
                <span className="mb-1.5 block font-medium text-ink">Last name</span>
                <Input value={candidate?.lastName ?? ''} readOnly disabled aria-readonly="true" />
              </label>
              <label className="block text-sm sm:col-span-2">
                <span className="mb-1.5 block font-medium text-ink">Email</span>
                <Input value={candidate?.email ?? ''} readOnly disabled aria-readonly="true" />
              </label>
              <label className="block text-sm">
                <span className="mb-1.5 block font-medium text-ink">Phone</span>
                <Input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="Phone number" />
              </label>
              <label className="block text-sm">
                <span className="mb-1.5 block font-medium text-ink">Headline</span>
                <Input value={headline} onChange={(e) => setHeadline(e.target.value)} placeholder="e.g. Mathematics teacher" />
              </label>
              <label className="block text-sm sm:col-span-2">
                <span className="mb-1.5 block font-medium text-ink">Location</span>
                <Input value={location} onChange={(e) => setLocation(e.target.value)} placeholder="City, country" />
              </label>
              <label className="block text-sm sm:col-span-2">
                <span className="mb-1.5 block font-medium text-ink">Bio</span>
                <Textarea rows={4} value={bio} onChange={(e) => setBio(e.target.value)} placeholder="Short professional summary..." />
              </label>
            </div>
            {profileMsg && (
              <div className={`mt-4 rounded-lg border p-3 text-sm ${profileMsg.kind === 'ok' ? 'border-green-200 bg-green-50 text-green-800 dark:border-green-900/40 dark:bg-green-950/20 dark:text-green-300' : 'border-danger/30 bg-danger/5 text-danger'}`}>
                {profileMsg.text}
              </div>
            )}
            <div className="mt-4 flex justify-end">
              <Button onClick={() => void saveProfile()} disabled={saving}>{saving ? 'Saving…' : 'Save profile'}</Button>
            </div>
          </div>

          <div className="rounded-xl border border-line bg-surface p-6">
            <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
              <div>
                <div className="flex items-center gap-2 text-sm font-semibold text-ink">
                  <FileText className="h-4 w-4 text-ink-3" /> Reusable documents
                </div>
                <p className="mt-1 text-sm text-ink-2">Upload a CV/resume you can reuse when applying (stored as a reusable document).</p>
              </div>
              <label className="inline-flex cursor-pointer items-center">
                <input
                  type="file"
                  className="hidden"
                  onChange={(e) => {
                    void upload(e.target.files?.[0] ?? null)
                    e.target.value = ''
                  }}
                />
                <span className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-line bg-surface px-3 text-sm font-medium text-ink-2 hover:bg-surface-2">
                  <Upload className="h-4 w-4" />
                  {docBusy === 'upload' ? 'Uploading…' : 'Upload CV/document'}
                </span>
              </label>
            </div>
            {docsError && <div className="mb-3 rounded-lg border border-danger/30 bg-danger/5 p-3 text-sm text-danger">{docsError}</div>}
            {docsLoading ? (
              <div className="text-sm text-ink-2">Loading documents…</div>
            ) : docs.length === 0 ? (
              <div className="text-sm text-ink-3">No reusable documents yet.</div>
            ) : (
              <div className="space-y-2">
                {docs.map((doc) => (
                  <div key={doc.id} className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-line bg-surface-2/50 px-3 py-2">
                    <div className="min-w-0">
                      <div className="truncate text-sm text-ink">{doc.originalFileName}</div>
                      <div className="text-xs text-ink-3">
                        {doc.documentType} • {Math.round(doc.fileSizeBytes / 1024)} KB • {new Date(doc.uploadedAt).toLocaleString()}
                      </div>
                    </div>
                    <Button variant="ghost" size="sm" disabled={docBusy === doc.id} onClick={() => void downloadDoc(doc)}>
                      <Download className="mr-1.5 h-4 w-4" />Download
                    </Button>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </CareersPortalShell>
  )
}
