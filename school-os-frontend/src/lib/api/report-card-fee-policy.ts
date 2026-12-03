import { apiRequest } from './mutator'

export type FeeCategory = 'SCHOOL_FEES' | 'OTHER_FEES'

export interface ReportCardFeePolicy {
  organizationId: string
  allowPartPaymentAccess: boolean
  allowOwingSchoolFees: boolean
  allowOwingOtherFees: boolean
  configured: boolean
  updatedAt?: string | null
}

export interface ReportCardFeePolicyInput {
  allowPartPaymentAccess: boolean
  allowOwingSchoolFees: boolean
  allowOwingOtherFees: boolean
}

export interface CategoryBreakdown {
  feeCategory: FeeCategory | string
  totalAmount: number
  amountPaid: number
  balanceDue: number
  paymentStatus: string
  restricting: boolean
}

export interface BlockingBillSummary {
  billId: string
  feeStructureId?: string | null
  feeName: string
  feeCategory: FeeCategory | string
  academicSessionName?: string | null
  termName?: string | null
  totalAmount: number
  amountPaid: number
  balanceDue: number
  status: string
}

export interface StudentFeeClearanceDecision {
  canViewReportCard: boolean
  accessStatus: 'ALLOWED' | 'RESTRICTED' | string
  restrictionReason?: string | null
  studentProfileId: string
  studentName: string
  admissionNumber?: string | null
  academicSessionId?: string | null
  academicSessionName?: string | null
  termId?: string | null
  termName?: string | null
  paymentStatus: 'NONE' | 'PAID' | 'PARTIALLY_PAID' | 'UNPAID' | string
  totalApplicableFee: number
  amountPaid: number
  outstandingBalance: number
  applicableFeeCategories: string[]
  categoryBreakdowns: CategoryBreakdown[]
  blockingObligations: BlockingBillSummary[]
  paymentActionAvailable: boolean
}

export interface VerifiedTransactionResult {
  id: string
  studentProfileId: string
  amount: number
  status: 'PENDING' | 'SUCCESSFUL' | 'FAILED' | 'MANUALLY_VERIFIED' | string
  paymentMethod: string
  paymentReference: string
  verifiedAt?: string | null
}

export const reportCardFeePolicyKeys = {
  policy: ['report-card', 'access-policy'] as const,
  access: (studentId: string, termId: string) => ['report-card', 'access', studentId, termId] as const,
}

export const getReportCardFeePolicy = () =>
  apiRequest<ReportCardFeePolicy>({ url: '/report-card/access-policy', method: 'GET' })

export const saveReportCardFeePolicy = (data: ReportCardFeePolicyInput) =>
  apiRequest<ReportCardFeePolicy>({ url: '/report-card/access-policy', method: 'PUT', data })

export const getStudentReportCardAccess = (studentId: string, termId: string) =>
  apiRequest<StudentFeeClearanceDecision>({
    url: `/report-card/results/student/${studentId}/term/${termId}/access`,
    method: 'GET',
  })

export const verifyStudentTransaction = (reference: string) =>
  apiRequest<VerifiedTransactionResult>({
    url: `/finance/transactions/verify/${encodeURIComponent(reference)}`,
    method: 'POST',
  })

export function formatFeeCategory(category?: string | null): string {
  return category?.toUpperCase() === 'OTHER_FEES' ? 'Other fees' : 'School fees'
}

export function formatClearanceStatus(status?: string | null): string {
  switch (status?.toUpperCase()) {
    case 'PAID':
      return 'Paid'
    case 'PARTIALLY_PAID':
      return 'Partially paid'
    case 'UNPAID':
      return 'Unpaid'
    case 'NONE':
      return 'No obligations'
    default:
      return status || 'Pending'
  }
}
