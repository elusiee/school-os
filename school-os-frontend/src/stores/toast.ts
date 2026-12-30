import { create } from 'zustand'

export interface Toast { id: number; tone: 'ok' | 'danger' | 'neutral'; message: string }
interface ToastState {
  toasts: Toast[]
  push: (message: string, tone?: Toast['tone']) => void
  dismiss: (id: number) => void
}
let next = 1
export const useToasts = create<ToastState>((set, get) => ({
  toasts: [],
  push(message, tone = 'neutral') {
    const id = next++
    set((s) => ({ toasts: [...s.toasts, { id, tone, message }] }))
    setTimeout(() => get().dismiss(id), tone === 'danger' ? 10_000 : 5_000)
  },
  dismiss: (id) => set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) })),
}))
