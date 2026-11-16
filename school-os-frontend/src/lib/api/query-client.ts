import { QueryClient } from '@tanstack/react-query'
import { ApiError } from './errors'

const NO_RETRY = new Set(['unauthorized', 'forbidden', 'not_found', 'validation', 'conflict', 'cancelled'])

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        refetchOnWindowFocus: false, // no background request storms
        retry: (count, error) => !(error instanceof ApiError && NO_RETRY.has(error.kind)) && count < 2,
      },
      mutations: { retry: false },
    },
  })
}

/**
 * Used only for the few requests needed BEFORE a branch is chosen (the branch list).
 * It never holds branch-scoped data, and is cleared on sign-out and school change.
 */
export const bootstrapClient = createQueryClient()
