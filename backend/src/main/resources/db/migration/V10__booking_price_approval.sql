-- V10: two-way customer approval for the provider-set agreed price.
-- All columns are nullable so existing rows stay valid (null = no price yet, or legacy priced rows).
ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS agreed_price_status character varying(20),
    ADD COLUMN IF NOT EXISTS price_decline_reason character varying(300),
    ADD COLUMN IF NOT EXISTS price_responded_at timestamp(6) with time zone;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'bookings_agreed_price_status_check'
          AND conrelid = 'public.bookings'::regclass
    ) THEN
        ALTER TABLE public.bookings
            ADD CONSTRAINT bookings_agreed_price_status_check
            CHECK (agreed_price_status IS NULL OR agreed_price_status IN ('PENDING', 'APPROVED', 'DECLINED'));
    END IF;
END $$;

COMMENT ON COLUMN public.bookings.agreed_price_status IS
    'Customer decision on agreed_price: PENDING, APPROVED or DECLINED; null when no price is set yet.';
COMMENT ON COLUMN public.bookings.price_decline_reason IS
    'Optional short reason the customer gave when declining the agreed price.';
COMMENT ON COLUMN public.bookings.price_responded_at IS
    'When the customer last approved or declined the agreed price.';
