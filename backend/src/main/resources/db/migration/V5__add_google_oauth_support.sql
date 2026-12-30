ALTER TABLE users
    MODIFY COLUMN mobile_number VARCHAR(20) NULL,
    MODIFY COLUMN password_hash VARCHAR(255) NULL,
    ADD COLUMN email VARCHAR(255) NULL AFTER mobile_number,
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE AFTER mobile_verified,
    ADD COLUMN google_sub VARCHAR(255) NULL AFTER email_verified,
    ADD COLUMN auth_provider VARCHAR(30) NOT NULL DEFAULT 'LOCAL' AFTER google_sub,
    ADD COLUMN avatar_url VARCHAR(512) NULL AFTER auth_provider,
    ADD CONSTRAINT chk_users_auth_provider CHECK (auth_provider IN ('LOCAL', 'GOOGLE', 'LOCAL_AND_GOOGLE')),
    ADD CONSTRAINT uq_users_google_sub_role UNIQUE (google_sub, role),
    ADD CONSTRAINT uq_users_email_role UNIQUE (email, role);
