import * as Sentry from '@sentry/react';

const SENSITIVE_KEY_RE = /^(authorization|cookie|set-cookie|password|passwd|secret|token|access[_-]?token|refresh[_-]?token|api[_-]?key)$/i;
const EMAIL_RE = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g;
const PHONE_RE = /\b\+?[0-9][0-9\-\s().]{6,}[0-9]\b/g;
const BEARER_RE = /bearer\s+[A-Za-z0-9._\-]+=*/gi;

export function scrubString(input: string): string {
  if (!input) return input;
  let out = input;
  out = out.replace(BEARER_RE, 'Bearer [REDACTED]');
  out = out.replace(EMAIL_RE, '[REDACTED_EMAIL]');
  out = out.replace(PHONE_RE, '[REDACTED_PHONE]');
  return out;
}

export function scrubObject(value: unknown): unknown {
  if (value == null) return value;
  if (typeof value === 'string') return scrubString(value);
  if (typeof value === 'number' || typeof value === 'boolean') return value;
  if (Array.isArray(value)) return value.map(scrubObject);
  if (typeof value === 'object') {
    const obj = value as Record<string, unknown>;
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(obj)) {
      if (SENSITIVE_KEY_RE.test(k)) {
        out[k] = '[REDACTED]';
        continue;
      }
      out[k] = scrubObject(v);
    }
    return out;
  }
  return value;
}

function scrubUrl(url: string): string {
  try {
    const u = new URL(url, window.location.origin);
    u.search = '';
    if (u.hash && (u.hash.toLowerCase().includes('token') || u.hash.toLowerCase().includes('access') || u.hash.toLowerCase().includes('refresh'))) {
      u.hash = '';
    }
    return u.toString();
  } catch {
    return scrubString(url);
  }
}

export function initSentry(): void {
  const dsn = import.meta.env.VITE_SENTRY_DSN as string | undefined;
  const enabledFlag = import.meta.env.VITE_SENTRY_ENABLED === 'true';
  const environment = (import.meta.env.VITE_SENTRY_ENVIRONMENT as string | undefined) || (import.meta.env.DEV ? 'development' : 'production');
  const release = (import.meta.env.VITE_SENTRY_RELEASE as string | undefined) || undefined;

  if (!enabledFlag || !dsn) {
    return;
  }

  Sentry.init({
    dsn,
    environment,
    release,
    sendDefaultPii: false,
    tracesSampleRate: 0,
    beforeSend(event) {
      if (event.request) {
        if (event.request.url) {
          event.request.url = scrubUrl(event.request.url);
        }
        // Remove query string entirely
        if ('query_string' in event.request) {
          (event.request as { query_string?: unknown }).query_string = undefined;
        }
        if (event.request.headers) {
          const headers = { ...(event.request.headers as Record<string, unknown>) };
          for (const k of Object.keys(headers)) {
            if (SENSITIVE_KEY_RE.test(k)) {
              headers[k] = '[REDACTED]';
            } else if (typeof headers[k] === 'string') {
              headers[k] = scrubString(headers[k] as string);
            }
          }
          event.request.headers = headers as typeof event.request.headers;
        }
        if (event.request.cookies) {
          (event.request as { cookies?: unknown }).cookies = '[REDACTED]';
        }
        if (event.request.data) {
          (event.request as { data?: unknown }).data = '[REDACTED]';
        }
      }
      if (event.breadcrumbs) {
        event.breadcrumbs = event.breadcrumbs.map((b) => {
          const nb = { ...b };
          if (nb.message) nb.message = scrubString(nb.message);
          if (nb.data) nb.data = scrubObject(nb.data) as Record<string, unknown>;
          return nb;
        });
      }
      if (event.extra) {
        event.extra = scrubObject(event.extra) as Record<string, unknown>;
      }
      if (event.user) {
        event.user = undefined;
      }
      return event;
    },
    beforeBreadcrumb(breadcrumb) {
      const b = { ...breadcrumb };
      if (b.message) b.message = scrubString(b.message);
      if (b.data) {
        const d = scrubObject(b.data) as Record<string, unknown>;
        if (b.category === 'xhr' || b.category === 'fetch') {
          if (typeof d.url === 'string') {
            d.url = scrubUrl(d.url);
          }
        }
        b.data = d;
      }
      return b;
    },
  });
}
