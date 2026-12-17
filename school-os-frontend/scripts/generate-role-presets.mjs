// Generates src/features/access/role-presets.ts for the "Import recommended roles" action.
// Default source: ../school_db_data.sql (portable seed data).
// `--db` source: the local school database via psql (PGPASSWORD required).
// Only role names, descriptions and permission codes are exported: no UUIDs, organizations or user assignments.
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'

const useDb = process.argv.includes('--db')
const ORGANIZATION_ID = '10000000-0000-4000-8000-000000000001'
const EXCLUDED_ROLES = new Set(['SCHOOL_OWNER', 'CLASS_TEACHER'])
const TEACHER_CANONICAL_PERMISSION_CODES = [
  'DASHBOARD_VIEW',
  'ACADEMIC_SESSION_VIEW',
  'TERM_VIEW',
  'CLASS_VIEW',
  'CLASS_SECTION_VIEW',
  'SUBJECT_VIEW',
  'STUDENT_VIEW',
  'ATTENDANCE_VIEW',
  'ATTENDANCE_MARK',
  'ATTENDANCE_UPDATE',
  'ASSESSMENT_VIEW',
  'ASSESSMENT_SCHEDULE_VIEW',
  'SCORE_VIEW',
  'SCORE_CREATE',
  'SCORE_UPDATE',
  'SCORE_SUBMIT',
  'ASSIGNMENT_VIEW',
  'ASSIGNMENT_CREATE',
  'ASSIGNMENT_UPDATE',
  'ASSIGNMENT_PUBLISH',
  'ASSIGNMENT_TRACK',
  'ASSIGNMENT_SCORE',
  'TIMETABLE_VIEW',
  'ANNOUNCEMENT_VIEW',
  'MESSAGE_VIEW',
  'MESSAGE_SEND',
  'NOTIFICATION_VIEW',
  'RESULT_VIEW',
  'ASSET_UPLOAD',
  'ASSET_VIEW',
]

/** PostgreSQL COPY text format: tab-separated rows, \N for NULL, backslash escapes. */
const decode = (value) => value === '\\N' ? '' : value.replace(/\\t/g, '\t').replace(/\\n/g, '\n').replace(/\\\\/g, '\\')

function copyRows(sql, table) {
  const header = new RegExp(`^COPY\\s+(?:public\\.)?${table}\\s*\\(([^)]+)\\)\\s+FROM\\s+stdin;\\s*$`, 'i')
  const lines = sql.split(/\r?\n/)
  const start = lines.findIndex((line) => header.test(line))
  if (start < 0) throw new Error(`COPY block for ${table} not found in school_db_data.sql`)
  const columns = header.exec(lines[start])[1].split(',').map((c) => c.trim())
  const rows = []
  for (let i = start + 1; i < lines.length; i++) {
    if (lines[i] === '\\.') break
    if (!lines[i]) continue
    const cells = lines[i].split('\t').map(decode)
    rows.push(Object.fromEntries(columns.map((column, index) => [column, cells[index] ?? ''])))
  }
  return rows
}

function fromSeed() {
  const sql = readFileSync('../school_db_data.sql', 'utf8')
  const permissions = new Map(copyRows(sql, 'permissions').filter((p) => p.code).map((p) => [p.id, p]))
  const roles = copyRows(sql, 'roles').filter((r) => r.organization_id === ORGANIZATION_ID && !EXCLUDED_ROLES.has(r.name.trim().toUpperCase()))
  const byRole = new Map(roles.map((role) => [role.id, new Set()]))
  for (const link of copyRows(sql, 'role_permissions')) {
    if (!byRole.has(link.role_id)) continue
    const permission = permissions.get(link.permission_id)
    if (permission?.code) byRole.get(link.role_id).add(permission.code)
  }
  return [
    roles.map((role) => ({
      name: role.name.trim(),
      description: role.description.trim(),
      permissionCodes: [...new Set([...byRole.get(role.id)].map((c) => c.trim().toUpperCase()))],
    })),
    new Set(permissions.values().map((p) => p.code)),
  ]
}

function psqlBinary() {
  if (process.env.PSQL) return process.env.PSQL
  const windows = 'C:\\Program Files\\PostgreSQL\\18\\bin\\psql.exe'
  return existsSync(windows) ? windows : 'psql'
}

function fromDatabase() {
  if (!process.env.PGPASSWORD) throw new Error('PGPASSWORD must be set when using --db')
  const args = [
    '-w',
    '-h', process.env.PGHOST || 'localhost',
    '-p', process.env.PGPORT || '5432',
    '-U', process.env.PGUSER || 'postgres',
    '-d', process.env.PGDATABASE || 'school_db',
    '-AtF', '|',
    '-c',
    `SELECT r.name, r.description, p.code
       FROM roles r
       JOIN role_permissions rp ON rp.role_id = r.id
       JOIN permissions p ON p.id = rp.permission_id
      WHERE r.organization_id = '${ORGANIZATION_ID}'
        AND r.is_active = TRUE
        AND UPPER(r.name) NOT IN ('SCHOOL_OWNER', 'CLASS_TEACHER')
      ORDER BY r.name, p.code`,
  ]
  const out = execFileSync(psqlBinary(), args, { encoding: 'utf8' })
  const roles = new Map()
  for (const line of out.split(/\r?\n/).filter(Boolean)) {
    const [name, description, code] = line.split('|')
    if (!name || !code) continue
    if (!roles.has(name)) roles.set(name, { name: name.trim(), description: (description || '').trim(), permissionCodes: new Set() })
    roles.get(name).permissionCodes.add(code.trim().toUpperCase())
  }
  const known = new Set(execFileSync(psqlBinary(), [
    '-w', '-h', process.env.PGHOST || 'localhost', '-p', process.env.PGPORT || '5432',
    '-U', process.env.PGUSER || 'postgres', '-d', process.env.PGDATABASE || 'school_db',
    '-At', '-c', 'SELECT code FROM permissions',
  ], { encoding: 'utf8' }).split(/\r?\n/).filter(Boolean))
  return [[...roles.values()].map((role) => ({ ...role, permissionCodes: [...role.permissionCodes] })), known]
}

const [presets, knownCodes] = useDb ? fromDatabase() : fromSeed()

const missingTeacherCodes = TEACHER_CANONICAL_PERMISSION_CODES.filter((code) => !knownCodes.has(code))
if (missingTeacherCodes.length) {
  throw new Error(`Cannot build the Teacher preset; permissions are missing: ${missingTeacherCodes.join(', ')}`)
}
const teacherPreset = presets.find((preset) => preset.name.trim().toUpperCase() === 'TEACHER')
if (teacherPreset) {
  teacherPreset.permissionCodes = [...TEACHER_CANONICAL_PERMISSION_CODES]
} else {
  presets.push({
    name: 'TEACHER',
    description: 'Teaching and assigned academic operations',
    permissionCodes: [...TEACHER_CANONICAL_PERMISSION_CODES],
  })
}

const names = new Set(presets.map((p) => p.name.toLowerCase()))
if (!names.has('gateman')) {
  const gateCodes = [...knownCodes].filter((c) => c.startsWith('GATE_') || c.startsWith('PICKUP_')).sort()
  if (!gateCodes.length) throw new Error('Cannot add GATEMAN preset: no gate/pickup permissions found')
  presets.push({
    name: 'GATEMAN',
    description: 'Gate operations: arrivals, departures, campus presence and pickup verification',
    permissionCodes: gateCodes,
  })
  names.add('gateman')
}

presets.sort((a, b) => a.name.localeCompare(b.name))

const seen = new Set()
for (const preset of presets) {
  const key = preset.name.toLowerCase()
  if (!preset.name || !preset.description || !preset.permissionCodes.length || seen.has(key)) throw new Error(`Invalid or duplicate preset: ${preset.name}`)
  seen.add(key)
}
if (presets.length !== 11) throw new Error(`Expected 11 importable roles, found ${presets.length}`)
for (const code of presets.flatMap((p) => p.permissionCodes)) {
  if (!knownCodes.has(code)) throw new Error(`Unknown permission code in preset: ${code}`)
}

const source = useDb ? 'the local school database (npm run generate:role-presets -- --db)' : 'school_db_data.sql'
let out = `// GENERATED by scripts/generate-role-presets.mjs from ${source}. Do not edit.\n`
out += `// Opt-in starting points for editable custom roles. SCHOOL_OWNER is never imported.\n\n`
out += `export interface RolePreset {\n  name: string\n  description: string\n  permissionCodes: string[]\n}\n\n`
out += `export const TEACHER_CANONICAL_PERMISSION_CODES = ${JSON.stringify(TEACHER_CANONICAL_PERMISSION_CODES, null, 2)} as const\n\n`
out += `export const ROLE_PRESETS: readonly RolePreset[] = ${JSON.stringify(presets, null, 2)}\n`
writeFileSync('src/features/access/role-presets.ts', out)
console.log(`${presets.length} role presets from ${source}`)
