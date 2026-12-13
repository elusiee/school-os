import React from 'react'
import ReactDOM from 'react-dom/client'
import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from '@tanstack/react-router'
import { queryClient } from '@/lib/api/query-client'
import { router } from '@/app/router'
import { AdminPlatformThemeProvider } from '@/app/admin-platform-theme-provider'
import { initSentry } from '@/lib/sentry'
import './styles.css'

initSentry()

const rootEl = document.getElementById('root')
if (!rootEl) throw new Error('Root element not found')

ReactDOM.createRoot(rootEl).render(
  <React.StrictMode>
    <QueryClientProvider client={queryClient}>
      <AdminPlatformThemeProvider>
        <RouterProvider router={router} />
      </AdminPlatformThemeProvider>
    </QueryClientProvider>
  </React.StrictMode>
)

