import { Page } from 'playwright-core';
import { dismissSetupGuide } from './actions';
import { createSession } from './authentication';
import { config, schoolUrl } from './config';
import { captureScreenshot } from './screenshot-capture';
import { CAPTURE_SCENARIOS, SCENARIOS, Scenario } from './scenarios';
import { validateScreenshotFile } from './validation';

interface CaptureResult {
  id: string;
  file: string;
  ok: boolean;
  reason?: string;
  mobile?: { file: string; ok: boolean; reason?: string };
}

function argValue(name: string): string | undefined {
  const arg = process.argv.find((a) => a.startsWith(`${name}=`));
  return arg?.slice(name.length + 1);
}

function selectedScenarios(): Scenario[] {
  const only = argValue('--only')?.split(',').map((id) => id.trim()).filter(Boolean);
  if (only) return SCENARIOS.filter((s) => only.includes(s.id));
  if (process.argv.includes('--workflows')) return CAPTURE_SCENARIOS.filter((s) => s.workflow);
  return CAPTURE_SCENARIOS;
}

async function settle(page: Page, scenario: Scenario): Promise<void> {
  await page.waitForLoadState('domcontentloaded');
  await page.waitForTimeout(700);
  if (scenario.ready) {
    try {
      await page.getByText(scenario.ready, { exact: false }).first().waitFor({ state: 'visible', timeout: 6000 });
    } catch {
      // The page still renders; the caption is verified separately from the DOM dump.
    }
  }
}

async function pageError(page: Page): Promise<string | null> {
  const body = await page.locator('body').innerText().catch(() => '');
  if (/That didn'?t work/i.test(body)) return "Page shows 'That didn't work'";
  if (/Something went wrong/i.test(body)) return "Page shows 'Something went wrong'";
  return null;
}

async function captureOne(page: Page, scenario: Scenario, mobile: boolean): Promise<CaptureResult> {
  const url = schoolUrl(scenario.route);
  let err: string | null = null;
  for (let attempt = 0; attempt < 3; attempt += 1) {
    if (attempt > 0) await page.waitForTimeout(2500 * attempt);
    await page.goto(url, { waitUntil: 'domcontentloaded' });
    await settle(page, scenario);
    await dismissSetupGuide(page);
    if (scenario.prepare) await scenario.prepare(page);
    await page.waitForTimeout(400);
    err = await pageError(page);
    if (!err) break;
  }

  const desktopPath = await captureScreenshot(page, scenario.file, { fullPage: scenario.fullPage ?? true });
  const desktop = validateScreenshotFile(desktopPath);
  const result: CaptureResult = {
    id: scenario.id,
    file: desktop.file,
    ok: desktop.ok && !err,
    ...((err ?? desktop.reason) ? { reason: err ?? desktop.reason } : {}),
  };

  if (mobile) {
    await page.goto(url, { waitUntil: 'domcontentloaded' });
    await settle(page, scenario);
    if (scenario.prepare) await scenario.prepare(page);
    const mobilePath = await captureScreenshot(page, scenario.file, { mobile: true });
    const validation = validateScreenshotFile(mobilePath);
    const mobileErr = await pageError(page);
    result.mobile = {
      file: validation.file,
      ok: validation.ok && !mobileErr,
      ...((mobileErr ?? validation.reason) ? { reason: mobileErr ?? validation.reason } : {}),
    };
  }

  return result;
}

async function run(): Promise<void> {
  const scenarios = selectedScenarios();
  const mobile = process.argv.includes('--mobile');
  const dryRun = process.argv.includes('--dry-run');
  const results: CaptureResult[] = [];

  if (dryRun) {
    console.log(JSON.stringify({ dryRun: true, scenarios: scenarios.map((s) => ({ id: s.id, route: s.route, file: s.file })) }, null, 2));
    return;
  }

  const ownerSession = await createSession();
  try {
    const staffScenarios = scenarios.filter((s) => !s.parent);
    for (const scenario of staffScenarios) {
      results.push(await captureOne(ownerSession.page, scenario, mobile));
    }
  } finally {
    await ownerSession.browser.close();
  }

  const parentScenarios = scenarios.filter((s) => s.parent);
  if (parentScenarios.length) {
    if (!config.parentUsername || !config.parentPassword) {
      for (const scenario of parentScenarios) {
        results.push({ id: scenario.id, file: scenario.file, ok: false, reason: 'parent credentials not supplied (set PARENT_USERNAME and PARENT_PASSWORD)' });
      }
    } else {
      const parentSession = await createSession({ username: config.parentUsername, password: config.parentPassword });
      try {
        for (const scenario of parentScenarios) {
          results.push(await captureOne(parentSession.page, scenario, mobile));
        }
      } finally {
        await parentSession.browser.close();
      }
    }
  }

  const failed = results.filter((r) => !r.ok || (r.mobile && !r.mobile.ok));
  console.log(JSON.stringify({ ok: failed.length === 0, total: results.length, results }, null, 2));
  if (failed.length) process.exitCode = 1;
}

run().catch((error) => {
  console.error(error);
  process.exit(1);
});
