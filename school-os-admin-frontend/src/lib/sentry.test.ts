import { describe, it, expect } from 'vitest';
import { scrubString, scrubObject } from './sentry';

describe('admin sentry scrubbers', () => {
  it('scrubs bearer tokens and emails/phones in strings', () => {
    const input = 'Bearer abc.def-ghi contact admin@example.com +2348012345678';
    const out = scrubString(input);
    expect(out).toContain('Bearer [REDACTED]');
    expect(out).toContain('[REDACTED_EMAIL]');
    expect(out).toContain('[REDACTED_PHONE]');
  });

  it('redacts sensitive keys in objects', () => {
    const input = { authorization: 'Bearer x', password: 'p', note: 'ok' };
    const out = scrubObject(input) as Record<string, unknown>;
    expect(out.authorization).toBe('[REDACTED]');
    expect(out.password).toBe('[REDACTED]');
    expect(out.note).toBe('ok');
  });
});
