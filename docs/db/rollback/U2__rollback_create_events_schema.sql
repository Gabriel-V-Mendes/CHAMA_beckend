-- Reversão manual da V2__create_events_schema.sql
-- Pré-requisito: executar U5 e U3__rollback_create_event_registrations.sql antes deste script
-- (event_registrations possui FK para events.id).

DROP TABLE IF EXISTS events;
