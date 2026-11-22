import { Page } from 'playwright-core';

/** Open a sidebar destination by its visible label. */
export async function clickNav(page: Page, label: string): Promise<void> {
  const link = page.getByRole('link', { name: label, exact: false }).first();
  if (await link.count()) {
    await link.click();
  } else {
    await page.getByRole('button', { name: label, exact: false }).first().click();
  }
  await page.waitForLoadState('domcontentloaded');
  await page.waitForTimeout(400);
}
