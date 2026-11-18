import { useState } from 'react'
import { useQuery, useMutation } from '@tanstack/react-query'
import { QRCodeSVG } from 'qrcode.react'
import {
  ShieldCheck,
  ShieldOff,
  ShieldAlert,
  Smartphone,
  Key,
  Copy,
  Download,
  RefreshCw,
  Lock,
  CheckCircle2,
  AlertTriangle,
} from 'lucide-react'
import {
  getAdminTwoFactorStatus,
  setupAdminTwoFactor,
  confirmAdminTwoFactor,
  regenerateAdminRecoveryCodes,
  disableAdminTwoFactor,
  twoFactorAdminStatusKey,
  type TwoFactorSetup,
} from '@/lib/api/two-factor'
import { queryClient } from '@/lib/api/query-client'
import { Card, Badge, Field, Input, PasswordInput } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { useToasts } from '@/stores/toast'

function groupSecret(secret: string) {
  return secret.replace(/(.{4})/g, '$1 ').trim()
}

function downloadCodes(codes: string[]) {
  const content = [
    '==================================================',
    'Aula School OS - Platform Admin 2FA Recovery Codes',
    '==================================================',
    '',
    'Each recovery code can be used ONCE if you lose access to your authenticator app.',
    'Keep these codes strictly private and stored securely offline.',
    '',
    ...codes.map((c, i) => `${(i + 1).toString().padStart(2, '0')}. ${c}`),
    '',
    `Generated: ${new Date().toISOString()}`,
    '==================================================',
  ].join('\r\n')

  const blob = new Blob([content], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `aula-platform-admin-recovery-codes-${new Date().toISOString().slice(0, 10)}.txt`
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}

function RecoveryCodesPanel({
  codes,
  onDone,
}: {
  codes: string[]
  onDone: () => void
}) {
  const [acknowledged, setAcknowledged] = useState(false)
  const [copied, setCopied] = useState(false)
  const { push: toast } = useToasts()

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(codes.join('\n'))
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
      toast('Recovery codes copied to clipboard.', 'ok')
    } catch {
      toast('Failed to copy. Please select and copy codes manually.', 'danger')
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex items-start gap-2.5 rounded-lg border border-warn/30 bg-warn-soft p-3 text-xs text-warn">
        <AlertTriangle className="h-5 w-5 shrink-0 mt-0.5" />
        <div>
          <p className="font-semibold">Save your emergency recovery codes</p>
          <p className="mt-0.5">
            These codes are shown <strong>only once</strong>. If you lose your phone or authenticator app, each code
            can be used a single time to sign into the platform console.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-2 rounded-xl border border-line bg-surface-2 p-3 font-mono text-xs sm:grid-cols-2">
        {codes.map((code, index) => (
          <div
            key={code}
            className="flex items-center justify-between rounded-lg bg-surface px-2.5 py-1.5 font-medium tracking-wider text-ink shadow-2xs"
          >
            <span className="text-ink-3 text-[10px]">{index + 1}.</span>
            <span>{code}</span>
          </div>
        ))}
      </div>

      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" size="sm" onClick={handleCopy}>
          <Copy className="h-4 w-4 mr-1.5" />
          {copied ? 'Copied' : 'Copy All Codes'}
        </Button>
        <Button variant="secondary" size="sm" onClick={() => downloadCodes(codes)}>
          <Download className="h-4 w-4 mr-1.5" />
          Download Codes (.txt)
        </Button>
      </div>

      <label className="flex items-start gap-2 text-xs text-ink-2 select-none cursor-pointer pt-1">
        <input
          type="checkbox"
          className="mt-0.5 h-4 w-4 rounded accent-brand"
          checked={acknowledged}
          onChange={(e) => setAcknowledged(e.target.checked)}
        />
        <span>
          I have safely backed up these recovery codes in a secure location and understand they will not be shown again.
        </span>
      </label>

      <Button
        className="w-full"
        variant="primary"
        disabled={!acknowledged}
        onClick={onDone}
      >
        I Have Saved My Codes
      </Button>
    </div>
  )
}

export function TwoFactorSection() {
  const { push: toast } = useToasts()

  // Modals state
  const [setupModalOpen, setSetupModalOpen] = useState(false)
  const [setupData, setSetupData] = useState<TwoFactorSetup | null>(null)
  const [verificationCode, setVerificationCode] = useState('')
  const [setupError, setSetupError] = useState<string | null>(null)
  const [revealedCodes, setRevealedCodes] = useState<string[] | null>(null)

  // Regenerate codes modal
  const [regenModalOpen, setRegenModalOpen] = useState(false)
  const [regenCode, setRegenCode] = useState('')
  const [regenError, setRegenError] = useState<string | null>(null)

  // Disable modal
  const [disableModalOpen, setDisableModalOpen] = useState(false)
  const [disablePassword, setDisablePassword] = useState('')
  const [disableCode, setDisableCode] = useState('')
  const [disableError, setDisableError] = useState<string | null>(null)

  // Status query
  const statusQuery = useQuery({
    queryKey: twoFactorAdminStatusKey,
    queryFn: getAdminTwoFactorStatus,
  })

  const status = statusQuery.data

  // Setup mutation
  const setupMutation = useMutation({
    mutationFn: setupAdminTwoFactor,
    onSuccess: (data) => {
      setSetupData(data)
      setVerificationCode('')
      setSetupError(null)
      setRevealedCodes(null)
      setSetupModalOpen(true)
    },
    onError: (err: any) => {
      toast(err?.message ?? 'Failed to initiate 2FA setup.', 'danger')
    },
  })

  // Confirm mutation
  const confirmMutation = useMutation({
    mutationFn: confirmAdminTwoFactor,
    onSuccess: (data) => {
      setRevealedCodes(data.recoveryCodes ?? [])
      queryClient.invalidateQueries({ queryKey: twoFactorAdminStatusKey })
      toast('Two-factor authentication successfully enabled!', 'ok')
    },
    onError: (err: any) => {
      setSetupError(err?.message ?? 'Invalid verification code. Please check your authenticator app and try again.')
    },
  })

  // Regenerate recovery codes mutation
  const regenMutation = useMutation({
    mutationFn: regenerateAdminRecoveryCodes,
    onSuccess: (data) => {
      setRegenModalOpen(false)
      setRevealedCodes(data.recoveryCodes ?? [])
      setRegenCode('')
      setRegenError(null)
      queryClient.invalidateQueries({ queryKey: twoFactorAdminStatusKey })
      toast('Fresh recovery codes generated.', 'ok')
    },
    onError: (err: any) => {
      setRegenError(err?.message ?? 'Failed to regenerate codes. Ensure your verification code is valid.')
    },
  })

  // Disable mutation
  const disableMutation = useMutation({
    mutationFn: ({ password, code }: { password: string; code: string }) =>
      disableAdminTwoFactor(password, code),
    onSuccess: () => {
      setDisableModalOpen(false)
      setDisablePassword('')
      setDisableCode('')
      setDisableError(null)
      queryClient.invalidateQueries({ queryKey: twoFactorAdminStatusKey })
      toast('Two-factor authentication has been disabled.', 'neutral')
    },
    onError: (err: any) => {
      setDisableError(err?.message ?? 'Failed to disable 2FA. Verify your password and code.')
    },
  })

  const handleStartSetup = () => {
    setupMutation.mutate()
  }

  const handleConfirmSetup = (e: React.FormEvent) => {
    e.preventDefault()
    if (!verificationCode.trim()) {
      setSetupError('Please enter the 6-digit code.')
      return
    }
    setSetupError(null)
    confirmMutation.mutate(verificationCode.trim())
  }

  const handleRegenSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!regenCode.trim()) {
      setRegenError('Please enter your 6-digit TOTP code or an unused recovery code.')
      return
    }
    setRegenError(null)
    regenMutation.mutate(regenCode.trim())
  }

  const handleDisableSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!disablePassword || !disableCode.trim()) {
      setDisableError('Both account password and authentication code are required.')
      return
    }
    setDisableError(null)
    disableMutation.mutate({ password: disablePassword, code: disableCode.trim() })
  }

  return (
    <div className="space-y-6">
      <Card className="p-5 md:p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-start gap-3.5">
            <div
              className={`rounded-xl p-3 ${
                status?.enabled ? 'bg-ok-soft text-ok' : 'bg-surface-2 text-ink-3'
              }`}
            >
              {status?.enabled ? (
                <ShieldCheck className="h-6 w-6 text-ok" />
              ) : (
                <Smartphone className="h-6 w-6 text-ink-2" />
              )}
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h3 className="text-base font-semibold text-ink">
                  Google Authenticator (TOTP)
                </h3>
                <Badge tone={status?.enabled ? 'ok' : 'neutral'}>
                  {status?.enabled ? 'Enabled' : 'Disabled'}
                </Badge>
              </div>
              <p className="mt-1 text-sm text-ink-2">
                Protect your platform administrator account with a time-based one-time password (TOTP) generated by
                Google Authenticator or another compatible app.
              </p>
            </div>
          </div>

          <div className="shrink-0 flex items-center gap-2">
            {status?.enabled ? (
              <>
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => {
                    setRegenCode('')
                    setRegenError(null)
                    setRegenModalOpen(true)
                  }}
                >
                  <RefreshCw className="h-4 w-4 mr-1.5" />
                  Regenerate Codes
                </Button>
                <Button
                  variant="ghost"
                  size="sm"
                  className="text-danger hover:bg-danger-soft hover:text-danger"
                  onClick={() => {
                    setDisablePassword('')
                    setDisableCode('')
                    setDisableError(null)
                    setDisableModalOpen(true)
                  }}
                >
                  <ShieldOff className="h-4 w-4 mr-1.5" />
                  Disable
                </Button>
              </>
            ) : (
              <Button
                variant="primary"
                onClick={handleStartSetup}
                loading={setupMutation.isPending}
              >
                <ShieldCheck className="h-4 w-4 mr-1.5" />
                Set Up Two-Factor Auth
              </Button>
            )}
          </div>
        </div>

        {status?.enrollmentRequired && !status?.enabled && (
          <div className="mt-4 flex items-start gap-2.5 rounded-xl border border-warn/30 bg-warn-soft p-3.5 text-xs text-warn">
            <ShieldAlert className="h-5 w-5 shrink-0 mt-0.5" />
            <div>
              <p className="font-semibold text-sm">Mandatory 2FA Policy Rollout</p>
              <p className="mt-0.5">
                Two-factor authentication is required for all platform administrator accounts by system policy. Please
                enroll your authenticator app now to keep your account compliant.
              </p>
            </div>
          </div>
        )}

        {status?.enabled && (
          <div className="mt-5 grid grid-cols-1 gap-3 border-t border-line pt-4 sm:grid-cols-2 lg:grid-cols-3 text-xs">
            <div className="rounded-lg bg-surface-2 p-3">
              <span className="text-ink-3">Protection Status</span>
              <p className="font-medium text-ok flex items-center gap-1.5 mt-0.5">
                <CheckCircle2 className="h-4 w-4" /> Active & Enforced
              </p>
            </div>
            <div className="rounded-lg bg-surface-2 p-3">
              <span className="text-ink-3">Enrolled At</span>
              <p className="font-medium text-ink mt-0.5">
                {status.enabledAt
                  ? new Intl.DateTimeFormat(undefined, {
                      dateStyle: 'medium',
                      timeStyle: 'short',
                    }).format(new Date(status.enabledAt))
                  : 'Active'}
              </p>
            </div>
            <div className="rounded-lg bg-surface-2 p-3">
              <span className="text-ink-3">Remaining Recovery Codes</span>
              <p
                className={`font-medium mt-0.5 ${
                  (status.recoveryCodesRemaining ?? 0) <= 2
                    ? 'text-danger font-semibold'
                    : 'text-ink'
                }`}
              >
                {status.recoveryCodesRemaining ?? 0} codes left
                {(status.recoveryCodesRemaining ?? 0) <= 2 && (
                  <span className="ml-1 text-[11px] text-danger font-normal">
                    (low - regenerate recommended)
                  </span>
                )}
              </p>
            </div>
          </div>
        )}
      </Card>

      {/* Setup Modal */}
      <Modal
        open={setupModalOpen}
        onOpenChange={(open) => {
          if (!open && revealedCodes) {
            setRevealedCodes(null)
          }
          setSetupModalOpen(open)
        }}
        title={revealedCodes ? 'Save Emergency Recovery Codes' : 'Configure Google Authenticator'}
        description={
          revealedCodes
            ? 'Your 2FA is active. Save these codes in case you lose access to your authenticator.'
            : 'Scan the QR code or manually enter the key into Google Authenticator or your preferred 2FA app.'
        }
      >
        {revealedCodes ? (
          <RecoveryCodesPanel
            codes={revealedCodes}
            onDone={() => {
              setRevealedCodes(null)
              setSetupModalOpen(false)
            }}
          />
        ) : (
          <div className="space-y-5">
            {setupError && (
              <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
                {setupError}
              </div>
            )}

            {setupData && (
              <>
                <div className="flex flex-col items-center justify-center p-3 rounded-2xl border border-line bg-surface-2">
                  <div className="bg-white p-3 rounded-xl shadow-xs">
                    <QRCodeSVG
                      value={setupData.otpauthUri ?? ''}
                      size={180}
                      level="M"
                      includeMargin={false}
                    />
                  </div>
                  <p className="mt-2 text-[11px] text-ink-3 text-center">
                    Issuer: <strong className="text-ink">{setupData.issuer}</strong> ({setupData.account})
                  </p>
                </div>

                <div className="rounded-xl border border-line bg-surface p-3 space-y-1.5">
                  <span className="text-xs font-medium text-ink-3">Can't scan the QR code? Enter this key manually:</span>
                  <div className="flex items-center justify-between gap-2 rounded-lg bg-surface-2 px-3 py-2 font-mono text-xs font-semibold text-ink">
                    <span className="tracking-wider break-all">{groupSecret(setupData.secret ?? '')}</span>
                    <button
                      type="button"
                      onClick={() => {
                        if (setupData.secret) {
                          navigator.clipboard.writeText(setupData.secret)
                          toast('Secret key copied to clipboard.', 'ok')
                        }
                      }}
                      className="text-brand hover:underline shrink-0 text-xs font-sans"
                    >
                      Copy
                    </button>
                  </div>
                </div>

                <form onSubmit={handleConfirmSetup} className="space-y-4 pt-1">
                  <Field
                    id="confirm-totp"
                    label="Enter the 6-digit code from Google Authenticator"
                    required
                    hint="Enter the code shown on your phone to complete setup"
                  >
                    {(a) => (
                      <Input
                        {...a}
                        autoFocus
                        autoComplete="one-time-code"
                        placeholder="123456"
                        maxLength={8}
                        className="font-mono text-center text-lg tracking-widest"
                        value={verificationCode}
                        onChange={(e) => setVerificationCode(e.target.value)}
                      />
                    )}
                  </Field>

                  <div className="flex justify-end gap-2 pt-2">
                    <Button variant="secondary" onClick={() => setSetupModalOpen(false)}>
                      Cancel
                    </Button>
                    <Button type="submit" variant="primary" loading={confirmMutation.isPending}>
                      Verify & Activate 2FA
                    </Button>
                  </div>
                </form>
              </>
            )}
          </div>
        )}
      </Modal>

      {/* Standalone Recovery Codes Reveal (e.g. after regeneration) */}
      <Modal
        open={!!revealedCodes && !setupModalOpen}
        onOpenChange={(open) => !open && setRevealedCodes(null)}
        title="Your New Emergency Recovery Codes"
        description="Every previously issued code is now invalid. Save these 10 new codes safely."
      >
        {revealedCodes && (
          <RecoveryCodesPanel
            codes={revealedCodes}
            onDone={() => setRevealedCodes(null)}
          />
        )}
      </Modal>

      {/* Regenerate Codes Modal */}
      <Modal
        open={regenModalOpen}
        onOpenChange={setRegenModalOpen}
        title="Regenerate Recovery Codes"
        description="This will immediately invalidate all previously issued recovery codes and issue 10 new single-use codes."
      >
        <form onSubmit={handleRegenSubmit} className="space-y-4">
          {regenError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {regenError}
            </div>
          )}

          <Field
            id="regen-totp"
            label="Current Authentication Code"
            required
            hint="Enter your 6-digit Google Authenticator code or an unused recovery code to authorize"
          >
            {(a) => (
              <Input
                {...a}
                autoFocus
                placeholder="123456"
                className="font-mono text-center text-lg tracking-widest"
                value={regenCode}
                onChange={(e) => setRegenCode(e.target.value)}
              />
            )}
          </Field>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setRegenModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" loading={regenMutation.isPending}>
              Generate 10 Fresh Codes
            </Button>
          </div>
        </form>
      </Modal>

      {/* Disable 2FA Modal */}
      <Modal
        open={disableModalOpen}
        onOpenChange={setDisableModalOpen}
        title="Disable Two-Factor Authentication"
        description="Removing 2FA reduces account security. You will only need your email and password to log in."
      >
        <form onSubmit={handleDisableSubmit} className="space-y-4">
          {disableError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {disableError}
            </div>
          )}

          <Field id="disable-pass" label="Admin Account Password" required>
            {(a) => (
              <PasswordInput
                {...a}
                autoComplete="current-password"
                placeholder="••••••••••••"
                value={disablePassword}
                onChange={(e) => setDisablePassword(e.target.value)}
              />
            )}
          </Field>

          <Field
            id="disable-code"
            label="Current Verification Code"
            required
            hint="Enter the 6-digit TOTP code or an unused recovery code"
          >
            {(a) => (
              <Input
                {...a}
                placeholder="123456"
                className="font-mono text-center tracking-widest"
                value={disableCode}
                onChange={(e) => setDisableCode(e.target.value)}
              />
            )}
          </Field>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setDisableModalOpen(false)}>
              Cancel
            </Button>
            <Button
              type="submit"
              variant="danger"
              loading={disableMutation.isPending}
            >
              Turn Off 2FA
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  )
}
