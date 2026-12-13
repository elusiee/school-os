import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { DEFAULT_BRAND, type BrandConfig } from './brand'
import { WorkspacePreloaderSection } from './workspace-preloader-section'

function Harness() {
  const [draft, setDraft] = useState<BrandConfig>(() => structuredClone(DEFAULT_BRAND))
  const patch = (fn: (d: BrandConfig) => void) =>
    setDraft((cur) => {
      const next = structuredClone(cur)
      fn(next)
      return next
    })
  return (
    <WorkspacePreloaderSection
      draft={draft}
      schoolDisplayName="Sunrise Academy"
      errors={{}}
      onPatch={patch}
    />
  )
}

describe('WorkspacePreloaderSection', () => {
  it('switches between platform default, custom school pre-loader, and disabled', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    expect(screen.getByText('Using platform default')).toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: 'Customize' }))
    expect(screen.getByText('Custom school pre-loader')).toBeInTheDocument()
    const nameInput = screen.getByLabelText(/Pre-loader display name/i)
    expect(nameInput).toHaveValue('Sunrise Academy')

    await user.clear(nameInput)
    await user.type(nameInput, 'Sunrise Portal')
    expect(screen.getByText('Sunrise Portal')).toBeInTheDocument()

    await user.click(screen.getByRole('radio', { name: 'Off for school' }))
    expect(screen.getByText('Disabled for this school')).toBeInTheDocument()
  })
})
