-- V3: multi-trade provider profiles.
--
-- provider_profiles.trade stays exactly as it is: it is the provider's primary
-- trade and keeps every old query, CHECK constraint and API client working.
-- provider_trades holds the full set (one row per provider + trade) and marks
-- exactly one row per provider as primary.
--
-- Types and naming follow V1__baseline.sql: bigint ids/foreign keys,
-- character varying columns, and a CHECK constraint listing the same trades as
-- jobs_trade_check / provider_profiles_trade_check (including CLEANER).

CREATE TABLE public.provider_trades (
    provider_id bigint NOT NULL,
    trade character varying(255) NOT NULL,
    is_primary boolean DEFAULT false NOT NULL,
    CONSTRAINT provider_trades_trade_check CHECK (((trade)::text = ANY ((ARRAY['PLUMBER'::character varying, 'ELECTRICIAN'::character varying, 'CARPENTER'::character varying, 'PAINTER'::character varying, 'MECHANIC'::character varying, 'HANDYMAN'::character varying, 'CLEANER'::character varying, 'LOCKSMITH'::character varying, 'GARDENER'::character varying])::text[])))
);

ALTER TABLE ONLY public.provider_trades
    ADD CONSTRAINT provider_trades_pkey PRIMARY KEY (provider_id, trade);

-- Provider discovery filters by trade, so that lookup gets its own index.
CREATE INDEX idx_provider_trades_trade ON public.provider_trades USING btree (trade);

-- A provider has one primary trade, so `trade` on the profile is unambiguous.
CREATE UNIQUE INDEX uk_provider_trades_primary ON public.provider_trades USING btree (provider_id) WHERE is_primary;

ALTER TABLE ONLY public.provider_trades
    ADD CONSTRAINT fk_provider_trades_provider_id FOREIGN KEY (provider_id) REFERENCES public.provider_profiles(id) ON DELETE CASCADE;

-- Backfill: every existing provider keeps their current trade and it becomes
-- the primary. ON CONFLICT makes this safe to replay.
INSERT INTO public.provider_trades (provider_id, trade, is_primary)
SELECT p.id,
       p.trade,
       NOT EXISTS (
           SELECT 1
           FROM public.provider_trades existing_primary
           WHERE existing_primary.provider_id = p.id
             AND existing_primary.is_primary
       )
FROM public.provider_profiles p
WHERE p.trade IS NOT NULL
ON CONFLICT (provider_id, trade) DO NOTHING;

-- If a provider somehow already has rows but none marked primary, promote the
-- row that matches the legacy column. The NOT EXISTS guard keeps the partial
-- unique index happy.
UPDATE public.provider_trades pt
SET is_primary = TRUE
FROM public.provider_profiles p
WHERE pt.provider_id = p.id
  AND pt.trade = p.trade
  AND NOT EXISTS (
      SELECT 1
      FROM public.provider_trades existing_primary
      WHERE existing_primary.provider_id = pt.provider_id
        AND existing_primary.is_primary
  );
