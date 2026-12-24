-- V9: tie new customer ratings to the completed booking they describe.
-- Existing reviews remain valid legacy ratings with a NULL booking_id.
ALTER TABLE public.provider_reviews
    ADD COLUMN booking_id bigint;

ALTER TABLE public.provider_reviews
    ADD CONSTRAINT provider_reviews_booking_id_fkey
        FOREIGN KEY (booking_id) REFERENCES public.bookings (id),
    ADD CONSTRAINT provider_reviews_booking_id_key UNIQUE (booking_id);
