CREATE TABLE affiliate_clicks (
    id UUID PRIMARY KEY,
    participation_id BIGINT NOT NULL REFERENCES affiliate_participations(id),
    ip_hash VARCHAR(64) NOT NULL CHECK (ip_hash ~ '^[0-9a-f]{64}$'),
    billable BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_affiliate_clicks_dedup
    ON affiliate_clicks(participation_id, ip_hash, created_at) WHERE billable = TRUE;
