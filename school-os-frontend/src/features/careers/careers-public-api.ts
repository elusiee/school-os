import axios from 'axios'

const BASE = (import.meta.env.VITE_API_URL ?? 'http://localhost:8080').replace(/\/+$/, '')

export type PublicVacancy = {
  id: string
  schoolName: string | null
  schoolSlug: string | null
  branchName: string | null
  title: string
  department: string | null
  jobCategory: string | null
  employmentType: string
  workMode: string | null
  location: string | null
  summary: string | null
  description?: string
  requirements?: string | null
  responsibilities?: string | null
  status: string
  publishedAt: string | null
  closesAt: string | null
}

export type Paged<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number }

export const careersPublicApi = {
  listVacancies: async (params: Record<string, string | number | undefined>) => {
    const { data } = await axios.get<Paged<PublicVacancy>>(`${BASE}/api/v1/careers/public/vacancies`, { params })
    return data
  },
  getVacancy: async (id: string) => {
    const { data } = await axios.get<PublicVacancy>(`${BASE}/api/v1/careers/public/vacancies/${id}`)
    return data
  },
}
