import { Page } from '@playwright/test';

export async function clickNav(page: Page, label: string): Promise<void> {
  await page.getByRole('button', { name: label }).first().click();
  await page.waitForLoadState('networkidle');
}
