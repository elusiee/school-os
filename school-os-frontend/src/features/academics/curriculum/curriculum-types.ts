export type CurriculumProgressStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'PENDING' | 'COMPLETED'

export const CURRICULUM_PROGRESS_STATUSES: readonly CurriculumProgressStatus[] = [
  'NOT_STARTED',
  'IN_PROGRESS',
  'PENDING',
  'COMPLETED',
]

export const CURRICULUM_PROGRESS_LABELS: Record<CurriculumProgressStatus, string> = {
  NOT_STARTED: 'Not started',
  IN_PROGRESS: 'In progress',
  PENDING: 'Pending',
  COMPLETED: 'Completed',
}
