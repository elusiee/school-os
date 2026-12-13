import { useEffect, useRef, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { config } from '@/public-site/lib/config'
import { ChevronDown, School } from 'lucide-react'
import { Button } from '@/public-site/components/ui/button'
import { ThemeToggle } from './theme-toggle'

const navLink = (href: string, children: React.ReactNode, className?: string) => (
  <a href={href} className={`text-sm font-medium text-ink-2 hover:text-ink ${className ?? ''}`}>
    {children}
  </a>
)

function CareersMenu() {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    function onDocClick(e: MouseEvent) {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', onDocClick)
    return () => document.removeEventListener('mousedown', onDocClick)
  }, [])

  return (
    <div className="relative" ref={ref}>
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="inline-flex items-center gap-1 text-sm font-medium text-ink-2 hover:text-ink"
        aria-haspopup="menu"
        aria-expanded={open}
      >
        Careers
        <ChevronDown className="h-4 w-4" aria-hidden />
      </button>
      {open && (
        <div role="menu" className="absolute right-0 top-full z-50 mt-2 w-56 rounded-lg border border-line bg-surface p-1 shadow-lg">
          <a role="menuitem" href="/careers" className="block rounded-md px-3 py-2 text-sm text-ink-2 hover:bg-surface-2 hover:text-ink" onClick={() => setOpen(false)}>
            Careers home
          </a>
          <a role="menuitem" href="/careers/vacancies" className="block rounded-md px-3 py-2 text-sm text-ink-2 hover:bg-surface-2 hover:text-ink" onClick={() => setOpen(false)}>
            Browse vacancies
          </a>
          <a role="menuitem" href="/careers/login" className="block rounded-md px-3 py-2 text-sm text-ink-2 hover:bg-surface-2 hover:text-ink" onClick={() => setOpen(false)}>
            Candidate sign in
          </a>
          <a role="menuitem" href="/careers/register" className="block rounded-md px-3 py-2 text-sm text-ink-2 hover:bg-surface-2 hover:text-ink" onClick={() => setOpen(false)}>
            Create candidate account
          </a>
        </div>
      )}
    </div>
  )
}

export function Header() {
  return (
    <header className="flex h-14 shrink-0 items-center gap-3 border-b border-line bg-surface px-4">
      <div className="flex shrink-0 items-center gap-2">
        <Link to="/" className="flex items-center gap-2">
          <School className="h-7 w-7 text-brand" />
          <span className="font-semibold tracking-tight text-ink">School OS</span>
        </Link>
      </div>

      <nav className="flex items-center gap-6 text-sm font-medium hidden lg:flex">
        <Link to="/" className="text-brand">Home</Link>
        {navLink('/about', 'About')}
        {navLink('/solutions', 'Solutions')}
        {navLink('/pricing', 'Pricing')}
        {navLink('/insights', 'Insights')}
        <CareersMenu />
        <a href={config.schoolDocsUrl} target="_blank" rel="noopener noreferrer" className="text-ink-2 hover:text-ink">Documentation</a>
      </nav>

      <div className="flex items-center gap-2 ml-auto">
        <button className="lg:hidden rounded-lg p-2 text-ink-2 hover:bg-surface-2" aria-label="Open menu" />
        <ThemeToggle />
        <Button asChild variant="ghost" size="sm">
          <Link to="/contact">Contact</Link>
        </Button>
        <Button asChild variant="secondary" size="sm">
          <a href="/login">Login to school</a>
        </Button>
        <Button asChild variant="primary" size="sm" className="shadow-md">
          <a href="/register">Create School</a>
        </Button>
      </div>
    </header>
  )
}

export function Footer() {
  return (
    <footer className="border-t border-line bg-surface">
      <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-8 lg:flex-row lg:items-center justify-between gap-4">
          <div className="flex flex-col gap-4 lg:flex-row lg:items-center gap-8">
            <div className="flex items-center gap-2">
              <School className="h-6 w-6 text-brand" />
              <span className="text-sm font-medium text-ink">School OS</span>
            </div>
            <p className="text-sm text-ink-2 max-w-xs lg:max-w-none">
              The operating system for modern schools — admissions, academics, finance, and communication in one platform.
            </p>
          </div>
          <nav className="flex flex-wrap gap-6 text-sm text-ink-2">
            <Link to="/" className="hover:text-brand">Home</Link>
            {navLink('/about', 'About')}
            {navLink('/solutions', 'Solutions')}
            {navLink('/pricing', 'Pricing')}
            {navLink('/help-centre', 'Help Centre')}
            {navLink('/insights', 'Insights')}
            {navLink('/whats-new', "What's New")}
            {navLink('/security', 'Security')}
            {navLink('/our-story', 'Our Story')}
            {navLink('/privacy-policy', 'Privacy Policy')}
            {navLink('/terms-of-service', 'Terms of Service')}
            {navLink('/cookie-policy', 'Cookie Policy')}
            {navLink('/acceptable-use-policy', 'Acceptable Use Policy')}
            {navLink('/careers', 'Careers')}
            {navLink('/partners', 'Partners')}
            <a href={config.schoolDocsUrl} target="_blank" rel="noopener noreferrer" className="hover:text-brand">Documentation</a>
            <a href="/login" className="hover:text-brand">Login to school</a>
            <a href="/register" className="hover:text-brand">Create School</a>
            <a href="/careers" className="hover:text-brand">Careers</a>
            <a href="/careers/vacancies" className="hover:text-brand">Browse vacancies</a>
            <a href="/careers/login" className="hover:text-brand">Candidate sign in</a>
            <a href="/careers/register" className="hover:text-brand">Create candidate account</a>
          </nav>
        </div>
        <p className="mt-8 text-xs text-ink-3 text-center lg:text-left">
          &copy; {new Date().getFullYear()} Empuci. All rights reserved.
        </p>
      </div>
    </footer>
  )
}
