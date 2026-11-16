import * as D from '@radix-ui/react-dropdown-menu'
import { cn } from '@/lib/utils'

export const Menu = D.Root
export const MenuTrigger = D.Trigger
export const MenuLabel = ({ className, ...p }: D.DropdownMenuLabelProps) => (
  <D.Label className={cn('px-2.5 py-1.5 text-xs font-medium uppercase tracking-wide text-ink-3', className)} {...p} />
)
export const MenuSeparator = () => <D.Separator className="my-1 h-px bg-line" />
export const MenuContent = ({ className, ...p }: D.DropdownMenuContentProps) => (
  <D.Portal>
    <D.Content sideOffset={8} align="end" className={cn('z-50 min-w-56 rounded-xl border border-line bg-surface p-1 shadow-lg', className)} {...p} />
  </D.Portal>
)
export const MenuItem = ({ className, ...p }: D.DropdownMenuItemProps) => (
  <D.Item className={cn('flex cursor-pointer items-center gap-2 rounded-lg px-2.5 py-2 text-sm text-ink outline-none data-[highlighted]:bg-surface-2 data-[disabled]:opacity-50', className)} {...p} />
)
export const MenuRadioGroup = D.RadioGroup
export const MenuRadioItem = ({ className, children, ...p }: D.DropdownMenuRadioItemProps) => (
  <D.RadioItem className={cn('flex cursor-pointer items-center justify-between gap-2 rounded-lg px-2.5 py-2 text-sm outline-none data-[highlighted]:bg-surface-2', className)} {...p}>
    <span>{children}</span>
    <D.ItemIndicator className="text-brand">✓</D.ItemIndicator>
  </D.RadioItem>
)

