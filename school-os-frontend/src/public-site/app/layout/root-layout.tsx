import { Outlet } from '@tanstack/react-router'
import { ThemeProvider } from '@/public-site/lib/theme'
import { Header, Footer } from '@/public-site/components/layout/header'
import '@/public-site/styles.css'

export function RootLayout() {
  return (
    <ThemeProvider>
      <div className="public-site min-h-screen flex flex-col bg-bg text-ink">
        <Header />
        <main className="flex-grow">
          <Outlet />
        </main>
        <Footer />
      </div>
    </ThemeProvider>
  )
}
