import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from '@tanstack/react-router'
import { QueryClientProvider } from '@tanstack/react-query'
import { router } from '@/app/router'
import { bootstrapClient } from '@/lib/api/query-client'
import { applyTheme, useTheme } from '@/stores/theme'
import { initSentry } from '@/lib/sentry'
import { initSessionSync } from '@/lib/auth/session-sync'
import './styles.css'

initSentry()
applyTheme(useTheme.getState().choice)
window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => applyTheme(useTheme.getState().choice))
const appName = import.meta.env.VITE_APP_NAME ?? 'School OS'
document.title = appName === 'School OS' ? 'School OS - One Platform, Every School' : appName
initSessionSync()

// Public pages (sign-in, register) use the bootstrap client. The signed-in app swaps in a
// branch-scoped client below WorkspaceProvider.
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={bootstrapClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  </StrictMode>,
)
