-- V8: keep the provider-agreed job price distinct from the original itemized quote.
ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS agreed_price numeric(12,2),
    ADD COLUMN IF NOT EXISTS agreed_price_note character varying(200);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'bookings_agreed_price_check'
          AND conrelid = 'public.bookings'::regclass
    ) THEN
        ALTER TABLE public.bookings
            ADD CONSTRAINT bookings_agreed_price_check
            CHECK (agreed_price IS NULL OR (agreed_price > 0 AND agreed_price <= 9999999999.99));
    END IF;
END $$;

COMMENT ON COLUMN public.bookings.agreed_price IS
    'Current agreed job price in Rand, set or updated by the assigned provider before completion.';
COMMENT ON COLUMN public.bookings.agreed_price_note IS
    'Optional provider note explaining the agreed price.';
