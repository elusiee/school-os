import { z } from 'zod'

// Rules mirror the request schemas in openapi.yaml (LoginRequest, OrganizationRegistrationRequest).
export const loginSchema = z.object({
  email: z.string().trim().min(1, 'Enter your email address').email('Enter a valid email address'),
  password: z.string().min(1, 'Enter your password'),
})
export type LoginValues = z.infer<typeof loginSchema>

/**
 * The second login step. Accepts a 6-digit TOTP code or a recovery code;
 * the backend normalises spaces and dashes itself.
 */
export const twoFactorCodeSchema = z.object({
  code: z.string().trim().min(1, 'Enter the code from your authenticator app').max(32, 'That code is too long'),
})
export type TwoFactorCodeValues = z.infer<typeof twoFactorCodeSchema>

const optionalText = z.string().trim().optional()
/** Same pattern as the backend (case is folded to lower on the server). */
export const SLUG_PATTERN = /^[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*$/
/** "St. Mary's College" -> "st-marys-college" */
export function slugify(name: string): string {
  return name.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/['’]/g, '').replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '')
}
export const registerSchema = z.object({
  organizationName: z.string().trim().min(1, 'Enter the school name'),
  schoolSlug: z.string().trim().min(1, 'Choose the school address').regex(SLUG_PATTERN, 'Use letters, numbers and single hyphens only, like st-marys-college'),
  email: z.string().trim().min(1, 'Enter the school email').email('Enter a valid email address'),
  address: optionalText,
  phone: optionalText,
  ownerFirstName: z.string().trim().min(1, 'Enter a first name'),
  ownerLastName: z.string().trim().min(1, 'Enter a last name'),
  ownerOtherNames: optionalText,
  ownerEmail: z.string().trim().min(1, 'Enter the administrator email').email('Enter a valid email address'),
  ownerPhone: optionalText,
  ownerPassword: z.string().min(8, 'Use at least 8 characters'),
})
export type RegisterValues = z.infer<typeof registerSchema>
