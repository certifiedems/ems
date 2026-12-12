-- src/main/resources/db/migration/V40__create_certification_fee_policies.sql
-- Let an administrator set the exam fee per certification level, and run an
-- offer price for a limited time.
--
-- The fee was a constant in PaymentServiceImpl (L1 999, L2 1999, L3 2499 INR).
-- No row still means exactly that fee, so this migration changes nothing for
-- candidates until an administrator saves.
--
-- The amount a payment is charged is fixed on the payment row when it is opened,
-- so neither a fee change nor an offer ending ever alters a payment already made.
CREATE TABLE IF NOT EXISTS certification_fee_policies (
    id                  BIGSERIAL PRIMARY KEY,
    certification_level VARCHAR(10)    NOT NULL,
    -- The regular fee, charged whenever no offer is running.
    base_fee            NUMERIC(12, 2) NOT NULL,
    -- The offer price. NULL means no offer; the label and window go with it.
    offer_fee           NUMERIC(12, 2),
    offer_label         VARCHAR(80),
    -- Either bound may be NULL: no start means "from now", no end means "until removed".
    offer_starts_at     TIMESTAMPTZ,
    offer_ends_at       TIMESTAMPTZ,
    version             BIGINT         NOT NULL DEFAULT 0,
    created_by          VARCHAR(100)   NOT NULL,
    created_date        TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_date        TIMESTAMPTZ,
    CONSTRAINT uq_certification_fee_policies_level UNIQUE (certification_level),
    CONSTRAINT chk_certification_fee_policies_level CHECK (certification_level IN ('L1', 'L2', 'L3')),
    -- The same bounds ExamFeePolicyRequest validates. Razorpay will not open an
    -- order below 1 INR, so a free exam is not something this table can express.
    CONSTRAINT chk_certification_fee_policies_base CHECK (base_fee >= 1),
    CONSTRAINT chk_certification_fee_policies_offer CHECK (offer_fee IS NULL OR (offer_fee >= 1 AND offer_fee < base_fee)),
    CONSTRAINT chk_certification_fee_policies_window CHECK (
        offer_starts_at IS NULL OR offer_ends_at IS NULL OR offer_ends_at > offer_starts_at)
);

COMMENT ON TABLE certification_fee_policies IS
'Exam fee per certification level, with an optional time-boxed offer price. No row means the built-in fee.';
