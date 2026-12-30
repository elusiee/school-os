import { useCallback } from 'react'
import { useQueryClient, type QueryClient, type QueryKey } from '@tanstack/react-query'
import { MoreHorizontal } from 'lucide-react'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { Menu, MenuContent, MenuItem, MenuSeparator, MenuTrigger } from '@/components/ui/dropdown'
import { cn } from '@/lib/utils'

/** Runs an action, then reports success or the server's own words. Returns whether it worked. */
export function useRun() {
  const toast = useToasts((s) => s.push)
  return useCallback(async (
    fn: () => Promise<unknown>,
    success?: string,
    onError?: (error: ReturnType<typeof normalizeError>) => void,
  ): Promise<boolean> => {
    try { await fn(); if (success) toast(success, 'ok'); return true }
    catch (e) {
      const error = normalizeError(e)
      onError?.(error)
      toast(error.message, 'danger')
      return false
    }
  }, [toast])
}

/** Refreshes every list that starts with the same key, for example every page of the users list. */
export function useRefresh() {
  const qc = useQueryClient()
  return useCallback((...keys: QueryKey[]) => Promise.all(keys.map((k) => qc.invalidateQueries({ queryKey: k.slice(0, 1) }))), [qc])
}
export const refreshAll = (qc: QueryClient, ...keys: QueryKey[]) => Promise.all(keys.map((k) => qc.invalidateQueries({ queryKey: k.slice(0, 1) })))

export interface RowAction { label: string; onSelect: () => void; danger?: boolean; hidden?: boolean; separatorBefore?: boolean }

/** The "..." menu at the end of a row. Hidden entirely when the person has no action to take. */
export function RowMenu({ actions, label }: { actions: RowAction[]; label: string }) {
  const shown = actions.filter((a) => !a.hidden)
  if (shown.length === 0) return null
  return (
    <Menu>
      <MenuTrigger aria-label={`Actions for ${label}`} onClick={(e) => e.stopPropagation()} className="rounded-lg p-1.5 text-ink-3 hover:bg-surface-2 hover:text-ink"><MoreHorizontal className="h-4 w-4" /></MenuTrigger>
      <MenuContent onClick={(e) => e.stopPropagation()}>
        {shown.map((a) => (
          <div key={a.label}>
            {a.separatorBefore && <MenuSeparator />}
            <MenuItem onSelect={a.onSelect} className={cn(a.danger && 'text-danger')}>{a.label}</MenuItem>
          </div>
        ))}
      </MenuContent>
    </Menu>
  )
}

export const generatePassword = (length = 14): string => {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%'
  const bytes = crypto.getRandomValues(new Uint32Array(length))
  return Array.from(bytes, (b) => chars[b % chars.length]).join('')
}
