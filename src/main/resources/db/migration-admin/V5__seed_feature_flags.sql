-- ============================================================================
-- V5__seed_feature_flags.sql
--
-- Seeds platform_settings with system defaults.
--
-- All updated_by values are NULL because these are system seeds, not
-- user-driven updates. The original migration referenced platform_admin
-- UUIDs (1111…/3333…) that do not exist in a fresh database, causing an
-- FK violation. NULL is the correct value — matches how the RECAPTCHA
-- rows already use NULL and how "system-initialized settings" should be
-- attributed.
-- ============================================================================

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
          NULL,
          '2026-10-09 21:19:25.407687 +00:00',
          '2026-10-09 21:19:25.407687 +00:00'
      ),
      (
          'BILLING.DEFAULT_CURRENCY',
          'NGN',
          'Default currency for new subscriptions',
          false,
          NULL,
          '2026-10-09 21:19:25.407687 +00:00',
          '2026-10-09 21:19:25.407687 +00:00'
      ),
      (
          'INTEGRATIONS.PAYSTACK.SECRET_KEY',
          'REMOVED_TEST_PLACEHOLDER',
          'Paystack secret key (never logged)',
          true,
          NULL,
          '2026-10-09 21:19:25.407687 +00:00',
          '2026-10-09 21:19:25.407687 +00:00'
      ),
      (
          'RECAPTCHA.SITE_KEY',
          '',
          'Google reCAPTCHA public site key',
          false,
          NULL,
          '2026-10-24 23:56:52.008154 +00:00',
          '2026-10-24 23:56:52.008154 +00:00'
      ),
      (
          'RECAPTCHA.SECRET_KEY',
          '',
          'Google reCAPTCHA secret key',
          true,
          NULL,
          '2026-10-24 23:56:52.008154 +00:00',
          '2026-10-24 23:56:52.008154 +00:00'
      ),
      (
          'RECAPTCHA.MIN_SCORE',
          '0.5',
          'v3 score threshold (0.0–1.0)',
          false,
          NULL,
          '2026-10-24 23:56:52.008154 +00:00',
          '2026-10-24 23:56:52.008154 +00:00'
      )
    ON CONFLICT (setting_key) DO UPDATE SET
    setting_value = EXCLUDED.setting_value,
                                     description   = EXCLUDED.description,
                                     is_sensitive  = EXCLUDED.is_sensitive,
                                     updated_by    = EXCLUDED.updated_by,
                                     updated_at    = EXCLUDED.updated_at;