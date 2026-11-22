import { Page } from 'playwright-core';

/** Remove the setup-guide banner so the screen itself is the subject of the capture. */
export async function dismissSetupGuide(page: Page): Promise<void> {
  await clickButton(page, ['Dismiss']);
}

/** Click the first visible button whose accessible name contains any of the supplied labels. */
export async function clickButton(page: Page, labels: string[]): Promise<boolean> {
  for (const label of labels) {
    const button = page.getByRole('button', { name: label, exact: false }).first();
    if (await button.count()) {
      await button.click();
      await page.waitForTimeout(250);
      return true;
    }
  }
  return false;
}

/** Click a tab by its visible label, falling back to a same-named button. */
export async function clickTab(page: Page, label: string): Promise<boolean> {
  const tab = page.getByRole('tab', { name: label, exact: false }).first();
  if (await tab.count()) {
    await tab.click();
    await page.waitForTimeout(350);
    return true;
  }
  return clickButton(page, [label]);
}

/** Open the action menu in a table row that contains the supplied text. */
export async function openRowMenu(page: Page, rowText: string): Promise<boolean> {
  const row = page.locator('tbody tr').filter({ hasText: rowText }).first();
  if (!(await row.count())) return false;
  const menuButton = row.locator('button[aria-haspopup="menu"]').first();
  if (!(await menuButton.count())) return false;
  await menuButton.click();
  await page.waitForTimeout(300);
  return true;
}

/** Open the action menu in the first data row. */
export async function openFirstRowMenu(page: Page): Promise<boolean> {
  const menuButton = page.locator('tbody tr button[aria-haspopup="menu"]').first();
  if (!(await menuButton.count())) return false;
  await menuButton.click();
  await page.waitForTimeout(300);
  return true;
}

/** Click the first row containing the supplied text. */
export async function openRow(page: Page, rowText: string): Promise<boolean> {
  const row = page.locator('tr').filter({ hasText: rowText }).first();
  if (!(await row.count())) return false;
  await row.locator('td').first().click();
  await page.waitForTimeout(500);
  return true;
}

/** Click the first data row in the current table. */
export async function openFirstRow(page: Page): Promise<boolean> {
  const cell = page.locator('tbody tr').first().locator('td').first();
  if (!(await cell.count())) return false;
  await cell.click();
  await page.waitForTimeout(700);
  return true;
}

/** Fill a labelled field using the visible label. */
export async function fillLabel(page: Page, label: string, value: string): Promise<boolean> {
  const field = page.getByLabel(label, { exact: false }).first();
  if (!(await field.count())) return false;
  await field.fill(value);
  return true;
}

/** Click a link whose visible text contains the supplied label. */
export async function clickLink(page: Page, label: string): Promise<boolean> {
  const link = page.getByRole('link', { name: label, exact: false }).first();
  if (!(await link.count())) return false;
  await link.click();
  await page.waitForTimeout(500);
  return true;
}

/** Select an option in a native select, or click a button-style option. */
export async function choose(page: Page, controlText: string, optionText: string): Promise<boolean> {
  const select = page.locator('select').filter({ hasText: controlText }).first();
  if (await select.count()) {
    await select.selectOption({ label: optionText });
    await page.waitForTimeout(300);
    return true;
  }
  const control = page.getByRole('button', { name: controlText, exact: false }).first();
  if (await control.count()) {
    await control.click();
    await page.waitForTimeout(200);
    const option = page.getByRole('option', { name: optionText, exact: false }).first();
    if (await option.count()) {
      await option.click();
      await page.waitForTimeout(300);
      return true;
    }
    const text = page.getByText(optionText, { exact: false }).last();
    if (await text.count()) {
      await text.click();
      await page.waitForTimeout(300);
      return true;
    }
  }
  return false;
}

/** Choose an item in an aria combobox by typing a search term and clicking the result. */
export async function chooseCombobox(
  page: Page,
  placeholder: string,
  search: string,
  optionText?: string,
): Promise<boolean> {
  const field = page.getByPlaceholder(placeholder).first();
  if (!(await field.count())) return false;
  await field.fill(search);
  await page.waitForTimeout(500);
  const option = (optionText
    ? page.locator('[role="option"]').filter({ hasText: optionText })
    : page.locator('[role="option"]')
  ).first();
  if (!(await option.count())) return false;
  await option.click();
  await page.waitForTimeout(1200);
  return true;
}

/** Mark selected statuses in the attendance register without saving. */
export async function markAttendanceSample(page: Page): Promise<void> {
  const statuses = ['Absent', 'Late', 'Excused'];
  for (let i = 0; i < statuses.length; i++) {
    const row = page.locator('tbody tr').nth(i);
    const option = row.locator('button').filter({ hasText: statuses[i] }).first();
    if (await option.count()) await option.click();
  }
  await page.waitForTimeout(400);
}
