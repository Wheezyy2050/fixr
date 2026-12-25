-- Batch E9: cancellation actor + reschedule columns (additive only).
--
-- No existing table or column is altered or dropped, so applied migrations
-- V1-V11 stay untouched and spring.jpa.hibernate.ddl-auto=validate keeps
-- passing. Naming and types follow V1__baseline.sql: bigint ids, character
-- varying columns, timestamp(6) with time zone for instants.

ALTER TABLE public.bookings
    ADD COLUMN cancelled_by character varying(20),
    ADD COLUMN reschedule_requested_for timestamp(6) with time zone,
    ADD COLUMN reschedule_note character varying(500),
    ADD COLUMN reschedule_requested_at timestamp(6) with time zone,
    ADD COLUMN reschedule_status character varying(20),
    ADD COLUMN reschedule_responded_at timestamp(6) with time zone;

COMMENT ON COLUMN public.bookings.cancelled_by IS
    'Actor role that cancelled the booking: CUSTOMER or PROVIDER (Batch E9).';

COMMENT ON COLUMN public.bookings.reschedule_status IS
    'Reschedule confirmation state: PENDING, APPROVED or DECLINED (Batch E9).';
