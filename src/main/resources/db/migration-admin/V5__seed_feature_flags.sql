-- ----------------------------------------------------------------------------
-- 2. Seed platform_settings. Original rows, unchanged.
-- ----------------------------------------------------------------------------
INSERT INTO public.platform_settings (
    setting_key,
    setting_value,
    description,
    is_sensitive,
    updated_by,
    created_at,
    updated_at
) VALUES
      (
          'PLATFORM.NAME',
          'Empuci School Manager',
          'Public-facing platform name shown in emails and UI',
          false,
          '11111111-1111-1111-1111-111111111111',
          '2026-10-09 21:19:25.407687 +00:00',
          '2026-10-09 21:19:25.407687 +00:00'
      ),
      (
          'BILLING.DEFAULT_CURRENCY',
          'NGN',
          'Default currency for new subscriptions',
          false,
          '33333333-3333-3333-3333-333333333333',  -- ← replace with NULL if choice B
          '2026-10-09 21:19:25.407687 +00:00',
          '2026-10-09 21:19:25.407687 +00:00'
      ),
      (
          'INTEGRATIONS.PAYSTACK.SECRET_KEY',
          'REMOVED_TEST_PLACEHOLDER',
          'Paystack secret key (never logged)',
          true,
          '11111111-1111-1111-1111-111111111111',
          '2026-10-09 21:19:25.407687 +00:00',
          '2026-10-09 21:19:25.407687 +00:00'
      ),
      (
          'RECAPTCHA.SITE_KEY',
          '',
          'Google reCAPTCHA public site key',
          false,
          '11111111-1111-1111-1111-111111111111',
          '2026-10-24 23:56:52.008154 +00:00',
          '2026-10-24 23:56:52.008154 +00:00'
      ),
      (
          'RECAPTCHA.SECRET_KEY',
          '',
          'Google reCAPTCHA secret key',
          true,
          '11111111-1111-1111-1111-111111111111',
          '2026-10-24 23:56:52.008154 +00:00',
          '2026-10-24 23:56:52.008154 +00:00'
      ),
      (
          'RECAPTCHA.MIN_SCORE',
          '0.5',
          'v3 score threshold (0.0–1.0)',
          false,
          '11111111-1111-1111-1111-111111111111',
          '2026-10-24 23:56:52.008154 +00:00',
          '2026-10-24 23:56:52.008154 +00:00'
      )
    ON CONFLICT (setting_key) DO UPDATE SET
    setting_value = EXCLUDED.setting_value,
                                     description   = EXCLUDED.description,
                                     is_sensitive  = EXCLUDED.is_sensitive,
                                     updated_by    = EXCLUDED.updated_by,
                                     updated_at    = EXCLUDED.updated_at;