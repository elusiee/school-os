import { apiRequest } from './mutator'

export interface SchoolPaymentSettings {
  organizationId?: string
  manualPaymentEnabled: boolean
  bankName: string | null
  accountName: string | null
  accountNumber: string | null
  paymentInstructions: string | null
  bankDetails: string | null
  paymentProvider: string
  paystackSecretConfigured: boolean
  paystackPublicKey: string | null
}

export interface SchoolCurrency {
  currency: string
  symbol: string
  locale: string
}

export interface PaymentInstructions {
  manualPaymentEnabled: boolean
  bankName: string | null
  accountName: string | null
  accountNumber: string | null
  paymentInstructions: string | null
  bankDetails: string | null
  onlineCheckoutEnabled: boolean
}

export type PaymentSettingsInput = Pick<
  SchoolPaymentSettings,
  'manualPaymentEnabled' | 'bankName' | 'accountName' | 'accountNumber' |
  'paymentInstructions' | 'bankDetails' | 'paymentProvider' | 'paystackPublicKey'
> & { paystackSecretKey?: string }

export const getSchoolPaymentSettings = () =>
  apiRequest<SchoolPaymentSettings>({ url: '/finance/payment-settings', method: 'GET' })

export const saveSchoolPaymentSettings = (data: PaymentSettingsInput) =>
  apiRequest<SchoolPaymentSettings>({ url: '/finance/payment-settings', method: 'PUT', data })

export const getSchoolCurrency = () =>
  apiRequest<SchoolCurrency>({ url: '/finance/school-currency', method: 'GET' })

export const saveSchoolCurrency = (currency: string) =>
  apiRequest<SchoolCurrency>({ url: '/finance/school-currency', method: 'PUT', data: { currency } })

export const getPaymentInstructions = () =>
  apiRequest<PaymentInstructions>({ url: '/finance/payment-instructions', method: 'GET' })

export const submitManualPayment = (form: FormData) =>
  apiRequest<void>({ url: '/finance/manual-payments', method: 'POST', data: form })
