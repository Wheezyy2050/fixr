-- V7: optional WhatsApp number on provider profiles.
--
-- A South African mobile number, stored as international digits only (no `+`,
-- spaces or dashes), e.g. `27821234567`. Nullable so a provider can clear it.
-- The column is deliberately not `NOT NULL`: existing providers keep working
-- without one, and the WhatsApp button stays hidden until a number is added.

ALTER TABLE public.provider_profiles
    ADD COLUMN IF NOT EXISTS whatsapp_number character varying(20);

COMMENT ON COLUMN public.provider_profiles.whatsapp_number IS
    'Provider WhatsApp number, international digits only (e.g. 27821234567). Nullable.';
