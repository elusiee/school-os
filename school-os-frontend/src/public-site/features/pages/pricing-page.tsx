import { useEffect } from 'react'
import { Link } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { CheckCircle2 } from 'lucide-react'
import { Container } from '@/public-site/components/ui/container'
import { Button } from '@/public-site/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { applyMeta } from '@/public-site/app/meta'
import { config } from '@/public-site/lib/config'
import { listPublicPlans, type PublicPlan } from '@/public-site/lib/api/plans'

function money(plan: PublicPlan) {
  const amount = Number(plan.price ?? 0)
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency: plan.currency || 'NGN', maximumFractionDigits: 2 }).format(amount)
  } catch {
    return `${plan.currency || ''} ${amount.toLocaleString()}`.trim()
  }
}

function intervalLabel(plan: PublicPlan) {
  const i = (plan.billingInterval || '').toUpperCase()
  if (i === 'YEARLY' || i === 'ANNUAL') return 'per year'
  if (i === 'TERM') return 'per term'
  if (i === 'MONTHLY') return 'per month'
  return i ? `per ${i.toLowerCase()}` : ''
}

function arrangementLabel(plan: PublicPlan) {
  if (plan.billingArrangement === 'MONTHLY_INSTALMENTS') return 'Monthly instalments available'
  if (plan.billingArrangement === 'FULL_UPFRONT') return 'Full upfront payment'
  return null
}

function features(plan: PublicPlan) {
  const out: string[] = []
  if (plan.maxStudents != null) out.push(`Up to ${plan.maxStudents.toLocaleString()} students`)
  else out.push('Student capacity as configured for this plan')
  if (plan.maxUsers != null) out.push(`Up to ${plan.maxUsers.toLocaleString()} staff/user accounts`)
  if (plan.maxBranches != null) out.push(`Up to ${plan.maxBranches.toLocaleString()} branch${plan.maxBranches === 1 ? '' : 'es'}`)
  if (plan.storageLimitMb != null) out.push(`${plan.storageLimitMb.toLocaleString()} MB storage`)
  if (plan.supportLevel) out.push(`${plan.supportLevel.replace(/_/g, ' ')} support`)
  if (plan.trialEligible) out.push('Trial eligible')
  const a = arrangementLabel(plan)
  if (a) out.push(a)
  return out
}

function PlanCard({ plan }: { plan: PublicPlan }) {
  const registerUrl = `${config.schoolAppUrl}/register?planId=${encodeURIComponent(plan.id)}&planCode=${encodeURIComponent(plan.code)}`
  return (
    <Card className="flex h-full flex-col border-line">
      <CardHeader>
        <div className="flex items-start justify-between gap-3">
          <div>
            <CardTitle className="text-2xl">{plan.name}</CardTitle>
            <CardDescription className="mt-2">{plan.description || 'Plan details configured by School OS.'}</CardDescription>
          </div>
        </div>
        <div className="mt-4">
          <span className="text-3xl font-bold tracking-tight text-ink">{money(plan)}</span>
          <span className="ml-2 text-sm text-ink-3">{intervalLabel(plan)}</span>
        </div>
      </CardHeader>
      <CardContent className="flex flex-1 flex-col">
        <ul className="space-y-3 text-sm text-ink-2">
          {features(plan).map((f) => (
            <li key={f} className="flex items-start gap-2">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-brand" aria-hidden />
              <span>{f}</span>
            </li>
          ))}
        </ul>
        <div className="mt-8">
          <Button asChild className="w-full">
            <a href={registerUrl}>Choose {plan.name}</a>
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}

export function PricingPage() {
  useEffect(() => {
    applyMeta({
      title: 'Pricing | School OS',
      description: 'View available School OS plans and choose the plan that fits your school. Plans and limits are shown from the current School OS plan configuration.',
      canonical: `${config.siteUrl}/pricing`,
      og: { title: 'Pricing | School OS', description: 'Choose a School OS plan for your school.', type: 'website' },
    })
  }, [])

  const plansQuery = useQuery({ queryKey: ['public-plans'], queryFn: listPublicPlans, staleTime: 60_000 })

  return (
    <section className="py-12 lg:py-20">
      <Container>
        <div className="mx-auto max-w-3xl text-center">
          <p className="text-sm font-semibold uppercase tracking-[0.18em] text-brand">Pricing</p>
          <h1 className="mt-3 text-3xl font-bold tracking-tight text-ink sm:text-4xl lg:text-5xl">Plans built around how your school operates</h1>
          <p className="mt-4 text-lg text-ink-2">
            Choose an available School OS plan, then create your school account. Plan availability, pricing, and limits shown here come from the current School OS plan configuration.
          </p>
        </div>

        {plansQuery.isLoading ? (
          <div className="mt-12 grid gap-6 md:grid-cols-2 xl:grid-cols-3">
            {Array.from({ length: 3 }).map((_, i) => <div key={i} className="h-80 animate-pulse rounded-2xl border border-line bg-surface" />)}
          </div>
        ) : plansQuery.isError ? (
          <div className="mt-12 rounded-2xl border border-line bg-surface p-8 text-center">
            <h2 className="text-xl font-semibold text-ink">Plans are temporarily unavailable</h2>
            <p className="mt-2 text-sm text-ink-2">We couldn&apos;t load pricing right now. Please try again, or contact us for help.</p>
            <div className="mt-5 flex justify-center gap-3">
              <Button variant="secondary" onClick={() => void plansQuery.refetch()}>Try again</Button>
              <Button asChild><Link to="/contact">Contact us</Link></Button>
            </div>
          </div>
        ) : (plansQuery.data?.length ?? 0) === 0 ? (
          <div className="mt-12 rounded-2xl border border-line bg-surface p-8 text-center">
            <h2 className="text-xl font-semibold text-ink">No public plans are available right now</h2>
            <p className="mt-2 text-sm text-ink-2">Plans will appear here when they are made available. Contact us if you need help choosing the right setup for your school.</p>
            <div className="mt-5 flex justify-center gap-3">
              <Button asChild><Link to="/contact">Contact us</Link></Button>
              <Button asChild variant="secondary"><a href={`${config.schoolAppUrl}/register`}>Create a school account</a></Button>
            </div>
          </div>
        ) : (
          <div className="mt-12 grid gap-6 md:grid-cols-2 xl:grid-cols-3">
            {plansQuery.data!.map((plan) => <PlanCard key={plan.id} plan={plan} />)}
          </div>
        )}

        <div className="mx-auto mt-12 max-w-3xl rounded-2xl border border-line bg-surface-2 p-6 text-sm text-ink-2">
          <p className="font-medium text-ink">Before you subscribe</p>
          <p className="mt-2">The plan you choose here is carried into the School OS registration flow. Final plan availability and subscription terms are confirmed by School OS during signup and billing.</p>
        </div>
      </Container>
    </section>
  )
}
