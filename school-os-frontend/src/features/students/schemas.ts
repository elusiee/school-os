import { z } from 'zod'

const today = () => new Date().toISOString().slice(0, 10)
const date = (what: string) => z.string().min(1, `Enter ${what}`).regex(/^\d{4}-\d{2}-\d{2}$/, `Enter ${what}`)

// Mirrors StudentCreateRequest. The admission number is required only when the school types them by hand; with automatic numbering the backend assigns it.
export const makeEnrollSchema = (manualAdmissionNumber: boolean) => z.object({
  admissionNumber: manualAdmissionNumber ? z.string().trim().min(1, 'Enter an admission number') : z.string().trim().optional(),
  firstName: z.string().trim().min(1, 'Enter a first name'),
  lastName: z.string().trim().min(1, 'Enter a last name'),
  otherNames: z.string().trim().optional(),
  dateOfBirth: date('a date of birth').refine((d) => d < today(), 'Date of birth must be in the past'),
  gender: z.enum(['MALE', 'FEMALE', 'OTHER'], { message: 'Choose a gender' }),
  admissionDate: date('an admission date'),
  classSectionId: z.string().optional(),
  termId: z.string().min(1, 'Choose a term'),
}).refine((v) => !v.dateOfBirth || !v.admissionDate || v.admissionDate >= v.dateOfBirth, { path: ['admissionDate'], message: 'Admission cannot be before the date of birth' })
export type EnrollValues = z.infer<ReturnType<typeof makeEnrollSchema>>

// Mirrors StudentUpdateRequest. suspendedDays only makes sense while suspended.
export const editSchema = z.object({
  firstName: z.string().trim().min(1, 'Enter a first name'),
  lastName: z.string().trim().min(1, 'Enter a last name'),
  otherNames: z.string().trim().optional(),
  gender: z.enum(['MALE', 'FEMALE', 'OTHER']),
  enrollmentStatus: z.enum(['ACTIVE', 'GRADUATED', 'WITHDRAWN', 'SUSPENDED', 'EXPELLED']),
  suspendedDays: z.number().int().min(1, 'Enter at least 1 day').max(365, 'Enter 365 days or fewer').optional(),
}).refine((v) => v.enrollmentStatus !== 'SUSPENDED' || !!v.suspendedDays, { path: ['suspendedDays'], message: 'Enter how many days' })
export type EditValues = z.infer<typeof editSchema>
