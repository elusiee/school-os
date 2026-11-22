import fs from 'fs';
import path from 'path';
import { Page } from 'playwright-core';
import { config } from './config';

export interface CaptureOptions {
  fullPage?: boolean;
  mobile?: boolean;
  settleMs?: number;
}

function filePath(fileName: string): string {
  return path.join(config.docsScreenshotsDir, path.basename(fileName));
}

export async function captureScreenshot(
  page: Page,
  fileName: string,
  options: CaptureOptions = {},
): Promise<string> {
  const target = filePath(options.mobile ? fileName.replace(/\.png$/, '-mobile.png') : fileName);
  fs.mkdirSync(path.dirname(target), { recursive: true });

  await page.setViewportSize(options.mobile ? config.mobileViewport : config.desktopViewport);
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.waitForTimeout(options.settleMs ?? 500);
  await page.screenshot({ path: target, fullPage: options.fullPage ?? true });
  return target;
}

export function screenshotPath(fileName: string): string {
  return filePath(fileName);
}
