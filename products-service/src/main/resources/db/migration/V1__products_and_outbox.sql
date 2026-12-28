CREATE TABLE products (
    code VARCHAR(40) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    type VARCHAR(30) NOT NULL CHECK (type IN ('SAVINGS_ACCOUNT','CHECKING_ACCOUNT','CDT','CREDIT_CARD','CONSUMER_LOAN')),
    description VARCHAR(1000) NOT NULL,
    annual_rate NUMERIC(7,4) NOT NULL CHECK (annual_rate BETWEEN 0 AND 100),
    minimum_amount NUMERIC(18,2) NOT NULL CHECK (minimum_amount >= 0),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('COP','USD')),
    status VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE','INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT valid_usd_product CHECK (currency <> 'USD' OR type IN ('SAVINGS_ACCOUNT','CDT'))
);
CREATE INDEX products_catalog_idx ON products(status, type, annual_rate);
CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    sent_at TIMESTAMPTZ
);
CREATE INDEX outbox_pending_idx ON outbox_events(created_at) WHERE sent_at IS NULL;
