UPDATE public.platform_settings
SET setting_value = '',
    updated_at = CURRENT_TIMESTAMP
WHERE setting_key IN ('RECAPTCHA.SITE_KEY', 'RECAPTCHA.SECRET_KEY');
