import { useEffect, useMemo } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { makeEnrollSchema, type EnrollValues } from './schemas'
import { findStudentByAdmissionNumber, useAdmissionCheck } from './admission'
import { useSectionOptions, useSessionTerm } from '@/features/academics/options'
import { useBrand } from '@/features/settings/brand-context'
import { formatAdmissionNumber } from '@/features/settings/brand'
import { useBranches } from '@/app/workspace'
import { useToasts } from '@/stores/toast'
import { fullName } from '@/lib/format'
import { getLoadDirectoryQueryKey, useEnrollStudent } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { Field, Input } from '@/components/ui/primitives'
import { Combobox, Segmented, Select } from '@/components/ui/controls'
import { CustomFieldsSection, useCustomFields } from '@/features/forms/custom-fields-section'

const todayIso = () => new Date().toISOString().slice(0, 10)

export function EnrollDialog({ open, onOpenChange, onEnrolled }: { open: boolean; onOpenChange: (o: boolean) => void; onEnrolled?: (id?: string) => void }) {
  const { brand } = useBrand()
  const { active } = useBranches()
  const sections = useSectionOptions(open)
  const st = useSessionTerm(open)
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const enroll = useEnrollStudent()
  const cf = useCustomFields({ kind: 'student', open, mode: 'create' })
  // The school decides: automatic numbering, or the person enrolling types each number.
  const auto = brand.admissionConfig.enabled
  const nextExample = formatAdmissionNumber(brand.admissionConfig, brand.admissionConfig.currentSequenceCounter, undefined, active?.code ?? undefined)
  const schema = useMemo(() => makeEnrollSchema(!auto), [auto])
  const { register, control, handleSubmit, reset, setValue, setError, watch, formState: { errors, isSubmitting } } = useForm<EnrollValues>({
    resolver: zodResolver(schema),
    defaultValues: { admissionNumber: '', firstName: '', lastName: '', otherNames: '', dateOfBirth: '', admissionDate: todayIso(), classSectionId: '', termId: '' },
  })
  useEffect(() => { setValue('termId', st.termId, { shouldValidate: !!st.termId }) }, [st.termId, setValue])
  useEffect(() => { if (open) reset({ admissionNumber: '', firstName: '', lastName: '', otherNames: '', dateOfBirth: '', admissionDate: todayIso(), classSectionId: '', termId: st.termId }) }, [open]) // eslint-disable-line react-hooks/exhaustive-deps

  const typed = watch('admissionNumber') ?? ''
  const check = useAdmissionCheck(typed, !auto && open)

  const submit = handleSubmit(async (v) => {
    if (!cf.validate()) return
    const customFields = cf.payload()
    try {
      if (!auto) {
        // Check again right now, in case someone else used the number while this form was open.
        const clash = await findStudentByAdmissionNumber(v.admissionNumber ?? '')
        if (clash) return setError('admissionNumber', { message: `Already used by ${fullName(clash)}. Choose a different number.` })
      }
      const created = await enroll.mutateAsync({ data: { ...v, admissionNumber: auto ? undefined : v.admissionNumber?.trim(), otherNames: v.otherNames || undefined, classSectionId: v.classSectionId || undefined, customFields } })
      await qc.invalidateQueries({ queryKey: getLoadDirectoryQueryKey().slice(0, 1) })
      toast(`${v.firstName} ${v.lastName} was enrolled${created.admissionNumber ? ` with admission number ${created.admissionNumber}` : ''}.`, 'ok')
      onOpenChange(false)
      onEnrolled?.(created.id)
    } catch (e) {
      const err = cf.intercept(e)
      if (err.kind === 'conflict' || /admission/i.test(err.message)) setError('admissionNumber', { message: err.message })
      else toast(err.message, 'danger')
    }
  })

  return (
    <Modal
      open={open} onOpenChange={onOpenChange} size="lg" title="Enroll student" description="Add a new student and place them in a class."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="enroll-form" type="submit" loading={isSubmitting} disabled={!auto && check.state === 'taken'}>Enroll student</Button></>}
    >
      <form id="enroll-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="firstName" label="First name" required error={errors.firstName?.message}>{(a) => <Input {...a} autoComplete="off" autoFocus {...register('firstName')} />}</Field>
          <Field id="lastName" label="Last name" required error={errors.lastName?.message}>{(a) => <Input {...a} autoComplete="off" {...register('lastName')} />}</Field>
        </div>
        <Field id="otherNames" label="Other names" error={errors.otherNames?.message}>{(a) => <Input {...a} autoComplete="off" {...register('otherNames')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="dateOfBirth" label="Date of birth" required error={errors.dateOfBirth?.message}>{(a) => <Input {...a} type="date" max={todayIso()} {...register('dateOfBirth')} />}</Field>
          <div className="space-y-1.5">
            <p id="gender-label" className="text-sm font-medium text-ink">Gender <span className="text-danger" aria-hidden>*</span></p>
            <Controller control={control} name="gender" render={({ field }) => (
              <Segmented label="Gender" value={(field.value ?? '') as 'MALE'} onChange={field.onChange} options={[{ value: 'MALE', label: 'Male' }, { value: 'FEMALE', label: 'Female' }, { value: 'OTHER', label: 'Other' }]} />
            )} />
            {errors.gender && <p role="alert" className="text-xs font-medium text-danger">{errors.gender.message}</p>}
          </div>
        </div>
        <hr className="border-line" />
        <div className="grid gap-4 sm:grid-cols-2">
          {auto ? (
            <div className="space-y-1.5">
              <p className="text-sm font-medium text-ink">Admission number</p>
              <p className="flex h-10 items-center rounded-lg border border-dashed border-line bg-surface-2 px-3 text-sm text-ink-2">Assigned automatically</p>
              <p className="text-xs text-ink-3">It will look like <span className="font-mono">{nextExample}</span>. You'll see the real number once the student is enrolled.</p>
              {brand.admissionConfig.format.includes('{BRANCH}') && !active?.code && (
                <p className="text-xs font-medium text-danger">Active campus does not have a branch code set. Add one in Campuses to generate admission numbers.</p>
              )}
            </div>
          ) : (
            <Field id="admissionNumber" label="Admission number" required
              hint={check.state === 'checking' ? 'Checking whether it is free…' : check.state === 'available' ? 'This number is available.' : check.state === 'unknown' ? "Couldn't check right now. It will be checked again when you enroll." : 'Type the number exactly as it should appear.'}
              error={errors.admissionNumber?.message ?? (check.state === 'taken' && check.takenBy ? `Already used by ${fullName(check.takenBy)}. Choose a different number.` : undefined)}>
              {(a) => <Input {...a} className="font-mono" autoComplete="off" {...register('admissionNumber')} />}
            </Field>
          )}
          <Field id="admissionDate" label="Admission date" required error={errors.admissionDate?.message}>{(a) => <Input {...a} type="date" {...register('admissionDate')} />}</Field>
        </div>
        <Field id="classSectionId" label="Class section" hint="You can leave this empty and place the student later." error={errors.classSectionId?.message}>
          {(a) => <Controller control={control} name="classSectionId" render={({ field }) => <Combobox id={a.id} value={field.value ?? ''} onChange={field.onChange} options={sections.options} loading={sections.loading} clearable placeholder="Search class sections…" />} />}
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="session" label="Session" required>{(a) => <Select {...a} value={st.sessionId} onChange={(e) => st.setSessionId(e.target.value)} disabled={st.loading && !st.sessionOptions.length}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}{o.hint ? ` (${o.hint})` : ''}</option>)}</Select>}</Field>
          <Field id="termId" label="Term" required error={errors.termId?.message}>
            {(a) => <Select {...a} value={st.termId} onChange={(e) => st.setTermId(e.target.value)} placeholder={st.termOptions.length ? 'Choose a term' : 'No terms in this session'}>{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}{o.hint ? ` (${o.hint})` : ''}</option>)}</Select>}
          </Field>
        </div>
        <CustomFieldsSection cf={cf} idPrefix="enroll-cf" />
      </form>
    </Modal>
  )
}
