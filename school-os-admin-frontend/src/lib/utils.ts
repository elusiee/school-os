import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

export function initials(firstName?: string, lastName?: string, fallback = 'AD'): string {
  const f = firstName?.trim().charAt(0) ?? ''
  const l = lastName?.trim().charAt(0) ?? ''
  return (f + l).toUpperCase() || fallback
}

