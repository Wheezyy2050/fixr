-- V5: per-trade provider verification, private document vault and pre-check rows.
--
-- Types and naming follow V1__baseline.sql: bigint ids/foreign keys,
-- character varying columns, and timestamp(6) with time zone for instants.
-- provider_trades is the source of truth for a provider's trades (V3), so the
-- verification state lives on that row: one credential outcome per trade.

-- ---------------------------------------------------------------------------
-- 1. Per-trade verification columns on provider_trades
-- ---------------------------------------------------------------------------

ALTER TABLE public.provider_trades
    ADD COLUMN verification_status character varying(255) NOT NULL DEFAULT 'UNVERIFIED',
    ADD COLUMN reg_number_normalized character varying(255),
    ADD COLUMN license_expires_at date,
    ADD COLUMN review_note text,
    ADD COLUMN verified_by bigint,
    ADD COLUMN verified_at timestamp(6) with time zone;

ALTER TABLE public.provider_trades
    ADD CONSTRAINT provider_trades_verification_status_check
    CHECK (((verification_status)::text = ANY ((ARRAY['UNVERIFIED'::character varying, 'PENDING'::character varying, 'VERIFIED'::character varying, 'CHANGES_REQUESTED'::character varying, 'REJECTED'::character varying])::text[])));

-- Admin audit trail for the decision, matching disputes.resolved_by.
ALTER TABLE ONLY public.provider_trades
    ADD CONSTRAINT fk_provider_trades_verified_by
    FOREIGN KEY (verified_by) REFERENCES public.users(id);

-- One registration number may only be VERIFIED once per trade, across all
-- accounts. PENDING/UNVERIFIED rows are deliberately outside the index.
CREATE UNIQUE INDEX uk_provider_trades_verified_reg_number
    ON public.provider_trades USING btree (trade, reg_number_normalized)
    WHERE verification_status = 'VERIFIED'::character varying
      AND reg_number_normalized IS NOT NULL;

-- Cautious backfill: never invent verification. The legacy flag was
-- account-wide (provider_profiles.verified), while verification is now per
-- trade, so it carries over to the primary trade only. Every other trade stays
-- UNVERIFIED and must be reviewed on its own.
UPDATE public.provider_trades pt
SET verification_status = 'VERIFIED',
    verified_at = COALESCE(p.verified_at, now())
FROM public.provider_profiles p
WHERE pt.provider_id = p.id
  AND pt.is_primary
  AND p.verified
  AND pt.verification_status = 'UNVERIFIED';

-- ---------------------------------------------------------------------------
-- 2. Free the verification_documents name for the private vault
-- ---------------------------------------------------------------------------
-- V1's verification_documents is the legacy per-account request file list
-- (@ElementCollection on VerificationRequest). The vault below takes that
-- name, so the legacy table and its identity sequence are renamed first,
-- exactly like V2 renamed job_photos to job_photos_legacy. The legacy request
-- flow keeps working against verification_documents_legacy.

ALTER TABLE public.verification_documents RENAME TO verification_documents_legacy;
ALTER SEQUENCE public.verification_documents_id_seq RENAME TO verification_documents_legacy_id_seq;

-- ---------------------------------------------------------------------------
-- 3. Private credential vault metadata
-- ---------------------------------------------------------------------------

CREATE TABLE public.verification_documents (
    id bigint NOT NULL,
    provider_id bigint NOT NULL,
    trade character varying(255),
    doc_type character varying(255) NOT NULL,
    storage_key character varying(255) NOT NULL,
    original_filename character varying(255) NOT NULL,
    content_type character varying(255) NOT NULL,
    size_bytes bigint NOT NULL,
    sha256_hash character varying(64) NOT NULL,
    submitted_reg_number character varying(255),
    submitted_expires_at date,
    status character varying(255) NOT NULL DEFAULT 'ACTIVE',
    uploaded_at timestamp(6) with time zone NOT NULL,
    purged_at timestamp(6) with time zone,
    CONSTRAINT verification_documents_doc_type_check CHECK (((doc_type)::text = ANY ((ARRAY['GOV_ID'::character varying, 'PLUMBER_REGISTRATION'::character varying, 'ELECTRICAL_LICENCE'::character varying, 'TRADE_CERTIFICATE'::character varying, 'PROOF_OF_ADDRESS'::character varying, 'WORK_SAMPLE'::character varying])::text[]))),
    CONSTRAINT verification_documents_doc_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'PURGED'::character varying])::text[]))),
    CONSTRAINT verification_documents_trade_check CHECK (trade IS NULL OR ((trade)::text = ANY ((ARRAY['PLUMBER'::character varying, 'ELECTRICIAN'::character varying, 'CARPENTER'::character varying, 'PAINTER'::character varying, 'MECHANIC'::character varying, 'HANDYMAN'::character varying, 'CLEANER'::character varying, 'LOCKSMITH'::character varying, 'GARDENER'::character varying])::text[]))),
    CONSTRAINT verification_documents_storage_key_key UNIQUE (storage_key)
);

ALTER TABLE public.verification_documents ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.verification_documents_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE ONLY public.verification_documents
    ADD CONSTRAINT verification_documents_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.verification_documents
    ADD CONSTRAINT fk_verification_documents_provider_id
    FOREIGN KEY (provider_id) REFERENCES public.provider_profiles(id) ON DELETE CASCADE;

-- Cross-account duplicate detection hashes every uploaded file.
CREATE INDEX idx_verification_documents_sha256
    ON public.verification_documents USING btree (sha256_hash);

-- Owner dashboard and per-trade admin detail.
CREATE INDEX idx_verification_documents_provider_trade
    ON public.verification_documents USING btree (provider_id, trade);

-- ---------------------------------------------------------------------------
-- 4. Pre-check rows (Batch E7 fills these with a real engine)
-- ---------------------------------------------------------------------------

CREATE TABLE public.verification_checks (
    id bigint NOT NULL,
    document_id bigint NOT NULL,
    engine_name character varying(255) NOT NULL,
    status character varying(255) NOT NULL,
    doc_type_detected character varying(255),
    matches_requested_trade boolean,
    extracted_name character varying(255),
    registration_number character varying(255),
    issuer character varying(255),
    expiry_date date,
    is_readable boolean,
    tampering_red_flags text,
    confidence numeric(4,3),
    summary_for_admin text,
    model_version character varying(255),
    prompt_version character varying(255),
    created_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT verification_checks_status_check CHECK (((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'ANALYZED'::character varying, 'FAILED'::character varying, 'SKIPPED'::character varying])::text[])))
);

ALTER TABLE public.verification_checks ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.verification_checks_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE ONLY public.verification_checks
    ADD CONSTRAINT verification_checks_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.verification_checks
    ADD CONSTRAINT fk_verification_checks_document_id
    FOREIGN KEY (document_id) REFERENCES public.verification_documents(id) ON DELETE CASCADE;

CREATE INDEX idx_verification_checks_document_id
    ON public.verification_checks USING btree (document_id);
