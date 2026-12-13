import { useEffect } from 'react'
import { config } from '@/public-site/lib/config'

export function DocumentationPage() {
  useEffect(() => {
    window.location.href = config.schoolDocsUrl
  }, [])

  return null
}
