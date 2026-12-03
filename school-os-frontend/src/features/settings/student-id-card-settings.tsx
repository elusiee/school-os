import { useEffect, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Card, Field, Input } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { normalizeError } from '@/lib/api/errors'
import { useGetStudentIdCardConfig, useUpdateStudentIdCardConfig, type StudentIdCardConfig } from '@/lib/api/student-id-cards'
import { useToasts } from '@/stores/toast'

export function StudentIdCardSettings({ canEdit }: { canEdit: boolean }) {
  const query = useGetStudentIdCardConfig()
  const update = useUpdateStudentIdCardConfig()
  const toast = useToasts((state) => state.push)
  const [config, setConfig] = useState<StudentIdCardConfig>({
    layout: 'CLASSIC', primaryColor: '#164E63', accentColor: '#38BDF8',
    showBranch: true, showClass: true,
    returnInstructions: 'If found, please return this card to the school office.',
  })

  useEffect(() => {
    if (query.data) setConfig(query.data)
  }, [query.data])

  const save = async () => {
    try {
      await update.mutateAsync(config)
      toast('Student ID card design saved for the whole school.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    }
  }

  return (
    <Card className="p-5">
      <h2 className="text-sm font-semibold text-ink">Student ID card design</h2>
      <p className="mt-0.5 text-sm text-ink-2">This template applies across the organization. Each card displays the student’s home branch.</p>
      {query.isError && <p role="alert" className="mt-3 text-sm text-danger">Could not load card settings. Refresh and try again.</p>}
      <fieldset disabled={!canEdit || query.isPending || update.isPending} className="mt-4 space-y-4">
        <Field id="id-card-layout" label="Layout">
          {(a) => <Select {...a} value={config.layout} onChange={(event) => setConfig((current) => ({ ...current, layout: event.target.value as StudentIdCardConfig['layout'] }))}>
            <option value="CLASSIC">Classic</option>
            <option value="COMPACT">Compact</option>
          </Select>}
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          {(['primaryColor', 'accentColor'] as const).map((field) => (
            <Field key={field} id={`id-card-${field}`} label={field === 'primaryColor' ? 'Main color' : 'Accent color'}>
              {(a) => <div className="flex items-center gap-2">
                <input type="color" aria-label={`${field} picker`} value={config[field]} onChange={(event) => setConfig((current) => ({ ...current, [field]: event.target.value.toUpperCase() }))} className="h-10 w-12 cursor-pointer rounded-lg border border-line bg-surface p-1" />
                <Input {...a} value={config[field]} maxLength={7} className="font-mono uppercase" onChange={(event) => setConfig((current) => ({ ...current, [field]: event.target.value }))} />
              </div>}
            </Field>
          ))}
        </div>
        <Switch label="Show branch" checked={config.showBranch} onCheckedChange={(showBranch) => setConfig((current) => ({ ...current, showBranch }))} />
        <Switch label="Show class section" checked={config.showClass} onCheckedChange={(showClass) => setConfig((current) => ({ ...current, showClass }))} />
        <Field id="id-card-return-instructions" label="Back-of-card instructions" hint="Maximum 180 characters">
          {(a) => <Input {...a} maxLength={180} value={config.returnInstructions} onChange={(event) => setConfig((current) => ({ ...current, returnInstructions: event.target.value }))} />}
        </Field>
        {canEdit && <div className="flex justify-end"><Button onClick={save} loading={update.isPending} disabled={query.isPending || query.isError || config.returnInstructions.length > 180}>Save card design</Button></div>}
      </fieldset>
    </Card>
  )
}
