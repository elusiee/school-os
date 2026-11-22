import fs from 'fs';
import { config } from './config';
import { CAPTURE_SCENARIOS } from './scenarios';
import { screenshotPath } from './screenshot-capture';

export interface ValidationResult {
  file: string;
  ok: boolean;
  reason?: string;
  width?: number;
  height?: number;
  bytes?: number;
}

function pngDimensions(buffer: Buffer): { width: number; height: number } | null {
  if (buffer.length < 24 || buffer.toString('ascii', 1, 4) !== 'PNG') return null;
  return { width: buffer.readUInt32BE(16), height: buffer.readUInt32BE(20) };
}

export function validateScreenshotFile(filePath: string, minBytes = 1024): ValidationResult {
  const name = filePath.split(/[\\/]/).pop() || filePath;
  if (!fs.existsSync(filePath)) return { file: name, ok: false, reason: 'missing' };
  const buffer = fs.readFileSync(filePath);
  if (buffer.length < minBytes) return { file: name, ok: false, reason: `blank-or-tiny:${buffer.length}`, bytes: buffer.length };
  const dimensions = pngDimensions(buffer);
  if (!dimensions) return { file: name, ok: false, reason: 'not-png', bytes: buffer.length };
  if (dimensions.width < 300 || dimensions.height < 200) {
    return { file: name, ok: false, reason: `too-small:${dimensions.width}x${dimensions.height}`, ...dimensions, bytes: buffer.length };
  }
  return { file: name, ok: true, ...dimensions, bytes: buffer.length };
}

export function validateAll(mobile = false): ValidationResult[] {
  fs.mkdirSync(config.docsScreenshotsDir, { recursive: true });
  return CAPTURE_SCENARIOS.flatMap((scenario) => {
    const results = [validateScreenshotFile(screenshotPath(scenario.file))];
    if (mobile) results.push(validateScreenshotFile(screenshotPath(scenario.file.replace(/\.png$/, '-mobile.png'))));
    return results;
  });
}

if (require.main === module) {
  const mobile = process.argv.includes('--mobile');
  const results = validateAll(mobile);
  const failed = results.filter((r) => !r.ok);
  console.log(JSON.stringify({ ok: failed.length === 0, total: results.length, failed, results }, null, 2));
  if (failed.length) process.exit(1);
}
