-- Evolução da tabela users com dados de perfil, localização, gamificação e verificação de e-mail (Tarefa 1 / Spec 03)

ALTER TABLE users ADD COLUMN full_name VARCHAR(150);
ALTER TABLE users ADD COLUMN bio TEXT;
ALTER TABLE users ADD COLUMN city VARCHAR(100);
ALTER TABLE users ADD COLUMN state_uf VARCHAR(2);
ALTER TABLE users ADD COLUMN xp_total BIGINT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMP WITH TIME ZONE;

-- Preenche full_name e city para contas pré-existentes que já possuem student_profiles
UPDATE users u
SET
    full_name = COALESCE((SELECT sp.full_name FROM student_profiles sp WHERE sp.user_id = u.id), ''),
    city = (SELECT sp.city FROM student_profiles sp WHERE sp.user_id = u.id)
WHERE u.full_name IS NULL;

ALTER TABLE users ALTER COLUMN full_name SET NOT NULL;

-- Permite criação de usuário via POST /api/v1/users sem acoplar obrigatoriamente ao fluxo de aceite de termos do /auth/register
ALTER TABLE users ALTER COLUMN terms_version DROP NOT NULL;
ALTER TABLE users ALTER COLUMN terms_accepted_at DROP NOT NULL;

ALTER TABLE users ADD CONSTRAINT chk_users_xp_total CHECK (xp_total >= 0);

CREATE INDEX idx_users_state_uf_city ON users (state_uf, city);
