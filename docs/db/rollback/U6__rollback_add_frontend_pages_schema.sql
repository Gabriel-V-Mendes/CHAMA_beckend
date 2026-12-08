-- Rollback manual da migração V6__add_frontend_pages_schema.sql
-- Pré-requisito: executar U7__rollback_seed_initial_chama_content.sql antes deste script.
-- ATENÇÃO: remove todas as tabelas das páginas institucionais, contato e quizzes (operação destrutiva).

DROP TABLE IF EXISTS legal_documents;
DROP TABLE IF EXISTS faq_items;
DROP TABLE IF EXISTS support_resources;
DROP TABLE IF EXISTS partners;
DROP TABLE IF EXISTS stories;

DROP TABLE IF EXISTS quiz_attempts;
DROP TABLE IF EXISTS quiz_options;
DROP TABLE IF EXISTS quiz_questions;
DROP TABLE IF EXISTS quiz_tracks;
DROP TABLE IF EXISTS quizzes;

DROP TABLE IF EXISTS contact_messages;

ALTER TABLE users DROP COLUMN IF EXISTS avatar_url;
ALTER TABLE events DROP COLUMN IF EXISTS cover_image_url;

-- Antes de reverter chk_events_category, assegure que não existam registros com category = 'IDEATHON'.
ALTER TABLE events DROP CONSTRAINT IF EXISTS chk_events_category;
ALTER TABLE events
    ADD CONSTRAINT chk_events_category
    CHECK (category IN ('WORKSHOP', 'PALESTRA', 'HACKATHON', 'MENTORIA', 'VISITA_TECNICA', 'FEIRA', 'OUTRO'));
