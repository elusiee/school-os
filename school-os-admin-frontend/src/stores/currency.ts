import { create } from 'zustand'

export interface CurrencyConfig {
  code: string
  symbol: string
  label: string
  locale: string
}

export const SUPPORTED_CURRENCIES: CurrencyConfig[] = [
  { code: 'NGN', symbol: '₦', label: 'Nigerian Naira (₦)', locale: 'en-NG' },
  { code: 'USD', symbol: '$', label: 'US Dollar ($)', locale: 'en-US' },
  { code: 'GBP', symbol: '£', label: 'British Pound (£)', locale: 'en-GB' },
  { code: 'EUR', symbol: '€', label: 'Euro (€)', locale: 'de-DE' },
  { code: 'KES', symbol: 'KSh', label: 'Kenyan Shilling (KSh)', locale: 'en-KE' },
  { code: 'GHS', symbol: 'GH₵', label: 'Ghanaian Cedi (GH₵)', locale: 'en-GH' },
  { code: 'ZAR', symbol: 'R', label: 'South African Rand (R)', locale: 'en-ZA' },
  { code: 'CAD', symbol: 'CA$', label: 'Canadian Dollar (CA$)', locale: 'en-CA' },
]

interface CurrencyState {
  currency: string
  setCurrency: (code: string) => void
  format: (amount?: number | null, overrideCurrency?: string) => string
  symbol: string
}

const STORAGE_KEY = 'aula:admin:currency'

export const useCurrency = create<CurrencyState>((set, get) => {
  const initial = (() => {
    try {
      return localStorage.getItem(STORAGE_KEY) || 'NGN'
    } catch {
      return 'NGN'
    }
  })()

  const getSymbol = (code: string) =>
    SUPPORTED_CURRENCIES.find((c) => c.code === code)?.symbol ?? code

  return {
    currency: initial,
    symbol: getSymbol(initial),
    setCurrency: (code: string) => {
      try {
        localStorage.setItem(STORAGE_KEY, code)
      } catch {
        /* ignore */
      }
      set({ currency: code, symbol: getSymbol(code) })
    },
    format: (amount, overrideCurrency) => {
      const activeCode = overrideCurrency || get().currency
      const cfg = SUPPORTED_CURRENCIES.find((c) => c.code === activeCode) || {
        code: activeCode,
        locale: 'en-US',
      }
      return new Intl.NumberFormat(cfg.locale, {
        style: 'currency',
        currency: activeCode,
        maximumFractionDigits: 2,
      }).format(amount ?? 0)
    },
  }
})
