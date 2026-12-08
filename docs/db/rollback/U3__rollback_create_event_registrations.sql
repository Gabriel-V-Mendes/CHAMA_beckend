-- Reversão manual de V3__create_event_registrations.sql
-- Pré-requisito: executar U5__rollback_security_and_integrity_hardening.sql antes deste script
-- (V5 substitui o índice de event_registrations por idx_event_registrations_event_status).

DROP TABLE IF EXISTS event_registrations;
