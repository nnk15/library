ALTER TABLE users
    ADD COLUMN email_verified_at TIMESTAMPTZ,
    ADD COLUMN email_verification_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN google_subject VARCHAR(255) UNIQUE,
    ADD CONSTRAINT ck_users_google_reader CHECK (google_subject IS NULL OR role = 'reader');

CREATE TABLE auth_email_tokens (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    purpose VARCHAR(16) NOT NULL CHECK (purpose IN ('verify_email', 'reset_password')),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    auth_revision BIGINT NOT NULL,
    PRIMARY KEY (user_id, purpose)
);

CREATE INDEX ix_auth_email_tokens_expires_at ON auth_email_tokens (expires_at);

CREATE TABLE auth_google_states (
    state_hash VARCHAR(64) PRIMARY KEY,
    session_hash VARCHAR(64) NOT NULL,
    nonce VARCHAR(43) NOT NULL,
    code_verifier VARCHAR(43) NOT NULL,
    next_path TEXT NOT NULL,
    link_user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    link_auth_revision BIGINT,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_google_state_link_revision CHECK ((link_user_id IS NULL) = (link_auth_revision IS NULL))
);

CREATE INDEX ix_auth_google_states_expires_at ON auth_google_states (expires_at);
