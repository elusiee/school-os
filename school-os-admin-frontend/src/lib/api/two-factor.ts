import { adminApi } from './client'
import type {
  TwoFactorStatusResponse,
  TwoFactorSetupResponse,
  TwoFactorRecoveryCodesResponse,
} from './generated/model'

export type TwoFactorStatus = TwoFactorStatusResponse
export type TwoFactorSetup = TwoFactorSetupResponse
export type TwoFactorRecoveryCodes = TwoFactorRecoveryCodesResponse

export const twoFactorAdminStatusKey = ['admin-two-factor', 'status'] as const

export const getAdminTwoFactorStatus = () =>
  adminApi.get<TwoFactorStatus>('/auth/2fa/status').then((r) => r.data)

export const setupAdminTwoFactor = () =>
  adminApi.post<TwoFactorSetup>('/auth/2fa/setup').then((r) => r.data)

export const confirmAdminTwoFactor = (code: string) =>
  adminApi.post<TwoFactorRecoveryCodes>('/auth/2fa/confirm', { code }).then((r) => r.data)

export const regenerateAdminRecoveryCodes = (code: string) =>
  adminApi.post<TwoFactorRecoveryCodes>('/auth/2fa/recovery-codes', { code }).then((r) => r.data)

export const disableAdminTwoFactor = (password: string, code: string) =>
  adminApi.post<void>('/auth/2fa/disable', { password, code }).then((r) => r.data)
