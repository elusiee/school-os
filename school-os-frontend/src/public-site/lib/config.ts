export const config = {
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, ''),
  siteUrl: (import.meta.env.VITE_SITE_URL ?? (typeof window !== 'undefined' ? window.location.origin : 'http://localhost:5173')).replace(/\/$/, ''),
  schoolAppUrl: (import.meta.env.VITE_SCHOOL_APP_URL ?? (typeof window !== 'undefined' ? window.location.origin : 'http://localhost:5173')).replace(/\/$/, ''),
  schoolDocsUrl: (import.meta.env.VITE_SCHOOL_DOCS_URL ?? 'http://localhost:5174/docs').replace(/\/$/, ''),
  recaptchaSiteKey: import.meta.env.VITE_RECAPTCHA_SITE_KEY ?? '',
}
