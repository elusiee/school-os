import { useEffect, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { Copy, ExternalLink, Globe2, Share2 } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { useRefresh, useRun } from '@/features/shared/actions'
import { useToasts } from '@/stores/toast'
import {
  getGetSchedulePublicSettingsQueryKey, useGetSchedulePublicSettings,
  useUpdateAssessmentPublicSettings, useUpdateTimetablePublicSettings,
} from '@/lib/api/generated/endpoints/schedule-public-settings-controller/schedule-public-settings-controller'
import type { UpdatePublicSettingsRequest } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { ErrorState, PageHeader } from '@/components/ui/states'

interface ToggleRowProps {
  label: string
  description: string
  checked: boolean
  onChange: (v: boolean) => void
  disabled?: boolean
}
function ToggleRow({ label, description, checked, onChange, disabled }: ToggleRowProps) {
  return (
    <div className="flex items-start justify-between gap-4 border-b border-line py-3 last:border-b-0">
      <div>
        <p className="text-sm font-medium text-ink">{label}</p>
        <p className="text-xs text-ink-3">{description}</p>
      </div>
      <Switch label={label} checked={checked} onCheckedChange={onChange} disabled={disabled} />
    </div>
  )
}

export function SchedulePublicSettingsPage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const branchId = useWorkspace((s) => s.activeBranchId)
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const toast = useToasts((s) => s.push)
  const copyLink = async (path: string, label: string) => {
    const qs = branchId ? `?branchId=${encodeURIComponent(branchId)}` : ''
    const url = `${window.location.origin}/${slug}${path}${qs}`
    try {
      await navigator.clipboard.writeText(url)
      toast(`${label} link copied.`, 'ok')
      return
    } catch {
      // fallback
    }
    window.prompt(`Copy ${label.toLowerCase()} link`, url)
  }
  const settings = useGetSchedulePublicSettings()
  const updateTimetable = useUpdateTimetablePublicSettings()
  const updateAssessments = useUpdateAssessmentPublicSettings()
  const canTimetable = has('TIMETABLE_MANAGE_PUBLIC_ACCESS')
  const canAssessments = has('ASSESSMENT_MANAGE_PUBLIC_ACCESS')

  const [timetable, setTimetable] = useState<UpdatePublicSettingsRequest>({})
  const [assessments, setAssessments] = useState<UpdatePublicSettingsRequest>({})

  useEffect(() => {
    const s = settings.data
    if (!s) return
    setTimetable({
      publicTimetableEnabled: !!s.publicTimetableEnabled,
      publicShowTeacherNames: !!s.publicShowTeacherNames,
      publicShowRoomNames: !!s.publicShowRoomNames,
      publicTimetableSearchEngineIndexing: !!s.publicTimetableSearchEngineIndexing,
    })
    setAssessments({
      publicAssessmentsEnabled: !!s.publicAssessmentsEnabled,
      publicAssessmentsShowInvigilatorNames: !!s.publicAssessmentsShowInvigilatorNames,
      publicAssessmentsShowVenues: !!s.publicAssessmentsShowVenues,
      publicAssessmentsSearchEngineIndexing: !!s.publicAssessmentsSearchEngineIndexing,
    })
  }, [settings.data])

  const save = async (kind: 'timetable' | 'assessments') => {
    await run(async () => {
      if (kind === 'timetable') await updateTimetable.mutateAsync({ data: timetable })
      else await updateAssessments.mutateAsync({ data: assessments })
      await refresh(getGetSchedulePublicSettingsQueryKey())
    }, kind === 'timetable' ? 'Public timetable settings saved.' : 'Public assessment settings saved.')
  }

  if (settings.isError) return <><PageHeader title="Public schedule access" /><ErrorState error={settings.error} onRetry={() => settings.refetch()} /></>

  return (
    <>
      <PageHeader title="Public schedule access" description="Choose whether people who are not signed in can view a published timetable, assessment schedule, or form. Each is off by default and controlled independently per branch." />

      {settings.isPending ? <Skeleton className="h-64 w-full" /> : (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card className="p-5">
            <div className="mb-3 flex items-center justify-between gap-3">
              <div className="flex items-center gap-2"><Globe2 className="h-4 w-4 text-brand" aria-hidden /><h2 className="font-semibold text-ink">Public regular timetable</h2></div>
              <Badge tone={timetable.publicTimetableEnabled ? 'ok' : 'neutral'}>{timetable.publicTimetableEnabled ? 'Public' : 'Off'}</Badge>
            </div>
            <ToggleRow label="Publish timetable publicly" description="Only the latest published version is shown. Drafts are never visible." checked={!!timetable.publicTimetableEnabled} disabled={!canTimetable} onChange={(v) => setTimetable((s) => ({ ...s, publicTimetableEnabled: v }))} />
            <ToggleRow label="Show teacher names" description="Otherwise lessons show the subject and room only." checked={!!timetable.publicShowTeacherNames} disabled={!canTimetable || !timetable.publicTimetableEnabled} onChange={(v) => setTimetable((s) => ({ ...s, publicShowTeacherNames: v }))} />
            <ToggleRow label="Show room names" description="Otherwise lessons show the subject and teacher only." checked={!!timetable.publicShowRoomNames} disabled={!canTimetable || !timetable.publicTimetableEnabled} onChange={(v) => setTimetable((s) => ({ ...s, publicShowRoomNames: v }))} />
            <ToggleRow label="Allow search engine indexing" description="When off, the page asks search engines not to index it." checked={!!timetable.publicTimetableSearchEngineIndexing} disabled={!canTimetable || !timetable.publicTimetableEnabled} onChange={(v) => setTimetable((s) => ({ ...s, publicTimetableSearchEngineIndexing: v }))} />
            <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-3">
                <Link to={`/${slug}/public/timetable${branchId ? `?branchId=${encodeURIComponent(branchId)}` : ''}` as never} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1.5 text-sm font-medium text-brand hover:underline">Open public page<ExternalLink className="h-3.5 w-3.5" aria-hidden /></Link>
                <button type="button" onClick={() => void copyLink('/public/timetable', 'Timetable')} className="inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-brand"><Share2 className="h-3.5 w-3.5" aria-hidden />Copy link</button>
              </div>
              {canTimetable && <Button size="sm" loading={updateTimetable.isPending} onClick={() => void save('timetable')}>Save timetable settings</Button>}
            </div>
          </Card>

          <Card className="p-5">
            <div className="mb-3 flex items-center justify-between gap-3">
              <div className="flex items-center gap-2"><Globe2 className="h-4 w-4 text-brand" aria-hidden /><h2 className="font-semibold text-ink">Public assessment schedule</h2></div>
              <Badge tone={assessments.publicAssessmentsEnabled ? 'ok' : 'neutral'}>{assessments.publicAssessmentsEnabled ? 'Public' : 'Off'}</Badge>
            </div>
            <ToggleRow label="Publish assessments publicly" description="Only published assessment sessions are shown. Candidate names are never included." checked={!!assessments.publicAssessmentsEnabled} disabled={!canAssessments} onChange={(v) => setAssessments((s) => ({ ...s, publicAssessmentsEnabled: v }))} />
            <ToggleRow label="Show invigilator names" description="Otherwise sessions show subject, room and classes only." checked={!!assessments.publicAssessmentsShowInvigilatorNames} disabled={!canAssessments || !assessments.publicAssessmentsEnabled} onChange={(v) => setAssessments((s) => ({ ...s, publicAssessmentsShowInvigilatorNames: v }))} />
            <ToggleRow label="Show venues" description="When off, the room is omitted from the public schedule." checked={!!assessments.publicAssessmentsShowVenues} disabled={!canAssessments || !assessments.publicAssessmentsEnabled} onChange={(v) => setAssessments((s) => ({ ...s, publicAssessmentsShowVenues: v }))} />
            <ToggleRow label="Allow search engine indexing" description="When off, the page asks search engines not to index it." checked={!!assessments.publicAssessmentsSearchEngineIndexing} disabled={!canAssessments || !assessments.publicAssessmentsEnabled} onChange={(v) => setAssessments((s) => ({ ...s, publicAssessmentsSearchEngineIndexing: v }))} />
            <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-3">
                <Link to={`/${slug}/public/assessments${branchId ? `?branchId=${encodeURIComponent(branchId)}` : ''}` as never} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1.5 text-sm font-medium text-brand hover:underline">Open public page<ExternalLink className="h-3.5 w-3.5" aria-hidden /></Link>
                <button type="button" onClick={() => void copyLink('/public/assessments', 'Assessment schedule')} className="inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-brand"><Share2 className="h-3.5 w-3.5" aria-hidden />Copy link</button>
              </div>
              {canAssessments && <Button size="sm" loading={updateAssessments.isPending} onClick={() => void save('assessments')}>Save assessment settings</Button>}
            </div>
          </Card>

          
        </div>
      )}

      <p className="mt-6 text-sm text-ink-2">Publication and public visibility are separate decisions. Publishing a timetable or assessment does not make it public. Switching a public view off takes effect immediately.</p>
    </>
  )
}
