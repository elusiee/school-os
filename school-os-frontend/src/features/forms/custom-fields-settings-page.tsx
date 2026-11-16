import { useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { usePermissions } from '@/lib/permissions/use-permissions'
import {
  getStudentOnboardingQueryKey, getUserRegistrationQueryKey, useStudentOnboarding, useUserRegistration,
} from '@/lib/api/generated/endpoints/custom-field-definition-controller/custom-field-definition-controller'
import type { FormResponse } from '@/lib/api/generated/model'
import { Skeleton } from '@/components/ui/primitives'
import { Tabs } from '@/components/ui/controls'
import { ErrorState, PageHeader } from '@/components/ui/states'
import { FieldManager } from './field-manager'
import { FormPreview } from './form-builder-page'

type Kind = 'user' | 'student'

/** The extra information a school collects when it adds a person or enrolls a student. Same field manager as the form builder. */
export function CustomFieldsSettingsPage() {
  const { has } = usePermissions()
  const [kind, setKind] = useState<Kind>('user')
  return (
    <>
      <PageHeader title="Custom fields" description="Extra information your school collects when it adds people or enrolls students. It appears under “Additional information” on those screens." />
      <div className="mb-4"><Tabs label="Which people" value={kind} onChange={setKind} tabs={[{ value: 'user', label: 'Users and staff' }, { value: 'student', label: 'Students' }]} /></div>
      <FieldSet key={kind} kind={kind} editable={has('FORM_UPDATE')} />
    </>
  )
}

function FieldSet({ kind, editable }: { kind: Kind; editable: boolean }) {
  const qc = useQueryClient()
  const userQ = useUserRegistration({ query: { enabled: kind === 'user', retry: false } })
  const studentQ = useStudentOnboarding({ query: { enabled: kind === 'student', retry: false } })
  const q = kind === 'user' ? userQ : studentQ
  const form = q.data
  const replace = (f: FormResponse) => qc.setQueryData(kind === 'user' ? getUserRegistrationQueryKey() : getStudentOnboardingQueryKey(), f)

  if (q.isError) return <ErrorState error={q.error} onRetry={() => q.refetch()} />
  if (!form) return <div className="space-y-3"><Skeleton className="h-8 w-48" /><Skeleton className="h-48 w-full" /></div>
  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <section aria-label="Fields">
        <FieldManager form={form} onForm={replace} editable={editable} readOnlyReason={editable ? undefined : 'You can look at these fields but not change them.'} />
        <p className="mt-3 text-xs text-ink-3">Switching a field off hides it from new records. Values already saved are kept.</p>
      </section>
      <section aria-label="Preview" className="lg:sticky lg:top-4 lg:self-start"><FormPreview form={{ ...form, title: undefined, description: undefined }} /></section>
    </div>
  )
}
