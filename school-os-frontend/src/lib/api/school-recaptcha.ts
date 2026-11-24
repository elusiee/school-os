import { useMutation, useQuery } from '@tanstack/react-query'
import { apiRequest } from './mutator'

export interface SchoolRecaptchaSettings {
  platformEnabled: boolean
  schoolEnabled: boolean
  active: boolean
}

export const schoolRecaptchaKey = ['settings', 'recaptcha'] as const

export const getSchoolRecaptcha = () =>
  apiRequest<SchoolRecaptchaSettings>({ url: '/organizations/recaptcha', method: 'GET' })

export const updateSchoolRecaptcha = (recaptchaEnabled: boolean) =>
  apiRequest<SchoolRecaptchaSettings>({
    url: '/organizations/recaptcha',
    method: 'PUT',
    data: { recaptchaEnabled },
  })

export function useSchoolRecaptcha() {
  return useQuery({
    queryKey: schoolRecaptchaKey,
    queryFn: getSchoolRecaptcha,
    staleTime: 30_000,
  })
}

export function useUpdateSchoolRecaptcha() {
  return useMutation({
    mutationFn: (enabled: boolean) => updateSchoolRecaptcha(enabled),
  })
}
