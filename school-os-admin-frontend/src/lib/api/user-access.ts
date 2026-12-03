import { adminApiRequest } from './mutator'

/** Platform-admin overrides for school user access recovery. */
export async function verifyUserEmail(userId: string, note?: string): Promise<void> {
  await adminApiRequest<void>({
    url: `/users/${encodeURIComponent(userId)}/verify-email`,
    method: 'POST',
    data: { note: note ?? null },
  })
}

export async function unverifyUserEmail(userId: string, note?: string): Promise<void> {
  await adminApiRequest<void>({
    url: `/users/${encodeURIComponent(userId)}/unverify-email`,
    method: 'POST',
    data: { note: note ?? null },
  })
}

export async function resetAdminTwoFactor(adminId: string, note?: string): Promise<void> {
  await adminApiRequest<void>({
    url: `/admin/admins/${encodeURIComponent(adminId)}/reset-2fa`,
    method: 'POST',
    data: { note: note ?? null },
  })
}

export async function resetUserTwoFactor(userId: string, note?: string): Promise<void> {
  await adminApiRequest<void>({
    url: `/users/${encodeURIComponent(userId)}/reset-2fa`,
    method: 'POST',
    data: { note: note ?? null },
  })
}
