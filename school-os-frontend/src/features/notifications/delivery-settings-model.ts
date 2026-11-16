/** Setting names that look like passwords or keys are shown hidden, whatever the group. */
export const isSecretKey = (key: string): boolean => /pass(word|phrase)?|secret|token|api[-_ .]?key|credential|private/i.test(key)

export interface NewSetting { id: number; key: string; value: string }

export interface Changes { configurations: Record<string, string>; error?: string }

/**
 * Only what the person changed or added is sent. The saved values are never sent back as they were, so a hidden
 * or masked value such as a password cannot be overwritten by accident.
 */
export function buildChanges(existing: Record<string, string>, edits: Record<string, string>, added: NewSetting[]): Changes {
  const configurations: Record<string, string> = {}
  for (const [k, v] of Object.entries(edits)) if (k in existing && v !== existing[k]) configurations[k] = v
  const seen = new Set<string>()
  for (const a of added) {
    const key = a.key.trim()
    if (key === '' && a.value === '') continue
    if (key === '') return { configurations: {}, error: 'Give every new setting a name.' }
    if (key in existing || seen.has(key)) return { configurations: {}, error: `"${key}" is already listed.` }
    seen.add(key)
    configurations[key] = a.value
  }
  return { configurations }
}
