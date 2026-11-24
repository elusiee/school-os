import { config } from '@/lib/config'
import { ApiError } from '@/lib/api/errors'
import { apiRequest } from '@/lib/api/mutator'
import { scope } from '@/lib/tenant/scope'

interface Grecaptcha { ready: (cb: () => void) => void; execute: (siteKey: string, opts: { action: string }) => Promise<string> }
declare global { interface Window { grecaptcha?: Grecaptcha } }

export interface CaptchaSettings { enabled: boolean; siteKey: string }

let settings: Promise<CaptchaSettings> | null = null
let settingsFor: string | null = null

/**
 * Whether the backend wants a token, and the public site key to make one.
 * Asked once per school (and once before any school exists, on the registration page).
 * If the backend cannot be asked, fall back to the build-time key, if there is one.
 */
export function loadCaptchaSettings(): Promise<CaptchaSettings> {
  const slug = scope.getSlug() ?? ''
  if (!settings || settingsFor !== slug) {
    settingsFor = slug
    settings = apiRequest<{ recaptchaEnabled?: boolean; recaptchaSiteKey?: string }>({
      url: '/public/config',
      method: 'GET',
      params: slug ? { schoolSlug: slug } : undefined,
    })
      .then((c) => ({ enabled: !!c.recaptchaEnabled && !!c.recaptchaSiteKey, siteKey: c.recaptchaSiteKey ?? '' }))
      .catch(() => { settings = null; return { enabled: !!config.recaptchaSiteKey, siteKey: config.recaptchaSiteKey } })
  }
  return settings
}

let loading: Promise<Grecaptcha> | null = null

/** Loads Google's script once. A failed load is forgotten so the next attempt can retry. */
function load(siteKey: string): Promise<Grecaptcha> {
  if (window.grecaptcha) return Promise.resolve(window.grecaptcha)
  if (!loading) {
    loading = new Promise<Grecaptcha>((resolve, reject) => {
      const el = document.createElement('script')
      el.src = `https://www.google.com/recaptcha/api.js?render=${encodeURIComponent(siteKey)}`
      el.async = true
      el.onload = () => (window.grecaptcha ? resolve(window.grecaptcha) : reject(new Error('reCAPTCHA did not initialise')))
      el.onerror = () => reject(new Error('reCAPTCHA could not be loaded'))
      document.head.appendChild(el)
    }).catch((e) => { loading = null; throw e })
  }
  return loading
}

/**
 * A fresh single-use token for one action, or undefined when the backend is not asking for one.
 * Tokens expire after about two minutes and can be verified once, so ask right before sending, never ahead of time.
 */
export async function getRecaptchaToken(action: string): Promise<string | undefined> {
  const { enabled, siteKey } = await loadCaptchaSettings()
  if (!enabled) return undefined
  try {
    const g = await load(siteKey)
    return await new Promise<string>((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('reCAPTCHA timed out')), 10_000)
      g.ready(() => g.execute(siteKey, { action }).then((t) => { clearTimeout(timer); resolve(t) }, (e) => { clearTimeout(timer); reject(e) }))
    })
  } catch {
    throw new ApiError({ message: "We couldn't run the security check. Check your connection, disable any blocker for this site, and try again.", kind: 'network' })
  }
}

/** The backend answers a failed check with 400 and a RecaptchaVerificationException message. */
export const isCaptchaFailure = (e: { message: string; status: number | null }) => e.status === 400 && /captcha/i.test(e.message)

/**
 * Register and forgot-password declare recaptchaToken as required (at least one character), even when the backend
 * has the check switched off. In that case send an obvious placeholder rather than an empty value the validator rejects.
 */
export const tokenOrPlaceholder = (token: string | undefined) => token ?? 'recaptcha-not-required'
