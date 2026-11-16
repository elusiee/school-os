import type { AxiosRequestConfig } from 'axios'
import { adminApi } from './client'
import type { ApiError } from './errors'

/** Custom mutator invoked by Orval generated hooks */
export const adminApiRequest = <T>(
  config: AxiosRequestConfig,
  options?: AxiosRequestConfig
): Promise<T> => {
  return adminApi.request<T>({ ...config, ...options }).then((res) => res.data)
}

export type ErrorType<E = unknown> = E extends unknown ? ApiError : never
export type BodyType<T> = T

