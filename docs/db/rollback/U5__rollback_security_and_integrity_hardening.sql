-- Reversão manual da V5__security_and_integrity_hardening.sql (executar apenas se necessário reverter a V5)

DROP INDEX IF EXISTS idx_event_registrations_event_status;
CREATE INDEX IF NOT EXISTS idx_event_registrations_event_id ON event_registrations (event_id);

DROP INDEX IF EXISTS idx_users_city;

ALTER TABLE events DROP CONSTRAINT IF EXISTS chk_events_state_uf_format;
ALTER TABLE events DROP CONSTRAINT IF EXISTS chk_events_registration_closes_before_start;
