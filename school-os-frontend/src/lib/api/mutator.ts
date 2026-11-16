import type { AxiosRequestConfig } from 'axios'
import { api } from './client'
import type { ApiError } from './errors'

/** Orval calls this for every generated operation. */
export const apiRequest = <T>(config: AxiosRequestConfig, options?: AxiosRequestConfig): Promise<T> =>
  api.request<T>({ ...config, ...options }).then((res) => res.data)

export type ErrorType<E = unknown> = E extends unknown ? ApiError : never
export type BodyType<T> = T
