import { Sun, Moon, Monitor } from 'lucide-react'
import { Button } from '@/public-site/components/ui/button'
import { useTheme, type Theme } from '@/public-site/lib/theme'

export function ThemeToggle() {
  const { theme, setTheme, resolvedTheme } = useTheme()

  const icons: Record<Theme, () => React.ReactNode> = {
    light: () => <Moon className="h-4 w-4" />,
    dark: () => <Sun className="h-4 w-4" />,
    system: () => <Monitor className="h-4 w-4" />,
  }

  return (
    <Button
      size="sm"
      variant="ghost"
      onClick={() => {
        const next: Theme = theme === 'light' ? 'dark' : theme === 'dark' ? 'system' : 'light'
        setTheme(next)
      }}
      title={`Switch theme (currently: ${theme})`}
      aria-label="Theme toggle"
    >
      {icons[theme]()}
      <span className="sr-only">{theme}</span>
    </Button>
  )
}
