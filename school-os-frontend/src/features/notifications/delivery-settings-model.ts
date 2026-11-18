/** Setting names that look like passwords or keys are shown hidden, whatever the group. */
export const isSecretKey = (key: string): boolean => /pass(word|phrase)?|secret|token|api[-_ .]?key|credential|private/i.test(key)

export interface NewSetting { id: number; key: string; value: string }

export interface Changes { configurations: Record<string, string>; error?: string }

export interface FieldDef {
  key: string
  label: string
  hint?: string
  placeholder?: string
  type?: 'text' | 'number' | 'password' | 'select'
  options?: { value: string; label: string }[]
  defaultValue?: string
  required?: boolean
}

export const EMAIL_FIELDS: FieldDef[] = [
  { key: 'SMTP_HOST', label: 'SMTP Host', placeholder: 'e.g. smtp.gmail.com or smtp.mailgun.org', required: true, hint: 'The hostname of your mail server.' },
  { key: 'SMTP_PORT', label: 'Port', placeholder: '587', defaultValue: '587', type: 'number', required: true, hint: 'Port 587 (STARTTLS) or 465 (SSL).' },
  {
    key: 'SMTP_ENCRYPTION_STRATEGY',
    label: 'Encryption',
    type: 'select',
    defaultValue: 'STARTTLS',
    options: [
      { value: 'STARTTLS', label: 'STARTTLS (Port 587 - Recommended)' },
      { value: 'SSL', label: 'SSL / TLS (Port 465)' },
      { value: 'NONE', label: 'Plain text / None (Port 25)' },
    ],
    hint: 'Security protocol used to connect to your SMTP server.',
  },
  { key: 'SMTP_USERNAME', label: 'Username / Email', placeholder: 'e.g. notifications@school.edu', required: true },
  { key: 'SMTP_PASSWORD', label: 'Password / API Token', type: 'password', required: true, hint: 'SMTP password or service API key.' },
  { key: 'SMTP_FROM_ADDRESS', label: 'Sender Email (From)', placeholder: 'e.g. notifications@school.edu', required: true, hint: 'The email address parents and staff will see as sender.' },
  { key: 'SMTP_REPLY_TO_ADDRESS', label: 'Reply-To Email', placeholder: 'e.g. info@school.edu', hint: 'Optional. Where replies should be directed.' },
]

export const SMS_PROVIDERS = [
  { value: 'TWILIO', label: 'Twilio' },
  { value: 'TERMII', label: 'Termii (Nigeria & West Africa)' },
  { value: 'SENDCHAMP', label: 'Sendchamp (Nigeria & Africa)' },
  { value: 'AFRICAS_TALKING', label: "Africa's Talking" },
]

export const PROVIDER_FIELDS: Record<string, FieldDef[]> = {
  TWILIO: [
    { key: 'TWILIO_BASE_URL', label: 'Twilio Base URL', defaultValue: 'https://api.twilio.com/2010-04-01', hint: 'Default: https://api.twilio.com/2010-04-01' },
    { key: 'TWILIO_ACCOUNT_SID', label: 'Account SID', placeholder: 'ACxxxxxxxxxxxxxxxxxxxxxxxxxxxx', required: true },
    { key: 'TWILIO_AUTH_TOKEN', label: 'Auth Token', type: 'password', required: true },
    { key: 'TWILIO_SMS_SENDER_ID', label: 'SMS Sender ID / Phone Number', placeholder: 'e.g. +1234567890 or SchoolName', hint: 'Twilio phone number or registered alphanumeric Sender ID.' },
    { key: 'TWILIO_WHATSAPP_SENDER_ID', label: 'WhatsApp Sender ID', placeholder: 'e.g. whatsapp:+14155238886', hint: 'Your approved Twilio WhatsApp Sender Number.' },
  ],
  TERMII: [
    { key: 'TERMII_BASE_URL', label: 'Termii Base URL', defaultValue: 'https://api.ng.termii.com', hint: 'Default: https://api.ng.termii.com' },
    { key: 'TERMII_API_KEY', label: 'Termii API Key', type: 'password', required: true },
    { key: 'TERMII_SENDER_ID', label: 'Approved Sender ID', placeholder: 'e.g. SchoolName', required: true, hint: 'Your registered Sender ID approved on Termii dashboard.' },
  ],
  SENDCHAMP: [
    { key: 'SENDCHAMP_BASE_URL', label: 'Sendchamp Base URL', defaultValue: 'https://api.sendchamp.com/v1', hint: 'Default: https://api.sendchamp.com/v1' },
    { key: 'SENDCHAMP_API_KEY', label: 'Sendchamp API Key', type: 'password', required: true },
    { key: 'SENDCHAMP_SENDER_ID', label: 'Sendchamp Sender ID', placeholder: 'e.g. SchoolName', required: true, hint: 'Your approved Sender ID or phone number on Sendchamp.' },
  ],
  AFRICAS_TALKING: [
    { key: 'AT_BASE_URL', label: "Africa's Talking Base URL", defaultValue: 'https://api.africastalking.com/version1', hint: "Default: https://api.africastalking.com/version1" },
    { key: 'AT_USERNAME', label: 'Username', placeholder: 'e.g. sandbox or your username', required: true },
    { key: 'AT_API_KEY', label: 'API Key', type: 'password', required: true },
    { key: 'AT_SMS_SENDER_ID', label: 'Sender ID / Short Code', placeholder: 'e.g. SchoolName or Short Code', hint: 'Optional for sandbox; required for live production messaging.' },
  ],
}

/**
 * Only what the person changed or added is sent. The saved values are never sent back as they were, so a hidden
 * or masked value such as a password cannot be overwritten by accident.
 */
export function buildChanges(existing: Record<string, string>, edits: Record<string, string>, added: NewSetting[]): Changes {
  const configurations: Record<string, string> = {}
  for (const [k, v] of Object.entries(edits)) {
    if (k in existing) {
      if (v !== existing[k]) configurations[k] = v
    } else if (v.trim() !== '') {
      configurations[k] = v
    }
  }
  const seen = new Set<string>()
  for (const a of added) {
    const key = a.key.trim()
    if (key === '' && a.value === '') continue
    if (key === '') return { configurations: {}, error: 'Give every new setting a name.' }
    if (key in existing || key in configurations || seen.has(key)) return { configurations: {}, error: `"${key}" is already listed.` }
    seen.add(key)
    configurations[key] = a.value
  }
  return { configurations }
}
