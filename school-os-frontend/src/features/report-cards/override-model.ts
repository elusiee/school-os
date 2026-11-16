import { z } from 'zod'
import type { ReportCardResponse, ResultOverrideRequest } from '@/lib/api/generated/model'

const isScore = (v: string) => /^\d+(\.\d+)?$/.test(v)

// Mirrors ResultOverrideRequest: total and average scores and a reason are required; position and the two remarks are optional.
export const overrideSchema = z.object({
  totalScore: z.string().trim().refine(isScore, 'Enter the total score as a number, 0 or more'),
  averageScore: z.string().trim().refine(isScore, 'Enter the average score as a number, 0 or more'),
  position: z.string().trim().refine((v) => v === '' || (/^\d+$/.test(v) && Number(v) >= 1), 'Enter a whole number from 1, or leave it empty'),
  teacherRemark: z.string(),
  principalRemark: z.string(),
  reason: z.string().trim().min(1, 'Say why this result is being changed'),
})
export type OverrideFormValues = z.infer<typeof overrideSchema>

/** The form starts from what the report card shows now. The reason always starts empty. */
export const overrideToForm = (c: Pick<ReportCardResponse, 'totalScore' | 'averageScore' | 'position' | 'teacherRemark' | 'principalRemark'>): OverrideFormValues => ({
  totalScore: c.totalScore == null ? '' : String(c.totalScore),
  averageScore: c.averageScore == null ? '' : String(c.averageScore),
  position: c.position == null ? '' : String(c.position),
  teacherRemark: c.teacherRemark ?? '',
  principalRemark: c.principalRemark ?? '',
  reason: '',
})

/** Empty optional boxes are left out of the request instead of being sent as empty text. */
export const toOverrideRequest = (v: OverrideFormValues): ResultOverrideRequest => ({
  totalScore: Number(v.totalScore),
  averageScore: Number(v.averageScore),
  position: v.position.trim() === '' ? undefined : Number(v.position),
  teacherRemark: v.teacherRemark.trim() || undefined,
  principalRemark: v.principalRemark.trim() || undefined,
  reason: v.reason.trim(),
})
