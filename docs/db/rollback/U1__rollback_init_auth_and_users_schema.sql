-- Reversão manual da V1__init_auth_and_users_schema.sql (executar apenas se necessário reverter a V1)
-- ATENÇÃO: operação destrutiva e irreversível de todas as contas e perfis de estudantes.
-- Pré-requisito: executar na ordem reversa U9, U8, U7, U6, U5, U4, U3 e U2 antes deste script
-- (repository_collaborators, partner_companies, quiz_attempts, events e event_registrations possuem FKs para users.id).

DROP TABLE IF EXISTS refresh_tokens;
DROP TABLE IF EXISTS student_profiles;
DROP TABLE IF EXISTS users;
