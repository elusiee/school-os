// Generates src/lib/permissions/codes.ts from the backend migration that defines the permission catalogue.
// Run: npm run generate:permissions   (reads reference/V22__dynamic_rbac.sql)
import { existsSync, readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { pathToFileURL } from 'node:url'

// Codes used by backend controllers whose migration is not in reference/ yet. Remove an entry once its V*.sql is copied in.
// The file is optional: when every migration is present there is nothing extra to declare.
function splitSqlStatements(sql) {
  const statements = []
  let start = 0
  let inString = false
  let lineComment = false
  let blockComment = false

  for (let i = 0; i < sql.length; i++) {
    const char = sql[i]
    const next = sql[i + 1]

    if (lineComment) {
      if (char === '\n') lineComment = false
      continue
    }
    if (blockComment) {
      if (char === '*' && next === '/') {
        blockComment = false
        i++
      }
      continue
    }
    if (inString) {
      if (char === "'" && next === "'") {
        i++
      } else if (char === "'") {
        inString = false
      }
      continue
    }
    if (char === '-' && next === '-') {
      lineComment = true
      i++
    } else if (char === '/' && next === '*') {
      blockComment = true
      i++
    } else if (char === "'") {
      inString = true
    } else if (char === ';') {
      statements.push(sql.slice(start, i))
      start = i + 1
    }
  }

  if (start < sql.length) statements.push(sql.slice(start))
  return statements
}

function readSqlString(field) {
  const value = field.trim()
  if (!value.startsWith("'")) return null
  let result = ''
  for (let i = 1; i < value.length; i++) {
    if (value[i] !== "'") {
      result += value[i]
    } else if (value[i + 1] === "'") {
      result += "'"
      i++
    } else {
      return result
    }
  }
  return null
}

function parseTupleFields(tuple) {
  const fields = []
  let start = 0
  let inString = false
  for (let i = 0; i < tuple.length; i++) {
    if (inString) {
      if (tuple[i] === "'" && tuple[i + 1] === "'") i++
      else if (tuple[i] === "'") inString = false
    } else if (tuple[i] === "'") {
      inString = true
    } else if (tuple[i] === ',') {
      fields.push(tuple.slice(start, i))
      start = i + 1
    }
  }
  fields.push(tuple.slice(start))
  return fields
}

function parseValuesTuples(values) {
  const tuples = []
  let depth = 0
  let inString = false
  let start = -1
  for (let i = 0; i < values.length; i++) {
    if (inString) {
      if (values[i] === "'" && values[i + 1] === "'") i++
      else if (values[i] === "'") inString = false
    } else if (values[i] === "'") {
      inString = true
    } else if (values[i] === '(') {
      if (depth === 0) start = i + 1
      depth++
    } else if (values[i] === ')') {
      depth--
      if (depth === 0 && start >= 0) tuples.push(values.slice(start, i))
    }
  }
  return tuples
}

/** Extract permission rows without treating quoted semicolons or multiline VALUES as boundaries. */
export function parsePermissionRows(sql) {
  const rows = []
  for (const statement of splitSqlStatements(sql)) {
    let remaining = statement
    while (true) {
      remaining = remaining.trimStart()
      if (remaining.startsWith('--')) {
        const newline = remaining.indexOf('\n')
        if (newline < 0) { remaining = ''; break }
        remaining = remaining.slice(newline + 1)
      } else if (remaining.startsWith('/*')) {
        const close = remaining.indexOf('*/', 2)
        if (close < 0) { remaining = ''; break }
        remaining = remaining.slice(close + 2)
      } else {
        break
      }
    }
    if (!/^INSERT\s+INTO\s+(?:public\.)?permissions\b/i.test(remaining)) continue
    const values = statement.match(/\bVALUES\b([\s\S]*)/i)?.[1]
    if (!values) continue
    for (const tuple of parseValuesTuples(values)) {
      const fields = parseTupleFields(tuple)
      const code = readSqlString(fields[0] ?? '')
      const name = readSqlString(fields[1] ?? '')
      const module = readSqlString(fields[3] ?? '')
      if (code && /^[A-Z][A-Z0-9_]*$/.test(code) && name && module && /^[A-Z][A-Z0-9_]*$/.test(module)) {
        rows.push({ code, name, module })
      }
    }
  }
  return rows
}

function generatePermissions() {
  // V22 defines the catalogue. Later migrations add codes with the same INSERT shape, so every V*.sql in reference/ is read in version order.
  const files = readdirSync('reference').filter((f) => /^V\d+__.*\.sql$/.test(f)).sort((a, b) => parseInt(a.slice(1)) - parseInt(b.slice(1)))
  const sql = files.map((f) => readFileSync(`reference/${f}`, 'utf8')).join('\n')
  const extraPath = 'reference/extra-permissions.json'
  const extra = existsSync(extraPath) ? JSON.parse(readFileSync(extraPath, 'utf8')) : []
  const seen = new Set()
  // Other tables have look-alike tuples (CHECK lists of values) that must not become permissions.
  const rows = parsePermissionRows(sql).concat(extra).filter((r) => !seen.has(r.code) && seen.add(r.code))
  if (rows.length === 0) throw new Error('No permissions found in the migration')

  const byModule = new Map()
  for (const r of rows) byModule.set(r.module, [...(byModule.get(r.module) ?? []), r])

  let out = `// GENERATED by scripts/generate-permissions.mjs from reference/V*.sql. Do not edit.\n\n`
  out += `export const PERMISSION_CODES = [\n${rows.map((r) => `  '${r.code}',`).join('\n')}\n] as const\n\n`
  out += `export type PermissionCode = (typeof PERMISSION_CODES)[number]\n\n`
  out += `export const PERMISSION_MODULES: Record<string, readonly PermissionCode[]> = {\n`
  for (const [m, list] of byModule) out += `  ${m}: [${list.map((r) => `'${r.code}'`).join(', ')}],\n`
  out += `}\n\nexport const PERMISSION_LABELS: Record<PermissionCode, string> = {\n${rows.map((r) => `  ${r.code}: ${JSON.stringify(r.name)},`).join('\n')}\n}\n\n`
  out += `const KNOWN = new Set<string>(PERMISSION_CODES)\nexport const isKnownPermission = (code: string): code is PermissionCode => KNOWN.has(code)\n\n`
  out += `const MODULE_OF = new Map<string, string>(Object.entries(PERMISSION_MODULES).flatMap(([m, list]) => list.map((c) => [c, m] as const)))\n`
  out += `/** The areas of the product a set of permission codes touches, for plain-language summaries. */\n`
  out += `export const modulesOf = (codes: readonly string[]): string[] => [...new Set(codes.map((c) => MODULE_OF.get(c)).filter((m): m is string => !!m))].sort()\n`
  writeFileSync('src/lib/permissions/codes.ts', out)
  console.log(`${rows.length} permissions across ${byModule.size} modules`)
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) generatePermissions()
