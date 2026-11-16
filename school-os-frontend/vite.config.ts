import { configDefaults, defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import path from 'node:path'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: { alias: { '@': path.resolve(import.meta.dirname, 'src') } },
  server: { port: 5173 },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    // Backup or scratch folders must never be picked up as tests.
    exclude: [...configDefaults.exclude, '**/.*backup*/**'],
    // The flow tests load the whole app. That takes several seconds on a cold or slower machine (antivirus, spinning disk).
    testTimeout: 30_000,
    hookTimeout: 120_000,
  },
})
