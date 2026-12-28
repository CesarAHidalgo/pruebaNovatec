CREATE TABLE applications (
    id UUID PRIMARY KEY,
    customer_document VARCHAR(30) NOT NULL,
    product_code VARCHAR(40) NOT NULL,
    initial_amount NUMERIC(18,2) NOT NULL CHECK (initial_amount >= 0),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('COP','USD')),
    product_version BIGINT,
    status VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    rejection_reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT rejection_has_reason CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL)),
    CONSTRAINT validated_product_version CHECK (status = 'REJECTED' OR product_version IS NOT NULL)
);
CREATE UNIQUE INDEX one_pending_application_idx ON applications(customer_document, product_code) WHERE status = 'PENDING';
CREATE INDEX applications_customer_idx ON applications(customer_document, created_at DESC);
CREATE INDEX applications_pending_product_idx ON applications(product_code, product_version) WHERE status = 'PENDING';
CREATE TABLE product_lifecycle (
    product_code VARCHAR(40) PRIMARY KEY,
    last_deactivated_version BIGINT NOT NULL DEFAULT -1
);
