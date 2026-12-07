-- Segundo factor TOTP. El secreto va cifrado (AES-GCM); los códigos de recuperación, como hashes
-- SHA-256 separados por coma (se gasta uno quitándolo de la lista). totp_last_step evita reusar un código.
ALTER TABLE users ADD COLUMN totp_secret TEXT;
ALTER TABLE users ADD COLUMN totp_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN totp_last_step BIGINT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN totp_recovery_hashes TEXT;
