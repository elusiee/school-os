// Derives openapi/derived-admin.json from ../../school-os-api-openapi_V17.json (at project root).
// Falls back to V16/V15/V14 for backwards compatibility during rollout.
// Extracts only platform admin endpoints under /api/v1/admin/** and strips the /api/v1/admin prefix
// because the Admin API client sets baseURL = `${config.apiBaseUrl}/api/v1/admin`.
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs'
import { resolve, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parse } from 'yaml'

const __dirname = dirname(fileURLToPath(import.meta.url))
const candidates = [
  resolve(__dirname, '../../school-os-api-openapi_V17.json'),
  resolve(__dirname, '../../school-os-api-openapi_V17.yaml'),
  resolve(__dirname, '../../school-os-api-openapi_V16.json'),
  resolve(__dirname, '../../school-os-api-openapi_V16.yaml'),
  resolve(__dirname, '../../school-os-api-openapi_V15.json'),
  resolve(__dirname, '../../school-os-api-openapi_V15.yaml'),
  resolve(__dirname, '../../school-os-api-openapi_V14.json'),
  resolve(__dirname, '../../school-os-api-openapi_V14.yaml'),
]
const sourcePath = candidates.find(existsSync)
if (!sourcePath) {
  throw new Error('No OpenAPI source file found among candidates: ' + candidates.join(', '))
}
const targetPath = resolve(__dirname, '../openapi/derived-admin.json')

console.log(`Reading source OpenAPI spec from: ${sourcePath}`)
const raw = readFileSync(sourcePath, 'utf8')
const spec = sourcePath.endsWith('.json') ? JSON.parse(raw) : parse(raw)

const ADMIN_PREFIX = '/api/v1/admin'
const adminPaths = {}
let opCount = 0

for (const [path, item] of Object.entries(spec.paths ?? {})) {
  if (!path.startsWith(ADMIN_PREFIX)) continue

  let next = path.slice(ADMIN_PREFIX.length)
  if (next === '') next = '/'

  const copy = structuredClone(item)
  for (const [method, op] of Object.entries(copy)) {
    if (!op || typeof op !== 'object') continue
    opCount++
  }
  adminPaths[next] = copy
}

console.log(`Extracted ${Object.keys(adminPaths).length} admin paths with ${opCount} operations.`)

// openapi.yaml puts a stray "name" on an http bearer scheme, which is invalid for http schemes in OpenAPI 3.0.
for (const scheme of Object.values(spec.components?.securitySchemes ?? {})) {
  if (scheme.type === 'http') delete scheme.name
}

const derived = {
  openapi: spec.openapi || '3.0.1',
  info: {
    title: 'Aula Platform Admin API',
    version: spec.info?.version || '1.0.0',
    description: 'Derived OpenAPI contract for platform administration endpoints (/api/v1/admin/**).',
  },
  servers: [{ url: '/api/v1/admin' }],
  paths: adminPaths,
  components: spec.components || {},
}

mkdirSync(dirname(targetPath), { recursive: true })
writeFileSync(targetPath, JSON.stringify(derived, null, 2), 'utf8')
console.log(`Successfully generated: ${targetPath}`)
