import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './tests',
  timeout: 60_000,
  retries: 0,
  workers: 1,
  use: {
    baseURL: process.env.FRONTEND_BASE_URL || 'http://localhost:5173',
    viewport: { width: 1440, height: 900 },
    fullPage: true,
    screenshot: 'only-for-failures',
  },
  outputDir: './test-results',
});
