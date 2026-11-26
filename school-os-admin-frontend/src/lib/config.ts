export const config = {
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, ''),
  appName: (import.meta.env.VITE_APP_NAME ?? 'School OS Admin') as string,
  schoolAppUrl: (
    import.meta.env.VITE_SCHOOL_APP_URL ??
    import.meta.env.VITE_SCHOOL_FRONTEND_URL ??
    'http://localhost:5173'
  ).replace(/\/$/, ''),
  docsPortalUrl: (import.meta.env.VITE_DOCS_URL ?? 'http://localhost:8000').replace(/\/$/, ''),
}

