import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { Button } from '@/public-site/components/ui/button'
import { Container } from '@/public-site/components/ui/container'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Badge } from '@/public-site/components/ui/badge'
import { Input, Textarea, Field } from '@/public-site/components/ui/primitives'
import { submitContact } from '@/public-site/lib/api/pages'
import { applyMeta } from '@/public-site/app/meta'
import { Mail, Phone, Building, GraduationCap, User, CheckCircle2 } from 'lucide-react'

const schema = z.object({
  name: z.string().min(2, 'Please enter your name.'),
  email: z.string().email('Please enter a valid email address.'),
  school: z.string().optional(),
  enquiryType: z.string().min(1, 'Please select an enquiry type.'),
  message: z.string().min(10, 'Please tell us more about your enquiry.'),
  phone: z.string().optional(),
  numberOfStudents: z.string().optional(),
  numberOfBranches: z.string().optional(),
  role: z.string().optional(),
  preferredContactMethod: z.string().optional(),
  recaptchaToken: z.string().min(1, 'reCAPTCHA verification is required.'),
})

type ContactForm = z.infer<typeof schema>

const enquiryTypes = [
  { value: 'general', label: 'General enquiry' },
  { value: 'demo', label: 'Book a demo' },
  { value: 'pricing', label: 'Pricing question' },
  { value: 'partnership', label: 'Partnership' },
  { value: 'support', label: 'Support' },
]

export function ContactPage({ defaultEnquiryType }: { defaultEnquiryType?: string }) {
  applyMeta({
    title: 'Contact School OS',
    description: 'Get in touch with the School OS team. We respond to every enquiry within one business day.',
  })

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
    reset,
  } = useForm<ContactForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      enquiryType: defaultEnquiryType ?? 'general',
      preferredContactMethod: 'email',
    },
  })

  const [status, setStatus] = useState<'idle' | 'submitting' | 'accepted' | 'error'>('idle')
  const [outboxId, setOutboxId] = useState<string | null>(null)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)

  const onSubmit = async (data: ContactForm) => {
    setStatus('submitting')
    setErrorMessage(null)
    try {
      const result = await submitContact({
        ...data,
        numberOfStudents: data.numberOfStudents ? Number(data.numberOfStudents) : undefined,
        numberOfBranches: data.numberOfBranches ? Number(data.numberOfBranches) : undefined,
      })
      setOutboxId((result as { outboxId?: string }).outboxId ?? null)
      setStatus('accepted')
      reset()
    } catch (err) {
      setStatus('error')
      setErrorMessage(
        err instanceof Error ? err.message : 'Unable to submit. Please try again later.'
      )
    }
  }

  return (
    <section className="py-12 lg:py-24">
      <Container>
        <div className="mx-auto max-w-3xl">
          <div className="grid gap-6 lg:grid-cols-2">
            <div className="space-y-6">
              <Card>
                <CardHeader>
                  <CardTitle>Get in touch</CardTitle>
                  <CardDescription>
                    Whether you&rsquo;re exploring School OS for your school or ready to discuss pricing, we&rsquo;d love to hear from you.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="flex items-start gap-3">
                    <Building className="h-5 w-5 text-brand flex-shrink-0 mt-0.5" />
                    <div>
                      <p className="font-medium text-ink">Admissions &amp; academics</p>
                      <p className="text-sm text-ink-3">Questions about features, plans, or implementation.</p>
                    </div>
                  </div>
                  <div className="flex items-start gap-3">
                    <Mail className="h-5 w-5 text-brand flex-shrink-0 mt-0.5" />
                    <div>
                      <p className="font-medium text-ink">Send an email</p>
                      <p className="text-sm text-ink-3">hello@schoolos.example</p>
                    </div>
                  </div>
                  <div className="flex items-start gap-3">
                    <Phone className="h-5 w-5 text-brand flex-shrink-0 mt-0.5" />
                    <div>
                      <p className="font-medium text-ink">Call us</p>
                      <p className="text-sm text-ink-3">+1 (555) 010-2030</p>
                    </div>
                  </div>
                </CardContent>
              </Card>
              <div className="space-y-2 text-sm text-ink-3">
                <p>
                  Sign in to the platform:{' '}
                  <a href="#" className="hover:text-brand underline underline-offset-4">
                    School OS Admin
                  </a>
                </p>
                <p>
                  Visit documentation:{' '}
                  <a href="#" className="hover:text-brand underline underline-offset-4">
                    Docs
                  </a>
                </p>
              </div>
            </div>

            <Card>
              <CardHeader>
                <CardTitle>Send a message</CardTitle>
                <CardDescription>We respond to every enquiry within one business day.</CardDescription>
              </CardHeader>
              <CardContent>
                {status === 'accepted' && (
                  <div className="rounded-lg border border-ok-soft bg-ok-soft p-4 mb-6">
                    <div className="flex items-start gap-3">
                      <CheckCircle2 className="h-5 w-5 text-ok flex-shrink-0 mt-0.5" />
                      <div>
                        <h3 className="font-semibold text-ink">Message received</h3>
                        <p className="text-sm text-ink-2">
                          Thank you! Your enquiry has been queued for delivery (reference:{' '}
                          <code className="font-mono">{outboxId ?? '—'}</code>{' '}
                          We&rsquo;ll be in touch shortly.
                        </p>
                      </div>
                    </div>
                  </div>
                )}
                {status === 'error' && (
                  <div className="rounded-lg border border-danger-soft bg-danger-soft p-4 mb-6">
                    <div className="flex items-start gap-3">
                      <div className="flex items-start gap-3">
                        <div className="h-5 w-5 text-danger flex-shrink-0 mt-0.5">!</div>
                        <div>
                          <h3 className="font-semibold text-ink">Could not send</h3>
                          <p className="text-sm text-ink-2">{errorMessage ?? 'Please try again later.'}</p>
                        </div>
                      </div>
                    </div>
                  </div>
                )}
                <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
                  <div className="grid gap-4 md:grid-cols-2">
                    <Field id="contact-name" label="Full name" required>
                      {({ id, 'aria-invalid': ariaInvalid, 'aria-describedby': ariaDescribedby, 'aria-required': ariaRequired }) => (
                        <>
                          <Input id={id} {...register('name')} aria-invalid={ariaInvalid} aria-describedby={ariaDescribedby} aria-required={ariaRequired} />
                          {errors.name && <p className="text-xs font-medium text-danger">{errors.name.message}</p>}
                        </>
                      )}
                    </Field>
                  <Field id="contact-email" label="Email" required>
                    {({ id, 'aria-invalid': ariaInvalid, 'aria-describedby': ariaDescribedby, 'aria-required': ariaRequired }) => (
                      <>
                        <Input id={id} type="email" {...register('email')} aria-invalid={ariaInvalid} aria-describedby={ariaDescribedby} aria-required={ariaRequired} />
                        {errors.email && <p className="text-xs font-medium text-danger">{errors.email.message}</p>}
                      </>
                    )}
                  </Field>
                  </div>
                  <Field id="contact-school" label="School / organization">
                    {({ id, 'aria-invalid': ariaInvalid, 'aria-describedby': ariaDescribedby }) => (
                      <Input id={id} {...register('school')} aria-invalid={ariaInvalid} aria-describedby={ariaDescribedby} />
                    )}
                  </Field>
                  <Field id="contact-enquiry-type" label="Enquiry type" required>
                    {({ id, 'aria-invalid': ariaInvalid, 'aria-describedby': ariaDescribedby, 'aria-required': ariaRequired }) => (
                      <>
                        <select id={id} {...register('enquiryType')} aria-invalid={ariaInvalid} aria-describedby={ariaDescribedby} aria-required={ariaRequired} className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-ink placeholder:text-ink-3 transition-colors hover:border-ink-3 aria-[invalid=true]:border-danger">
                          {enquiryTypes.map((t) => (
                            <option key={t.value} value={t.value}>
                              {t.label}
                            </option>
                          ))}
                        </select>
                        {errors.enquiryType && <p className="text-xs font-medium text-danger">{errors.enquiryType.message}</p>}
                      </>
                    )}
                  </Field>
                  <Field id="contact-message" label="Message" required>
                    {({ id, 'aria-invalid': ariaInvalid, 'aria-describedby': ariaDescribedby, 'aria-required': ariaRequired }) => (
                      <>
                        <Textarea id={id} rows={4} {...register('message')} aria-invalid={ariaInvalid} aria-describedby={ariaDescribedby} aria-required={ariaRequired} />
                        {errors.message && <p className="text-xs font-medium text-danger">{errors.message.message}</p>}
                      </>
                    )}
                  </Field>
                  <Button type="submit" disabled={isSubmitting} className="w-full">
                    {isSubmitting ? 'Sending…' : 'Send message'}
                  </Button>
                </form>
              </CardContent>
            </Card>
          </div>
        </div>
      </Container>
    </section>
  )
}
