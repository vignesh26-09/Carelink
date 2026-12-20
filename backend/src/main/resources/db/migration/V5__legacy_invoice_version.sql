ALTER TABLE care_invoices ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE care_invoices ADD CONSTRAINT care_invoice_status_check
    CHECK (status IN ('DRAFT','ISSUED','ACCEPTED','DEMO_PAID','PAID','VOID','REFUNDED'));
