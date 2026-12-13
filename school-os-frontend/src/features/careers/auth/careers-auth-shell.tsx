import type { PropsWithChildren, ReactNode } from 'react'
import { Link } from '@tanstack/react-router'
import { ShieldCheck } from 'lucide-react'

export function CareersAuthShell({ title, subtitle, children, footer }: PropsWithChildren<{ title: string; subtitle?: string; footer?: ReactNode }>) {
  return (
    <div className="grid min-h-full lg:grid-cols-[1.05fr_1fr]">
      <aside className="relative hidden overflow-hidden bg-[#0b3d3a] p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div className="absolute -right-24 -top-24 h-96 w-96 rounded-full bg-teal-400/20 blur-3xl" aria-hidden />
        <div className="absolute -bottom-32 -left-20 h-96 w-96 rounded-full bg-emerald-300/10 blur-3xl" aria-hidden />
        <div className="relative flex flex-col items-start gap-2">
          <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="h-16 w-auto" />
          <span className="text-xs font-medium uppercase tracking-[0.18em] text-teal-100/80">One Platform, Every School</span>
        </div>
        <div className="relative max-w-md">
          <p className="text-sm font-medium uppercase tracking-widest text-teal-200">Careers</p>
          <h2 className="mt-3 text-4xl font-semibold leading-tight tracking-tight">Find your next role in a school community.</h2>
          <p className="mt-4 text-teal-50/80">Create one Careers account to apply to schools using School OS and track your applications in one place.</p>
        </div>
        <p className="relative flex items-center gap-2 text-sm text-teal-100/80"><ShieldCheck className="h-4 w-4" aria-hidden /> Your Careers account is separate from school staff sign-in.</p>
      </aside>
      <main className="flex items-center justify-center p-6 sm:p-10 bg-surface">
        <div className="w-full max-w-sm">
          <div className="mb-6 lg:hidden">
            <img src="/brand/school-os-logo-primary.svg" alt="School OS" width={400} height={280} className="h-12 w-auto dark:hidden" />
            <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="hidden h-12 w-auto dark:block" />
          </div>
          <p className="text-sm font-medium uppercase tracking-widest text-brand">School OS Careers</p>
          <h1 className="mt-2 text-2xl font-semibold tracking-tight text-ink">{title}</h1>
          {subtitle ? <p className="mt-1.5 text-sm text-ink-2">{subtitle}</p> : null}
          <div className="mt-8">{children}</div>
          {footer ? <div className="mt-6 text-sm text-ink-2">{footer}</div> : null}
          <div className="mt-10 text-xs text-ink-3">
            <Link to="/careers" className="hover:text-ink-2">Careers home</Link>
            <span className="mx-2">·</span>
            <Link to="/login" className="hover:text-ink-2">School sign in</Link>
          </div>
        </div>
      </main>
    </div>
  )
}
