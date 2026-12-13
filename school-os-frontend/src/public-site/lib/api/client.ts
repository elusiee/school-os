import axios, { type AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'
import { config } from '@/public-site/lib/config'
import { ApiError, normalizeError } from './errors'

interface RetriableRequestConfig extends InternalAxiosRequestConfig {
  _retried?: boolean
}

export function createPublicApiClient(): AxiosInstance {
  const client = axios.create({
    baseURL: `${config.apiBaseUrl}/api/v1/public/website`,
    timeout: 30_000,
  })

  client.interceptors.response.use(
    (res) => res,
    (error: AxiosError) => {
      throw normalizeError(error)
    }
  )

  return client
}

export const publicApi = createPublicApiClient()
