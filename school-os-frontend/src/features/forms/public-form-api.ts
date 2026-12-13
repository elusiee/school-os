import { useMutation, useQuery } from '@tanstack/react-query'
import type { UseMutationOptions, UseQueryOptions } from '@tanstack/react-query'
import { apiRequest } from '@/lib/api/mutator'
import type { ErrorType } from '@/lib/api/mutator'
import type { FieldResponse } from '@/lib/api/generated/model'

export interface PublicFormField extends Pick<FieldResponse, 'id' | 'fieldKey' | 'label' | 'helpText' | 'type' | 'required' | 'sortOrder' | 'minLength' | 'maxLength' | 'minValue' | 'maxValue' | 'pattern' | 'options'> {}

export interface PublicFormResponse {
  id?: string
  title?: string
  description?: string
  allowMultipleSubmissions?: boolean
  opensAt?: string
  closesAt?: string
  fields?: PublicFormField[]
}

export const getPublicForm = (formId: string, params?: { branchId?: string }, signal?: AbortSignal) =>
  apiRequest<PublicFormResponse>({ url: `/public/forms/${formId}`, method: 'GET', params, signal })

export const useGetPublicForm = (formId: string, params?: { branchId?: string }, options?: { query?: Partial<UseQueryOptions<PublicFormResponse, ErrorType<unknown>>> }) =>
  useQuery<PublicFormResponse, ErrorType<unknown>>({
    queryKey: [`/public/forms/${formId}`, params],
    queryFn: ({ signal }) => getPublicForm(formId, params, signal),
    enabled: !!formId,
    ...options?.query,
  })

export const submitPublicForm = (formId: string, data: { answers: Record<string, unknown> }, params?: { branchId?: string }) =>
  apiRequest<void>({ url: `/public/forms/${formId}/submissions`, method: 'POST', params, data, headers: { 'Content-Type': 'application/json' } })

export const useSubmitPublicForm = (formId: string, params?: { branchId?: string }, options?: { mutation?: UseMutationOptions<void, ErrorType<unknown>, { answers: Record<string, unknown> }> }) =>
  useMutation<void, ErrorType<unknown>, { answers: Record<string, unknown> }>({
    mutationFn: (data) => submitPublicForm(formId, data, params),
    ...options?.mutation,
  })
