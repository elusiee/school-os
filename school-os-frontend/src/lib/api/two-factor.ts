import { apiRequest } from './mutator'
import type { LoginResponse } from './generated/model'

/**
 * Two-factor authentication (TOTP) endpoints for the signed-in school user.
 *
 * These live outside the generated client because `openapi/openapi.yaml` in this repo
 * predates the 2FA contract. `scripts/prepare-openapi.mjs` already patches the derived
 * spec, so the next full regeneration will replace this module with generated hooks.
 * Contract: `extras/docs/2FA-FRONTEND-INTEGRATION.md` in the backend repository.
 */

export interface TwoFactorStatus {
  enabled: boolean
  pendingEnrollment: boolean
  enabledAt?: string
  recoveryCodesRemaining: number
  /** Advisory only. Always false for school users today. */
  enrollmentRequired: boolean
}

export interface TwoFactorSetup {
  secret: string
  otpauthUri: string
  issuer: string
  account: string
  /** Seconds until the pending secret expires. */
  expiresIn: number
}

export interface TwoFactorRecoveryCodes {
  recoveryCodes: string[]
}

/** Returned instead of tokens when the password was correct but the account has 2FA. */
export interface TwoFactorChallenge {
  requiresTwoFactor: true
  challengeToken: string
  /** Seconds until the challenge must be completed. */
  expiresIn: number
}

/**
 * The generated `LoginResponse` only describes the token branch. The server sends either
 * that branch or the challenge branch, so callers narrow on `requiresTwoFactor`.
 */
export type LoginResult = LoginResponse & {
  requiresTwoFactor?: boolean
  challengeToken?: string
  expiresIn?: number
}

export const twoFactorStatusKey = ['two-factor', 'status'] as const

export const getTwoFactorStatus = () =>
  apiRequest<TwoFactorStatus>({ url: '/auth/2fa/status', method: 'GET' })

export const setupTwoFactor = () =>
  apiRequest<TwoFactorSetup>({ url: '/auth/2fa/setup', method: 'POST' })

export const confirmTwoFactor = (code: string) =>
  apiRequest<TwoFactorRecoveryCodes>({ url: '/auth/2fa/confirm', method: 'POST', data: { code } })

export const regenerateTwoFactorRecoveryCodes = (code: string) =>
  apiRequest<TwoFactorRecoveryCodes>({ url: '/auth/2fa/recovery-codes', method: 'POST', data: { code } })

export const disableTwoFactor = (password: string, code: string) =>
  apiRequest<void>({ url: '/auth/2fa/disable', method: 'POST', data: { password, code } })

/** Second login step. The challenge token is opaque, single-use and never a Bearer token. */
export const completeTwoFactorLogin = (challengeToken: string, code: string) =>
  apiRequest<LoginResponse>({ url: '/auth/2fa/login', method: 'POST', data: { challengeToken, code } })
