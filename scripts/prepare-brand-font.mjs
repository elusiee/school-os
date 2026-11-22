#!/usr/bin/env node
/**
 * Prepares the self-hosted Bricolage Grotesque font for all three School OS sites.
 *
 * 1. Copies the woff2 subsets into school-os-doc/assets/fonts (the docs site has no npm deps).
 * 2. Embeds the latin subset into the wordmark SVGs so the logo renders with the brand
 *    font even when loaded through <img>, where page CSS/fonts do not apply.
 *
 * Zero npm dependencies. Run after installing the font package:
 *   npm install --prefix school-os-frontend
 *   node scripts/prepare-brand-font.mjs
 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')

const fontDir = [
  'school-os-frontend/node_modules/@fontsource-variable/bricolage-grotesque/files',
  'school-os-admin-frontend/node_modules/@fontsource-variable/bricolage-grotesque/files',
]
  .map((p) => path.join(root, p))
  .find((p) => fs.existsSync(p))

if (!fontDir) {
  console.error(
    'Bricolage Grotesque font files not found.\n' +
      'Run `npm install --prefix school-os-frontend` first (the package is declared in package.json).',
  )
  process.exit(1)
}

const subsets = [
  'bricolage-grotesque-latin-wght-normal.woff2',
  'bricolage-grotesque-latin-ext-wght-normal.woff2',
  'bricolage-grotesque-vietnamese-wght-normal.woff2',
]

console.log('Preparing Bricolage Grotesque assets...')

const docsFontDir = path.join(root, 'school-os-doc', 'assets', 'fonts')
fs.mkdirSync(docsFontDir, { recursive: true })
for (const file of subsets) {
  fs.copyFileSync(path.join(fontDir, file), path.join(docsFontDir, file))
  console.log(`  school-os-doc/assets/fonts/${file}`)
}

// The wordmark is ASCII only, so the latin subset is enough for the logo SVGs.
const latinBase64 = fs.readFileSync(path.join(fontDir, subsets[0])).toString('base64')
const fontStyle =
  `<style data-school-os-font>` +
  `@font-face{font-family:'Bricolage Grotesque';font-style:normal;font-weight:200 800;` +
  `font-display:block;src:url(data:font/woff2;base64,${latinBase64}) format('woff2-variations')}` +
  `</style>`

const logos = [
  'school-os-frontend/public/brand/school-os-logo-primary.svg',
  'school-os-frontend/public/brand/school-os-logo-on-dark.svg',
  'school-os-frontend/public/brand/school-os-logo-on-teal.svg',
  'school-os-admin-frontend/public/brand/school-os-logo-primary.svg',
  'school-os-admin-frontend/public/brand/school-os-logo-on-dark.svg',
  'school-os-admin-frontend/public/brand/school-os-logo-on-teal.svg',
  'school-os-doc/assets/brand/school-os-logo-primary.svg',
  'school-os-doc/assets/brand/school-os-logo-on-dark.svg',
  'school-os-doc/assets/brand/school-os-logo-on-teal.svg',
]

for (const relativePath of logos) {
  const fullPath = path.join(root, relativePath)
  let svg = fs.readFileSync(fullPath, 'utf8')

  // Idempotent: replace a previously injected block instead of stacking copies.
  svg = svg.replace(/[ \t]*<style data-school-os-font>[\s\S]*?<\/style>\r?\n?/g, '')

  if (!/<svg\b[^>]*>/.test(svg)) {
    throw new Error(`Could not find an <svg> root element in ${relativePath}`)
  }
  svg = svg.replace(/(<svg\b[^>]*>)/, `$1\n  ${fontStyle}`)
  fs.writeFileSync(fullPath, svg)
  console.log(`  ${relativePath}`)
}

console.log('Done.')
