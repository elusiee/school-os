export const config = {
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, ''),
  appName: (import.meta.env.VITE_APP_NAME ?? 'Aula Platform Admin') as string,
}

