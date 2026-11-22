#!/usr/bin/env node
/**
 * Generates the School OS favicon, app-icon and social-share raster assets
 * from School-OS-Logos/school-os-mark.svg.
 *
 * Zero npm dependencies: Node built-ins only (fs, path, url, zlib).
 *
 * Run from the repository root:
 *   node scripts/generate-brand-assets.mjs
 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { deflateSync } from 'node:zlib'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const markPath = path.join(root, 'School-OS-Logos', 'school-os-mark.svg')

const MINT = [0xf4, 0xfa, 0xf9]
const INK = [0x0b, 0x1f, 0x1c]
const SUPERSAMPLE = 4

// ---------------------------------------------------------------------------
// Parse the mark SVG (geometry only; the C2PA metadata is ignored)
// ---------------------------------------------------------------------------

function parseAttrs(source) {
  const out = {}
  for (const match of source.matchAll(/([\w:-]+)="([^"]*)"/g)) out[match[1]] = match[2]
  return out
}

function hexToRgb(hex) {
  if (!hex || hex === 'none') return null
  const h = hex.replace('#', '')
  if (h.length === 3) {
    return [
      Number.parseInt(h[0] + h[0], 16),
      Number.parseInt(h[1] + h[1], 16),
      Number.parseInt(h[2] + h[2], 16),
    ]
  }
  return [
    Number.parseInt(h.slice(0, 2), 16),
    Number.parseInt(h.slice(2, 4), 16),
    Number.parseInt(h.slice(4, 6), 16),
  ]
}

function parsePath(d) {
  const tokens = d.match(/[MLZmlz]|-?\d*\.?\d+(?:e[-+]?\d+)?/gi) ?? []
  const subpaths = []
  let current = null
  let i = 0
  while (i < tokens.length) {
    const cmd = tokens[i++]
    if (cmd === 'M' || cmd === 'm') {
      const x = Number(tokens[i++])
      const y = Number(tokens[i++])
      current = { points: [[x, y]], closed: false }
      subpaths.push(current)
    } else if (cmd === 'L' || cmd === 'l') {
      const x = Number(tokens[i++])
      const y = Number(tokens[i++])
      if (!current) {
        current = { points: [], closed: false }
        subpaths.push(current)
      }
      current.points.push([x, y])
    } else if (cmd === 'Z' || cmd === 'z') {
      if (current) current.closed = true
    }
  }
  return subpaths
}

const markSvg = fs.readFileSync(markPath, 'utf8')

const rectAttrs = parseAttrs(markSvg.match(/<rect\b([^>]*?)\/?>/)[1])
const rect = {
  width: Number(rectAttrs.width),
  height: Number(rectAttrs.height),
  rx: Number(rectAttrs.rx ?? 0),
  color: hexToRgb(rectAttrs.fill),
}

const paths = [...markSvg.matchAll(/<path\b([^>]*?)\/?>/g)].map((match) => {
  const a = parseAttrs(match[1])
  const subpaths = parsePath(a.d ?? '')
  return {
    points: subpaths[0]?.points ?? [],
    closed: subpaths[0]?.closed ?? false,
    fill: a.fill ?? 'none',
    fillColor: hexToRgb(a.fill),
    stroke: a.stroke ?? 'none',
    strokeColor: hexToRgb(a.stroke),
    strokeWidth: Number(a['stroke-width'] ?? 0),
    opacity: a.opacity === undefined ? 1 : Number(a.opacity),
  }
})

const circleAttrs = parseAttrs(markSvg.match(/<circle\b([^>]*?)\/?>/)[1])
const circle = {
  cx: Number(circleAttrs.cx),
  cy: Number(circleAttrs.cy),
  r: Number(circleAttrs.r),
  color: hexToRgb(circleAttrs.fill),
}

// ---------------------------------------------------------------------------
// Rasterise the mark
// ---------------------------------------------------------------------------

function insideRoundedRect(x, y, width, height, radius) {
  const r = Math.min(radius, width / 2, height / 2)
  const qx = Math.abs(x - width / 2) - (width / 2 - r)
  const qy = Math.abs(y - height / 2) - (height / 2 - r)
  const outside = Math.hypot(Math.max(qx, 0), Math.max(qy, 0))
  const inside = Math.min(Math.max(qx, qy), 0)
  return outside + inside - r <= 0
}

function pointInPolygon(x, y, points) {
  let inside = false
  for (let i = 0, j = points.length - 1; i < points.length; j = i++) {
    const [xi, yi] = points[i]
    const [xj, yj] = points[j]
    const intersect = yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi
    if (intersect) inside = !inside
  }
  return inside
}

function distanceToSegment(px, py, ax, ay, bx, by) {
  const dx = bx - ax
  const dy = by - ay
  const lengthSq = dx * dx + dy * dy
  let t = lengthSq === 0 ? 0 : ((px - ax) * dx + (py - ay) * dy) / lengthSq
  t = Math.max(0, Math.min(1, t))
  return Math.hypot(px - (ax + t * dx), py - (ay + t * dy))
}

function distanceToPolyline(px, py, points) {
  if (points.length === 0) return Number.POSITIVE_INFINITY
  if (points.length === 1) return Math.hypot(px - points[0][0], py - points[0][1])
  let distance = Number.POSITIVE_INFINITY
  for (let i = 0; i < points.length - 1; i++) {
    distance = Math.min(
      distance,
      distanceToSegment(px, py, points[i][0], points[i][1], points[i + 1][0], points[i + 1][1]),
    )
  }
  return distance
}

/** Returns premultiplied RGBA floats (0..1) for one sample point. */
function sampleMark(x, y) {
  let pr = 0
  let pg = 0
  let pb = 0
  let pa = 0

  const blend = (color, alpha) => {
    const sr = color[0] / 255
    const sg = color[1] / 255
    const sb = color[2] / 255
    const inv = 1 - alpha
    pr = sr * alpha + pr * inv
    pg = sg * alpha + pg * inv
    pb = sb * alpha + pb * inv
    pa = alpha + pa * inv
  }

  if (insideRoundedRect(x, y, rect.width, rect.height, rect.rx)) blend(rect.color, 1)

  for (const shape of paths) {
    if (shape.fill !== 'none' && shape.points.length >= 3 && pointInPolygon(x, y, shape.points)) {
      blend(shape.fillColor, shape.opacity)
    }
    if (
      shape.stroke !== 'none' &&
      shape.strokeWidth > 0 &&
      distanceToPolyline(x, y, shape.points) <= shape.strokeWidth / 2
    ) {
      blend(shape.strokeColor, shape.opacity)
    }
  }

  if (Math.hypot(x - circle.cx, y - circle.cy) <= circle.r) blend(circle.color, 1)

  return [pr, pg, pb, pa]
}

function renderMarkImage({ width, height, background = null, markSize = null }) {
  const rgba = Buffer.alloc(width * height * 4)

  if (background) {
    for (let i = 0; i < width * height; i++) {
      rgba[i * 4] = background[0]
      rgba[i * 4 + 1] = background[1]
      rgba[i * 4 + 2] = background[2]
      rgba[i * 4 + 3] = 255
    }
  }

  const size = markSize ?? Math.min(width, height)
  const scale = size / 120
  const ox = (width - size) / 2
  const oy = (height - size) / 2
  const x0 = Math.max(0, Math.floor(ox))
  const y0 = Math.max(0, Math.floor(oy))
  const x1 = Math.min(width, Math.ceil(ox + size))
  const y1 = Math.min(height, Math.ceil(oy + size))
  const samples = SUPERSAMPLE * SUPERSAMPLE

  for (let py = y0; py < y1; py++) {
    for (let px = x0; px < x1; px++) {
      let pr = 0
      let pg = 0
      let pb = 0
      let pa = 0

      for (let sy = 0; sy < SUPERSAMPLE; sy++) {
        for (let sx = 0; sx < SUPERSAMPLE; sx++) {
          const mx = (px + (sx + 0.5) / SUPERSAMPLE - ox) / scale
          const my = (py + (sy + 0.5) / SUPERSAMPLE - oy) / scale
          const [r, g, b, a] = sampleMark(mx, my)
          pr += r
          pg += g
          pb += b
          pa += a
        }
      }

      pr /= samples
      pg /= samples
      pb /= samples
      pa /= samples

      const idx = (py * width + px) * 4
      if (background) {
        rgba[idx] = Math.round(pr + background[0] * (1 - pa))
        rgba[idx + 1] = Math.round(pg + background[1] * (1 - pa))
        rgba[idx + 2] = Math.round(pb + background[2] * (1 - pa))
        rgba[idx + 3] = 255
      } else if (pa > 0) {
        rgba[idx] = Math.round(pr / pa)
        rgba[idx + 1] = Math.round(pg / pa)
        rgba[idx + 2] = Math.round(pb / pa)
        rgba[idx + 3] = Math.round(pa * 255)
      }
    }
  }

  return rgba
}

// ---------------------------------------------------------------------------
// PNG + ICO encoding
// ---------------------------------------------------------------------------

const CRC_TABLE = (() => {
  const table = new Uint32Array(256)
  for (let n = 0; n < 256; n++) {
    let c = n
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    table[n] = c >>> 0
  }
  return table
})()

function crc32(buffer) {
  let crc = 0xffffffff
  for (const byte of buffer) crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8)
  return (crc ^ 0xffffffff) >>> 0
}

function pngChunk(type, data) {
  const typeBuffer = Buffer.from(type, 'ascii')
  const length = Buffer.alloc(4)
  length.writeUInt32BE(data.length, 0)
  const crc = Buffer.alloc(4)
  crc.writeUInt32BE(crc32(Buffer.concat([typeBuffer, data])), 0)
  return Buffer.concat([length, typeBuffer, data, crc])
}

function encodePNG(width, height, rgba) {
  const rowSize = width * 4 + 1
  const raw = Buffer.alloc(rowSize * height)
  for (let y = 0; y < height; y++) {
    raw[y * rowSize] = 0 // filter: none
    rgba.copy(raw, y * rowSize + 1, y * width * 4, (y + 1) * width * 4)
  }

  const ihdr = Buffer.alloc(13)
  ihdr.writeUInt32BE(width, 0)
  ihdr.writeUInt32BE(height, 4)
  ihdr[8] = 8 // bit depth
  ihdr[9] = 6 // colour type: RGBA
  ihdr[10] = 0
  ihdr[11] = 0
  ihdr[12] = 0

  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', deflateSync(raw, { level: 9 })),
    pngChunk('IEND', Buffer.alloc(0)),
  ])
}

function encodeICO(images) {
  const header = Buffer.alloc(6)
  header.writeUInt16LE(0, 0)
  header.writeUInt16LE(1, 2)
  header.writeUInt16LE(images.length, 4)

  const entries = Buffer.alloc(images.length * 16)
  let offset = 6 + entries.length

  images.forEach((image, index) => {
    const entry = index * 16
    entries[entry] = image.size >= 256 ? 0 : image.size
    entries[entry + 1] = image.size >= 256 ? 0 : image.size
    entries[entry + 2] = 0
    entries[entry + 3] = 0
    entries.writeUInt16LE(1, entry + 4)
    entries.writeUInt16LE(32, entry + 6)
    entries.writeUInt32LE(image.png.length, entry + 8)
    entries.writeUInt32LE(offset, entry + 12)
    offset += image.png.length
  })

  return Buffer.concat([header, entries, ...images.map((image) => image.png)])
}

// ---------------------------------------------------------------------------
// Build and write the asset sets
// ---------------------------------------------------------------------------

function png(width, height, options) {
  return encodePNG(width, height, renderMarkImage({ width, height, ...options }))
}

const assets = {
  ico: encodeICO([
    { size: 16, png: png(16, 16, { markSize: 16 }) },
    { size: 32, png: png(32, 32, { markSize: 32 }) },
    { size: 48, png: png(48, 48, { markSize: 48 }) },
  ]),
  apple: png(180, 180, { background: MINT, markSize: 152 }),
  icon192: png(192, 192, { background: MINT, markSize: 168 }),
  icon512: png(512, 512, { background: MINT, markSize: 448 }),
  og: png(1200, 630, { background: INK, markSize: 340 }),
}

function writeAsset(relativePath, buffer) {
  const fullPath = path.join(root, relativePath)
  fs.mkdirSync(path.dirname(fullPath), { recursive: true })
  fs.writeFileSync(fullPath, buffer)
  console.log(`  ${relativePath} (${buffer.length.toLocaleString()} bytes)`)
}

const targets = [
  'school-os-frontend/public',
  'school-os-admin-frontend/public',
  'school-os-doc',
]

console.log('Generating School OS brand assets...')
for (const dir of targets) {
  writeAsset(`${dir}/favicon.ico`, assets.ico)
  writeAsset(`${dir}/apple-touch-icon.png`, assets.apple)
  writeAsset(`${dir}/icon-192.png`, assets.icon192)
  writeAsset(`${dir}/icon-512.png`, assets.icon512)
  writeAsset(`${dir}/og-image.png`, assets.og)
}

writeAsset('school-os-doc/assets/brand/school-os-og.png', assets.og)
console.log('Done.')
