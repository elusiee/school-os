import { Page } from '@playwright/test';

export async function captureViewport(page: Page, fileName: string): Promise<string> {
  const path = `assets/images/screenshots/${fileName}`;
  await page.screenshot({ path });
  return path;
}

export async function captureFullPage(page: Page, fileName: string): Promise<string> {
  const path = `assets/images/screenshots/${fileName}`;
  await page.screenshot({ path, fullPage: true });
  return path;
}

export async function captureElement(
  page: Page,
  selector: string,
  fileName: string,
): Promise<string> {
  const element = page.locator(selector).first();
  const path = `assets/images/screenshots/${fileName}`;
  await element.screenshot({ path });
  return path;
}
