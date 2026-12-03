-- Reversão manual da V4__add_user_profile_fields.sql (executar apenas se necessário reverter a V4)
-- Pré-requisito: executar U5__rollback_security_and_integrity_hardening.sql antes deste script.
-- Atenção: antes de restaurar NOT NULL em terms_version e terms_accepted_at, trate ou remova contas
-- criadas via POST /api/v1/users que ainda possuam esses campos nulos.

DROP INDEX IF EXISTS idx_users_state_uf_city;

ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_users_xp_total;

ALTER TABLE users DROP COLUMN IF EXISTS email_verified_at;
ALTER TABLE users DROP COLUMN IF EXISTS xp_total;
ALTER TABLE users DROP COLUMN IF EXISTS state_uf;
ALTER TABLE users DROP COLUMN IF EXISTS city;
ALTER TABLE users DROP COLUMN IF EXISTS bio;
ALTER TABLE users DROP COLUMN IF EXISTS full_name;

ALTER TABLE users ALTER COLUMN terms_version SET NOT NULL;
ALTER TABLE users ALTER COLUMN terms_accepted_at SET NOT NULL;
