-- Allowlist de colaboradores oficiais do repositório Gabriel-V-Mendes/CHAMA_beckend com acesso ADMIN total
-- Portável entre PostgreSQL e H2 (MODE=PostgreSQL). Nenhuma senha ou e-mail pessoal é versionado no Git.

CREATE TABLE repository_collaborators (
    github_user_id BIGINT PRIMARY KEY,
    github_username VARCHAR(39) NOT NULL,
    display_name VARCHAR(150) NOT NULL,
    repository_full_name VARCHAR(150) NOT NULL DEFAULT 'Gabriel-V-Mendes/CHAMA_beckend',
    github_permission VARCHAR(32) NOT NULL,
    is_repo_collaborator BOOLEAN NOT NULL DEFAULT TRUE,
    is_platform_admin BOOLEAN NOT NULL DEFAULT TRUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    user_id UUID NULL,
    activated_at TIMESTAMP WITH TIME ZONE NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_repo_collaborators_github_username UNIQUE (github_username),
    CONSTRAINT uk_repo_collaborators_user_id UNIQUE (user_id),
    CONSTRAINT fk_repo_collaborators_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_repo_collaborators_permission CHECK (github_permission IN ('admin', 'maintain', 'write')),
    CONSTRAINT chk_repo_collaborators_flags CHECK (is_repo_collaborator = TRUE AND is_platform_admin = TRUE)
);

CREATE INDEX idx_repo_collaborators_username ON repository_collaborators (github_username);
CREATE INDEX idx_repo_collaborators_active ON repository_collaborators (is_active);

-- Seed estrito: apenas os 4 colaboradores ativos registrados no repositório Gabriel-V-Mendes/CHAMA_beckend
INSERT INTO repository_collaborators (
    github_user_id,
    github_username,
    display_name,
    repository_full_name,
    github_permission,
    is_repo_collaborator,
    is_platform_admin,
    is_active
) VALUES
    (147349102, 'Gabriel-V-Mendes', 'Gabriel Mendes', 'Gabriel-V-Mendes/CHAMA_beckend', 'admin', TRUE, TRUE, TRUE),
    (76413565, 'Montews', 'Matheus', 'Gabriel-V-Mendes/CHAMA_beckend', 'write', TRUE, TRUE, TRUE),
    (87581583, 'akaMaverick', 'Marlon Maverick', 'Gabriel-V-Mendes/CHAMA_beckend', 'write', TRUE, TRUE, TRUE),
    (89349692, 'Galmreis', 'Reis', 'Gabriel-V-Mendes/CHAMA_beckend', 'write', TRUE, TRUE, TRUE);

-- Flag de colaborador do repositório na tabela users, com integridade garantida no banco
ALTER TABLE users ADD COLUMN is_repo_collaborator BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN github_user_id BIGINT NULL;
ALTER TABLE users ADD COLUMN github_username VARCHAR(39) NULL;

ALTER TABLE users ADD CONSTRAINT uk_users_github_user_id UNIQUE (github_user_id);
ALTER TABLE users ADD CONSTRAINT uk_users_github_username UNIQUE (github_username);
ALTER TABLE users ADD CONSTRAINT fk_users_repository_collaborator
    FOREIGN KEY (github_user_id) REFERENCES repository_collaborators (github_user_id);
ALTER TABLE users ADD CONSTRAINT chk_users_repo_collaborator_integrity
    CHECK (
        (is_repo_collaborator = TRUE AND role = 'ADMIN' AND github_user_id IS NOT NULL AND github_username IS NOT NULL)
        OR (is_repo_collaborator = FALSE AND github_user_id IS NULL AND github_username IS NULL)
    );

CREATE INDEX idx_users_is_repo_collaborator ON users (is_repo_collaborator);
