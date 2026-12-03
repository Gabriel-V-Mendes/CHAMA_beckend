-- Reversão manual da V1__init_auth_and_users_schema.sql (executar apenas se necessário reverter a V1)
-- Pré-requisito: executar U5, U4, U3 e U2 antes deste script (events e event_registrations possuem FKs para users.id).

DROP TABLE IF EXISTS refresh_tokens;
DROP TABLE IF EXISTS student_profiles;
DROP TABLE IF EXISTS users;
