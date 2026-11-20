import { authenticate } from './authentication';
import { discoveredRoutes } from './route-discovery';
import { captureViewport, captureFullPage } from './screenshot-capture';
import { validateScreenshotFile } from './validation';
import { config } from './config';

export async function runAll(): Promise<void> {
  const context = await authenticate();
  const page = context.pages()[0] || (await context.newPage());
  const results: Array<{ path: string; ok: boolean; reason?: string }> = [];

  for (const route of discoveredRoutes) {
    const url = `${config.frontendBaseUrl}${route.path}`;
    await page.goto(url).catch(async () => undefined);
    const vpPath = await captureViewport(page, `general-${route.path.replace(/\//g, '-')}.png`);
    const fullPath = await captureFullPage(page, `general-${route.path.replace(/\//g, '-')}.png`);
    const vpOk = validateScreenshotFile(vpPath).ok;
    const fullOk = validateScreenshotFile(fullPath).ok;
    results.push({ path: route.path, ok: vpOk && fullOk, reason: vpOk && fullOk ? undefined : 'capture-failed' });
  }

  console.log(JSON.stringify({ results }));
}

runAll()
  .then(() => process.exit(0))
  .catch((error) => {
    console.error(error);
    process.exit(1);
  });
