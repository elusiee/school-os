import fs from 'fs';
import path from 'path';
import { chromium, Browser, BrowserContext, Page } from 'playwright-core';
import { config, schoolUrl } from './config';

export interface BrowserSession {
  browser: Browser;
  context: BrowserContext;
  page: Page;
}

export async function launchBrowser(): Promise<Browser> {
  if (!fs.existsSync(config.chromePath)) {
    throw new Error(`Chrome not found at ${config.chromePath}. Set CHROME_PATH to your Chrome executable.`);
  }
  return chromium.launch({
    executablePath: config.chromePath,
    headless: process.env.HEADED !== '1',
    args: ['--force-device-scale-factor=1'],
  });
}

export interface Credentials {
  username: string;
  password: string;
}

export async function login(page: Page, credentials: Credentials = {
  username: config.testUsername,
  password: config.testPassword,
}): Promise<void> {
  if (!credentials.username || !credentials.password) {
    throw new Error('Set TEST_USERNAME and TEST_PASSWORD before running the capture.');
  }

  await page.setViewportSize(config.desktopViewport);
  await page.goto(schoolUrl('/login'), { waitUntil: 'domcontentloaded' });

  if (await page.getByText('Welcome back').count()) {
    await page.fill('input[name="email"]', credentials.username);
    await page.fill('input[name="password"]', credentials.password);
    await page.click('button:has-text("Sign in")');
  }

  await page.waitForURL(
    (url) => {
      const p = url.pathname.replace(/\/$/, '');
      return p.startsWith(`/${config.testSchoolSlug}`) && !p.endsWith('/login');
    },
    { timeout: 45000 },
  );
  await page.waitForLoadState('domcontentloaded');
  await page.waitForTimeout(1200);

  const body = await page.locator('body').innerText();
  if (/two-factor|verification code|authenticator/i.test(body) && !/Where to next|Your access|Dashboard/i.test(body)) {
    throw new Error('Login stopped on a two-factor challenge. Complete the challenge for the documentation account and retry.');
  }
}

export async function createSession(credentials?: Credentials): Promise<BrowserSession> {
  const browser = await launchBrowser();
  const context = await browser.newContext({
    viewport: config.desktopViewport,
    deviceScaleFactor: 1,
  });
  const page = await context.newPage();
  await login(page, credentials);
  fs.mkdirSync(path.dirname(config.authStorageStatePath), { recursive: true });
  await context.storageState({ path: config.authStorageStatePath });
  return { browser, context, page };
}

if (require.main === module) {
  createSession()
    .then(async ({ browser, context }) => {
      await context.storageState({ path: config.authStorageStatePath });
      console.log(JSON.stringify({ ok: true, storageState: config.authStorageStatePath }));
      await browser.close();
    })
    .catch((error) => {
      console.error(error);
      process.exit(1);
    });
}
