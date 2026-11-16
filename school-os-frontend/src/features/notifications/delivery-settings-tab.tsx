import { useRef, useState } from 'react'
import { Plus, Send, Trash2 } from 'lucide-react'
import { useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getGetSettingsNotificationQueryKey, useGetSettingsNotification, useSaveSettings, useTestEmailConfiguration } from '@/lib/api/generated/endpoints/notification-controller/notification-controller'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState } from '@/components/ui/states'
import { buildChanges, isSecretKey, type NewSetting } from './delivery-settings-model'

/** Read and change a group of delivery settings, and test the email configuration. */
export function DeliverySettingsTab() {
  const { has } = usePermissions()
  // Reading the settings needs NOTIFICATION_VIEW + ANNOUNCEMENT_VIEW; saving them and the test email need ANNOUNCEMENT_PUBLISH (permission matrix).
  const canChange = has('ANNOUNCEMENT_PUBLISH')
  const run = useRun(), refresh = useRefresh()
  const save = useSaveSettings(), testEmail = useTestEmailConfiguration()
  const [draft, setDraft] = useState(''), [group, setGroup] = useState(''), [asked, setAsked] = useState(false)
  const [edits, setEdits] = useState<Record<string, string>>({}), [added, setAdded] = useState<NewSetting[]>([]), [showError, setShowError] = useState(false)
  const [testResult, setTestResult] = useState('')
  const nextId = useRef(1)
  const q = useGetSettingsNotification(group, { query: { enabled: !!group, retry: false } })
  const existing: Record<string, string> = q.data ?? {}
  const keys = Object.keys(existing).sort((a, b) => a.localeCompare(b))
  const changes = buildChanges(existing, edits, added)
  const count = Object.keys(changes.configurations).length

  const load = (e: React.FormEvent) => {
    e.preventDefault()
    setAsked(true)
    const g = draft.trim()
    if (!g) return
    setGroup(g); setEdits({}); setAdded([]); setShowError(false)
    if (g === group) void q.refetch()
  }
  const submit = async () => {
    setShowError(true)
    if (!canChange || changes.error || count === 0) return
    const ok = await run(async () => {
      await save.mutateAsync({ data: { settingGroup: group, configurations: changes.configurations } })
      await refresh(getGetSettingsNotificationQueryKey(group))
    }, 'Settings saved.')
    if (ok) { setEdits({}); setAdded([]); setShowError(false) }
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_20rem]">
      <Card className="p-5">
        <h2 className="font-medium text-ink">Delivery settings</h2>
        <p className="mb-4 text-sm text-ink-2">{canChange ? 'Enter the name of a settings group to see what is saved for it, then change or add settings.' : 'Enter the name of a settings group to see what is saved for it. You can look but not change them.'}</p>
        <form onSubmit={load} noValidate className="flex flex-wrap items-end gap-3">
          <div className="min-w-48 flex-1"><Field id="ds-group" label="Setting group" required error={asked && !draft.trim() ? 'Enter the setting group' : undefined}>{(a) => <Input {...a} value={draft} onChange={(e) => setDraft(e.target.value)} />}</Field></div>
          <Button type="submit" variant="secondary" loading={q.isFetching && !!group}>Load settings</Button>
        </form>

        {group && (
          <div className="mt-5">
            {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
              : q.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-10 w-full" />)}</div>
              : (
                <>
                  <h3 className="mb-3 text-sm font-medium text-ink">Settings in {group}</h3>
                  {keys.length === 0 && added.length === 0 && <EmptyState title="Nothing saved for this group yet" description={canChange ? 'Add a setting below.' : undefined} />}
                  <div className="space-y-3">
                    {keys.map((k) => (
                      <Field key={k} id={`ds-${k}`} label={k}>
                        {(a) => <Input {...a} autoComplete="off" readOnly={!canChange} type={isSecretKey(k) ? 'password' : 'text'} value={edits[k] ?? existing[k] ?? ''} onChange={(e) => setEdits((x) => ({ ...x, [k]: e.target.value }))} />}
                      </Field>
                    ))}
                    {added.map((a) => (
                      <div key={a.id} className="flex items-end gap-2">
                        <div className="flex-1"><Field id={`ds-new-key-${a.id}`} label="New setting name">{(f) => <Input {...f} value={a.key} onChange={(e) => setAdded((l) => l.map((x) => (x.id === a.id ? { ...x, key: e.target.value } : x)))} />}</Field></div>
                        <div className="flex-1"><Field id={`ds-new-value-${a.id}`} label="New setting value">{(f) => <Input {...f} autoComplete="off" type={isSecretKey(a.key) ? 'password' : 'text'} value={a.value} onChange={(e) => setAdded((l) => l.map((x) => (x.id === a.id ? { ...x, value: e.target.value } : x)))} />}</Field></div>
                        <Button variant="ghost" aria-label="Remove new setting" onClick={() => setAdded((l) => l.filter((x) => x.id !== a.id))}><Trash2 className="h-4 w-4" aria-hidden /></Button>
                      </div>
                    ))}
                  </div>
                  {canChange && showError && changes.error && <p role="alert" className="mt-3 text-sm text-danger">{changes.error}</p>}
                  {canChange && <div className="mt-4 flex flex-wrap items-center gap-3">
                    <Button variant="secondary" onClick={() => setAdded((l) => [...l, { id: nextId.current++, key: '', value: '' }])}><Plus className="h-4 w-4" aria-hidden />Add a setting</Button>
                    <span className="flex-1" />
                    {count > 0 && <span className="text-xs text-ink-3">{count} {count === 1 ? 'change' : 'changes'} to save</span>}
                    <Button onClick={submit} disabled={count === 0 && !changes.error} loading={save.isPending}>Save settings</Button>
                  </div>}
                  <p className="mt-3 text-xs text-ink-3">{canChange ? 'Only the settings you change or add are sent. ' : ''}Names that look like passwords or keys are hidden while you type.</p>
                </>
              )}
          </div>
        )}
      </Card>

      {canChange && <Card className="h-fit p-5">
        <h2 className="font-medium text-ink">Test email</h2>
        <p className="mb-4 text-sm text-ink-2">Ask the server to test the school's email configuration.</p>
        <Button variant="secondary" loading={testEmail.isPending} onClick={() => void run(async () => { setTestResult(String(await testEmail.mutateAsync())) })}><Send className="h-4 w-4" aria-hidden />Send test email</Button>
        {testResult && <p role="status" className="mt-4 whitespace-pre-line rounded-lg bg-surface-2 p-3 text-sm text-ink">{testResult}</p>}
      </Card>}
    </div>
  )
}
