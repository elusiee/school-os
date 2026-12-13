import { describe, it, expect } from 'vitest';
import { scrubString, scrubObject } from './sentry';

describe('sentry scrubbers', () => {
  it('scrubs bearer tokens and emails/phones in strings', () => {
    const input = 'Bearer abc.def-ghi Authorization: secret contact me at user@example.com or +1 (555) 123-4567';
    const out = scrubString(input);
    expect(out).not.toContain('abc.def-ghi');
    expect(out).toContain('[REDACTED]');
    expect(out).toContain('[REDACTED_EMAIL]');
    expect(out).toContain('[REDACTED_PHONE]');
  });

  it('redacts sensitive keys in objects', () => {
    const input = {
      password: 'p@ss',
      token: 'tok123',
      nested: { Authorization: 'Bearer x', ok: 'hello' },
    };
    const out = scrubObject(input) as Record<string, unknown>;
    expect(out.password).toBe('[REDACTED]');
    expect(out.token).toBe('[REDACTED]');
    const nested = out.nested as Record<string, unknown>;
    expect(nested.Authorization).toBe('[REDACTED]');
    expect(nested.ok).toBe('hello');
  });
});
