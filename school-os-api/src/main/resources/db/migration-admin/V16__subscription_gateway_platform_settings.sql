-- Subscription payment gateway configuration, editable from Platform Properties.
-- Values are optional: when blank the backend falls back to the matching .env key.
-- Secret keys are encrypted at rest by PlatformSettingManagerService.

INSERT INTO platform_settings (setting_key, setting_value, description, is_sensitive)
VALUES ('SUBSCRIPTION.PAYMENT_PROVIDER', NULL,
        'Default subscription payment provider code (MANUAL or PAYSTACK).', FALSE),
       ('SUBSCRIPTION.PAYSTACK.SECRET_KEY', NULL,
        'Paystack secret key for subscription checkouts. Leave blank to keep the current key.', TRUE),
       ('SUBSCRIPTION.PAYSTACK.WEBHOOK_SECRET', NULL,
        'Paystack webhook secret for subscription events. Leave blank to keep the current key.', TRUE),
       ('SUBSCRIPTION.PAYMENT.CALLBACK_URL', NULL,
        'URL Paystack redirects to after a subscription checkout.', FALSE),
       ('SUBSCRIPTION.PAYMENT.RETURN_URL', NULL,
        'URL shown to the school after checkout completes.', FALSE),
       ('SUBSCRIPTION.PAYSTACK.INITIALIZE_URL', NULL,
        'Optional override for the Paystack transaction initialize URL.', FALSE),
       ('SUBSCRIPTION.PAYSTACK.VERIFY_URL', NULL,
        'Optional override for the Paystack transaction verify URL.', FALSE)
ON CONFLICT (setting_key) DO NOTHING;
