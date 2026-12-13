import { Link } from '@tanstack/react-router'
import { Button } from '@/public-site/components/ui/button'
import { Container } from '@/public-site/components/ui/container'

export function SystemStatusPage() {
  return (
    <section className="py-12 lg:py-24">
      <Container>
        <div className="mx-auto max-w-3xl text-center mb-12">
          <h1 className="text-3xl lg:text-5xl font-bold tracking-tight mb-4">System Status</h1>
          <p className="text-lg text-muted-foreground">
            Current status of School OS services.
          </p>
        </div>

        <div className="rounded-lg border border-border bg-muted/50 p-8 text-center">
          <h3 className="font-semibold mb-2">Status page not yet available</h3>
          <p className="text-sm text-muted-foreground mb-6">
            A status page requires a live or maintained data source. This page will be published once the owner supplies one.
          </p>
          <Button asChild variant="ghost">
            <a href="/contact">Contact us</a>
          </Button>
        </div>
      </Container>
    </section>
  )
}
