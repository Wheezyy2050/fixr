-- V6: itemized quote scope, rough duration, and the dispute-reason width fix.
--
-- Scope and duration live on bookings: a quote and the booking it becomes are
-- the same row, so the agreed scope needs no second table. Included/excluded
-- items are stored as newline-separated text and normalized by the service
-- (max 15 items, 120 characters each). estimated_duration_minutes is the rough
-- job duration in minutes (max 24 hours).
--
-- bookings.dispute_reason was character varying(500) while the dispute API
-- accepts reasons of up to 1000 characters (disputes.reason is text). A long
-- reason therefore failed the booking update with a data-integrity error that
-- surfaced as a generic 500. The DO block widens the column only when it is
-- still narrower than the API allows.

ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS included_items text,
    ADD COLUMN IF NOT EXISTS excluded_items text,
    ADD COLUMN IF NOT EXISTS estimated_duration_minutes integer;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'bookings_estimated_duration_minutes_check'
          AND conrelid = 'public.bookings'::regclass
    ) THEN
        ALTER TABLE public.bookings
            ADD CONSTRAINT bookings_estimated_duration_minutes_check
            CHECK (estimated_duration_minutes IS NULL
                   OR (estimated_duration_minutes > 0 AND estimated_duration_minutes <= 1440));
    END IF;
END $$;

DO $$
DECLARE
    current_length integer;
BEGIN
    SELECT character_maximum_length
    INTO current_length
    FROM information_schema.columns
    WHERE table_schema = 'public'
      AND table_name = 'bookings'
      AND column_name = 'dispute_reason';

    IF current_length IS NOT NULL AND current_length < 1000 THEN
        ALTER TABLE public.bookings
            ALTER COLUMN dispute_reason TYPE character varying(1000);
    END IF;
END $$;

-- The one-open-dispute guard is what the service relies on; keep it present
-- even if an older database lost the partial index.
CREATE UNIQUE INDEX IF NOT EXISTS uk_disputes_one_open_per_booking
    ON public.disputes USING btree (booking_id)
    WHERE status = 'OPEN'::character varying;

-- Keep the dispute foreign keys pointing at the tables the entity maps. A
-- database whose disputes table was once created by Hibernate could have a
-- key aimed at the wrong table, which turns every open into a server error.
DO $$
DECLARE
    target text;
BEGIN
    SELECT c.confrelid::regclass::text
    INTO target
    FROM pg_constraint c
    WHERE c.conname = 'fk_disputes_booking_id'
      AND c.conrelid = 'public.disputes'::regclass;

    IF target IS NOT NULL AND target NOT IN ('bookings', 'public.bookings') THEN
        ALTER TABLE public.disputes DROP CONSTRAINT fk_disputes_booking_id;
        ALTER TABLE public.disputes
            ADD CONSTRAINT fk_disputes_booking_id
            FOREIGN KEY (booking_id) REFERENCES public.bookings(id);
    END IF;

    SELECT c.confrelid::regclass::text
    INTO target
    FROM pg_constraint c
    WHERE c.conname = 'fk_disputes_opened_by'
      AND c.conrelid = 'public.disputes'::regclass;

    IF target IS NOT NULL AND target NOT IN ('users', 'public.users') THEN
        ALTER TABLE public.disputes DROP CONSTRAINT fk_disputes_opened_by;
        ALTER TABLE public.disputes
            ADD CONSTRAINT fk_disputes_opened_by
            FOREIGN KEY (opened_by) REFERENCES public.users(id);
    END IF;
END $$;
