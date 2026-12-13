import { publicApi } from './client'

export interface PublicPlan {
  id: string
  name: string
  code: string
  description?: string | null
  price: number | string
  currency: string
  billingInterval: string
  maxUsers?: number | null
  maxBranches?: number | null
  maxStudents?: number | null
  storageLimitMb?: number | null
  supportLevel?: string | null
  trialEligible?: boolean
  prices?: Record<string, number | string>
  academicSessionMonths?: number | null
  billingArrangement?: string | null
}

export async function listPublicPlans(): Promise<PublicPlan[]> {
  const { data } = await publicApi.get<PublicPlan[]>('/plans')
  return Array.isArray(data) ? data : []
}
