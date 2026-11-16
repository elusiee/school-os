import { useEffect, useState } from 'react'
/** Returns `value` only after it has stopped changing for `delay` ms. Keeps search boxes from firing on every keystroke. */
export function useDebounced<T>(value: T, delay = 350): T {
  const [v, setV] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setV(value), delay)
    return () => clearTimeout(t)
  }, [value, delay])
  return v
}
