// Rebuilds the two "export * from" lists in src/lib/api/generated (models and endpoints) from the files on disk.
// Run: node scripts/generate-barrels.mjs   (the same order orval uses: case-insensitive)
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'

const models = 'src/lib/api/generated/model'
const modelIndex = `${models}/index.ts`
const head = readFileSync(modelIndex, 'utf8').split('export *')[0].replace(/\r\n/g, '\n')
const names = readdirSync(models).filter((f) => f.endsWith('.ts') && f !== 'index.ts').map((f) => f.slice(0, -3)).sort((a, b) => a.toLowerCase().localeCompare(b.toLowerCase(), 'en') || (a < b ? -1 : 1))
writeFileSync(modelIndex, head + names.map((n) => `export * from './${n}';\n`).join(''))

const endpoints = 'src/lib/api/generated/endpoints'
const controllers = readdirSync(endpoints, { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name).sort()
writeFileSync(`${endpoints}/index.ts`, controllers.map((c) => `export * from './${c}/${c}';\n`).join(''))
console.log(`${names.length} models, ${controllers.length} controllers`)
