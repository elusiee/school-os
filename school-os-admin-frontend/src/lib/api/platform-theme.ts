import axios from 'axios'
import type { PlatformThemeResponse } from '@/lib/api/generated/model'
import { config } from '@/lib/config'

export const publicConfigQueryKey = ['public-config'] as const

export interface PublicConfigWithTheme {
  recaptchaEnabled?: boolean
  recaptchaSiteKey?: string
  theme?: Partial<PlatformThemeResponse> | null
}

/** Unauthenticated public config; used as a fallback when the admin theme endpoint is unavailable. */
export async function fetchPublicConfig(signal?: AbortSignal): Promise<PublicConfigWithTheme> {
  const { data } = await axios.get<PublicConfigWithTheme>(
    `${config.apiBaseUrl}/api/v1/public/config`,
    { signal, timeout: 8000 }
  )
  return data ?? {}
}
