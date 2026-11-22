export const config = {
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, ''),
  /** Google reCAPTCHA v3 site key. Empty means the backend is not asking for a token (local development). */
  recaptchaSiteKey: (import.meta.env.VITE_RECAPTCHA_SITE_KEY ?? '') as string,
  appName: (import.meta.env.VITE_APP_NAME ?? 'School OS') as string,
}
