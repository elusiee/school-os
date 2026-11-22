import { create } from 'zustand'
import type { PlatformThemeResponse } from '@/lib/api/generated/model'

interface PlatformThemePreviewState {
  /** Draft platform theme applied to the root element while the editor is open. */
  preview: PlatformThemeResponse | null
  setPreview: (theme: PlatformThemeResponse | null) => void
}

export const usePlatformThemePreview = create<PlatformThemePreviewState>((set) => ({
  preview: null,
  setPreview: (preview) => set({ preview }),
}))
