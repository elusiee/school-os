import { chromium, BrowserContext, Page } from '@playwright/test';
import { config } from './config';

export async function authenticate(): Promise<BrowserContext> {
  const browser = await chromium.launch({ headless: false });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
  });
  const page = await context.newPage();
  await page.goto(`${config.frontendBaseUrl}/${config.testSchoolSlug}/login`);
  await page.waitForLoadState('networkidle');
  await page.fill('input[type="email"], input[name="email"]', config.testUsername);
  await page.fill('input[type="password"], input[name="password"]', config.testPassword);
  await page.click('button[type="submit"], button:has-text("Sign in"), button:has-text("Login")');
  await page.waitForLoadState('networkidle');
  await page.waitForTimeout(3000);
  await context.storageState({ path: config.authStorageStatePath });
  return context;
}
