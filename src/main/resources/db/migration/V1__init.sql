CREATE TABLE endpoints (
    id          UUID PRIMARY KEY,
    url         TEXT        NOT NULL,
    secret      TEXT        NOT NULL,
    description TEXT,
    active      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE events (
    id              UUID PRIMARY KEY,
    idempotency_key TEXT        NOT NULL UNIQUE,   -- dedupes retried POST /events
    type            TEXT        NOT NULL,
    payload         JSONB       NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE deliveries (
    id              UUID PRIMARY KEY,
    event_id        UUID        NOT NULL REFERENCES events(id),
    endpoint_id     UUID        NOT NULL REFERENCES endpoints(id),
    status          TEXT        NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'IN_FLIGHT', 'SUCCEEDED', 'DEAD')),
    attempt_count   INT         NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at       TIMESTAMPTZ,                   -- for crash recovery of IN_FLIGHT rows
    last_error      TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (event_id, endpoint_id)
);

-- The worker's hot query only ever looks at PENDING rows, so index just those.
CREATE INDEX idx_deliveries_claimable
    ON deliveries (next_attempt_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_deliveries_status ON deliveries (status);

CREATE TABLE delivery_attempts (
    id           BIGSERIAL PRIMARY KEY,
    delivery_id  UUID        NOT NULL REFERENCES deliveries(id),
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    status_code  INT,                              -- NULL if the request never completed
    latency_ms   INT,
    error        TEXT
);

CREATE INDEX idx_attempts_delivery ON delivery_attempts (delivery_id, attempted_at);