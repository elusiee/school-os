// Source-of-truth strategy:
//   The authoritative checked-in backend contract is school-os-api-openapi_V18.json/.yaml at the
//   repository root (the newest verified spec). Always prefer the newest available version first;
//   older V17/V16/V15/V14 specs are kept only as a fallback during rollout when a newer file has
//   not been checked in yet. JSON is preferred over YAML for the same version because it is the
//   generated artifact. Do not hand-maintain derived-admin.json: it is a build output generated
//   from whichever spec is selected here.
//   NOTE: backend controllers can renumber duplicate operationIds between spec versions (e.g.
//   `update_7` -> `update_1`), which would silently rename Orval hooks used by existing pages.
//   To keep the client surface stable, this script reuses the operationId recorded in the previous
//   derived spec for any unchanged METHOD + path (path variables are normalized). Operations that
//   are new in the chosen spec keep their operationId verbatim. Review any newly added hook names
//   against page imports before committing generated output.
//   The derived spec extracts only platform admin endpoints under /api/v1/admin/** and strips the
//   /api/v1/admin prefix because the Admin API client sets baseURL = `${config.apiBaseUrl}/api/v1/admin`.
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs'
import { resolve, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parse } from 'yaml'

const __dirname = dirname(fileURLToPath(import.meta.url))
const candidates = [
  resolve(__dirname, '../../school-os-api-openapi_V18.json'),
  resolve(__dirname, '../../school-os-api-openapi_V18.yaml'),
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

// Stable hook-name registry: previous derived spec -> { "METHOD /normalized/path": operationId }.
// Normalizing path variables means a renamed {id}/{organizationId} placeholder still matches.
const normalizePath = (path) => path.replace(/\{[^}]+\}/g, '{}')
const stableOperationIds = {}
if (existsSync(targetPath)) {
  try {
    const previous = JSON.parse(readFileSync(targetPath, 'utf8'))
    for (const [path, item] of Object.entries(previous.paths ?? {})) {
      for (const [method, op] of Object.entries(item ?? {})) {
        if (!op || typeof op !== 'object' || typeof op.operationId !== 'string') continue
        const key = `${method.toUpperCase()} ${normalizePath(path)}`
        stableOperationIds[key] = stableOperationIds[key] ?? new Set()
        stableOperationIds[key].add(op.operationId)
      }
    }
  } catch {
    // A malformed/absent previous output just means there is no registry to apply.
  }
}
let preservedOperationIds = 0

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
    const previousNames = stableOperationIds[`${method.toUpperCase()} ${normalizePath(next)}`]
    // Only reuse an unambiguous previous name; ambiguous/new operations keep the spec's own id.
    if (previousNames?.size === 1) {
      const stableName = previousNames.values().next().value
      if (op.operationId !== stableName) {
        op.operationId = stableName
        preservedOperationIds++
      }
    }
  }
  adminPaths[next] = copy
}

console.log(`Extracted ${Object.keys(adminPaths).length} admin paths with ${opCount} operations.`)
console.log(`Preserved ${preservedOperationIds} operationIds from the previous derived spec for hook-name stability.`)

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

derived.components.schemas ??= {}
derived.components.schemas.PlatformPreloaderRequest ??= {
  type: 'object',
  properties: {
    enabled: { type: 'boolean' },
    name: { type: 'string' },
    tagline: { type: 'string' },
    variant: { type: 'string' },
    showProgressBar: { type: 'boolean' },
    transitionOnRouteChange: { type: 'boolean' },
    accentColor: { type: 'string' },
  },
}
derived.components.schemas.PlatformPreloaderResponse ??= {
  type: 'object',
  required: ['enabled', 'name', 'tagline', 'variant', 'showProgressBar', 'transitionOnRouteChange'],
  properties: {
    enabled: { type: 'boolean' },
    name: { type: 'string' },
    tagline: { type: 'string' },
    variant: { type: 'string' },
    showProgressBar: { type: 'boolean' },
    transitionOnRouteChange: { type: 'boolean' },
    accentColor: { type: 'string' },
  },
}
derived.paths['/settings/preloader'] ??= {
  get: {
    tags: ['platform-setting-controller'],
    operationId: 'getPreloader',
    responses: {
      '200': {
        description: 'OK',
        content: { '*/*': { schema: { $ref: '#/components/schemas/PlatformPreloaderResponse' } } },
      },
    },
  },
  put: {
    tags: ['platform-setting-controller'],
    operationId: 'updatePreloader',
    requestBody: {
      required: true,
      content: { 'application/json': { schema: { $ref: '#/components/schemas/PlatformPreloaderRequest' } } },
    },
    responses: {
      '200': {
        description: 'OK',
        content: { '*/*': { schema: { $ref: '#/components/schemas/PlatformPreloaderResponse' } } },
      },
    },
  },
}

mkdirSync(dirname(targetPath), { recursive: true })
writeFileSync(targetPath, JSON.stringify(derived, null, 2), 'utf8')
console.log(`Successfully generated: ${targetPath}`)
