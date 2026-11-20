import { existsSync, statSync } from 'fs';

export function validateScreenshotFile(filePath: string, minBytes = 1024): { ok: boolean; reason?: string } {
  if (!existsSync(filePath)) return { ok: false, reason: 'missing' };
  const size = statSync(filePath).size;
  if (size < minBytes) return { ok: false, reason: `blank-or-tiny:${size}` };
  return { ok: true };
}
