-- Hardening de integridade e índices portáveis entre PostgreSQL e H2 (Revisão 100% / Specs 03 & 06)

-- Garante no banco que o prazo de inscrição nunca seja posterior ao início do evento
ALTER TABLE events
    ADD CONSTRAINT chk_events_registration_closes_before_start
    CHECK (registration_closes_at IS NULL OR registration_closes_at <= starts_at);

-- Garante formato normalizado de UF (2 caracteres em maiúsculas) de forma portável PostgreSQL/H2
ALTER TABLE events
    ADD CONSTRAINT chk_events_state_uf_format
    CHECK (state_uf IS NULL OR (CHAR_LENGTH(state_uf) = 2 AND state_uf = UPPER(state_uf)));

-- Índice explícito em users(city) conforme Spec 03 (idx_users_state_uf_city não atende filtro isolado por city)
CREATE INDEX idx_users_city ON users (city);

-- Substitui índice redundante (já coberto pelo prefixo de uq_event_registrations_event_user) por índice composto
-- otimizado para a contagem de vagas confirmadas (countByEventIdAndStatus)
DROP INDEX IF EXISTS idx_event_registrations_event_id;
CREATE INDEX idx_event_registrations_event_status ON event_registrations (event_id, status);
