-- Rollback manual da migração V9__add_repository_collaborators_admin_access.sql
-- Pré-requisito: primeiro script da cadeia reversa (executar antes de U8..U1).
-- ATENÇÃO: remove a allowlist de colaboradores oficiais do repositório e desvincula flags em users.

DROP INDEX IF EXISTS idx_users_is_repo_collaborator;

ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_users_repo_collaborator_integrity;
ALTER TABLE users DROP CONSTRAINT IF EXISTS fk_users_repository_collaborator;
ALTER TABLE users DROP CONSTRAINT IF EXISTS uk_users_github_username;
ALTER TABLE users DROP CONSTRAINT IF EXISTS uk_users_github_user_id;

ALTER TABLE users DROP COLUMN IF EXISTS github_username;
ALTER TABLE users DROP COLUMN IF EXISTS github_user_id;
ALTER TABLE users DROP COLUMN IF EXISTS is_repo_collaborator;

DROP INDEX IF EXISTS idx_repo_collaborators_active;
DROP INDEX IF EXISTS idx_repo_collaborators_username;

DROP TABLE IF EXISTS repository_collaborators;
