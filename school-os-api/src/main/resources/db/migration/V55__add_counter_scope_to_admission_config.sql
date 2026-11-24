-- V55: Add counterScope field to admission config in organization branding config
-- This migration adds the counterScope field to existing organizations' brandingConfig
-- to support both GLOBAL (default) and BRANCH scoped admission number sequences.

-- Update organizations in school_db that have brandingConfig with admissionConfig
-- but missing counterScope field. Default to 'GLOBAL' for backward compatibility.

UPDATE organizations
SET branding_config = jsonb_set(
    COALESCE(branding_config, '{}'::jsonb),
    '{admissionConfig, counterScope}',
    '"GLOBAL"',
    true  -- create if missing
)
WHERE branding_config IS NOT NULL
  AND (branding_config->'admissionConfig') IS NOT NULL
  AND (branding_config->'admissionConfig'->>'counterScope') IS NULL;

-- Also ensure currentSequenceCounter and lastSequenceYear are properly typed
-- For existing configs with integer counters, they remain as integers (GLOBAL scope)
-- For new BRANCH scope configs, the application will store them as objects/maps