import { Switch } from '@/components/ui/controls'

/** A "Show archived" switch with visible text. (The bare Switch only carries an aria-label.) */
export function ArchivedToggle({ checked, onChange, id = 'show-archived' }: { checked: boolean; onChange: (v: boolean) => void; id?: string }) {
  return (
    <div className="flex items-center gap-2">
      <Switch id={id} checked={checked} onCheckedChange={onChange} label="Show archived" />
      <label htmlFor={id} className="cursor-pointer text-sm text-ink-2">Show archived</label>
    </div>
  )
}
