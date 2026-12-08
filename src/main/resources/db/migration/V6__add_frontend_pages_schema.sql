-- Evolução do schema para suportar todas as páginas do front-end CHAMA
-- (Home, Eventos, Painel, Usuário, Contato, Quizzes, Apoio, FAQ, Termos e Privacidade)
-- Portável entre PostgreSQL e H2 (modo PostgreSQL para testes).

-- 1. Evolução de events: inclui categoria IDEATHON (usada em /eventos) e imagem de capa opcional
ALTER TABLE events DROP CONSTRAINT chk_events_category;
ALTER TABLE events
    ADD CONSTRAINT chk_events_category
    CHECK (category IN ('IDEATHON', 'WORKSHOP', 'PALESTRA', 'HACKATHON', 'MENTORIA', 'VISITA_TECNICA', 'FEIRA', 'OUTRO'));

ALTER TABLE events ADD COLUMN cover_image_url VARCHAR(500) NULL;

-- 2. Evolução de users: URL de avatar opcional para a página /usuario
ALTER TABLE users ADD COLUMN avatar_url VARCHAR(500) NULL;

-- 3. Mensagens de contato público (/contato)
CREATE TABLE contact_messages (
    id UUID PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    contact VARCHAR(150) NOT NULL,
    subject VARCHAR(30) NOT NULL,
    message TEXT NOT NULL,
    privacy_accepted BOOLEAN NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_contact_messages_subject CHECK (subject IN ('DUVIDA', 'ESCOLA', 'MENTORIA', 'PARCERIA')),
    CONSTRAINT chk_contact_messages_privacy CHECK (privacy_accepted = TRUE),
    CONSTRAINT chk_contact_messages_status CHECK (status IN ('NEW', 'IN_REVIEW', 'RESOLVED', 'ARCHIVED'))
);

CREATE INDEX idx_contact_messages_status ON contact_messages (status);
CREATE INDEX idx_contact_messages_subject ON contact_messages (subject);
CREATE INDEX idx_contact_messages_created_at ON contact_messages (created_at);

-- 4. Quizzes interativos (/quizzes) e histórico de tentativas (/usuario)
CREATE TABLE quizzes (
    id UUID PRIMARY KEY,
    slug VARCHAR(64) NOT NULL,
    mode VARCHAR(20) NOT NULL,
    title VARCHAR(150) NOT NULL,
    subtitle TEXT NOT NULL,
    xp_reward INTEGER NOT NULL DEFAULT 10,
    is_published BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_quizzes_slug UNIQUE (slug),
    CONSTRAINT chk_quizzes_mode CHECK (mode IN ('KNOWLEDGE', 'CAREER')),
    CONSTRAINT chk_quizzes_xp_reward CHECK (xp_reward >= 0)
);

CREATE TABLE quiz_tracks (
    id UUID PRIMARY KEY,
    quiz_id UUID NOT NULL,
    code VARCHAR(32) NOT NULL,
    title VARCHAR(150) NOT NULL,
    summary TEXT NOT NULL,
    next_step TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_tracks_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE,
    CONSTRAINT uq_quiz_tracks_quiz_code UNIQUE (quiz_id, code)
);

CREATE TABLE quiz_questions (
    id UUID PRIMARY KEY,
    quiz_id UUID NOT NULL,
    prompt TEXT NOT NULL,
    explanation TEXT NULL,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_questions_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE
);

CREATE TABLE quiz_options (
    id UUID PRIMARY KEY,
    question_id UUID NOT NULL,
    label VARCHAR(300) NOT NULL,
    is_correct BOOLEAN NOT NULL DEFAULT FALSE,
    track_code VARCHAR(32) NULL,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_options_question FOREIGN KEY (question_id) REFERENCES quiz_questions (id) ON DELETE CASCADE
);

CREATE TABLE quiz_attempts (
    id UUID PRIMARY KEY,
    quiz_id UUID NOT NULL,
    user_id UUID NULL,
    score INTEGER NULL,
    total_questions INTEGER NOT NULL,
    recommended_track_code VARCHAR(32) NULL,
    xp_awarded INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_quiz_attempts_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE,
    CONSTRAINT fk_quiz_attempts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_quiz_attempts_total_questions CHECK (total_questions > 0),
    CONSTRAINT chk_quiz_attempts_xp_awarded CHECK (xp_awarded >= 0)
);

CREATE INDEX idx_quiz_tracks_quiz_id ON quiz_tracks (quiz_id);
CREATE INDEX idx_quiz_questions_quiz_id ON quiz_questions (quiz_id);
CREATE INDEX idx_quiz_options_question_id ON quiz_options (question_id);
CREATE INDEX idx_quiz_attempts_quiz_id ON quiz_attempts (quiz_id);
CREATE INDEX idx_quiz_attempts_user_id ON quiz_attempts (user_id);

-- 5. Conteúdo institucional: depoimentos (/), parceiros (/), guias de apoio (/apoio), FAQ (/faq) e documentos legais (/privacidade)
CREATE TABLE stories (
    id UUID PRIMARY KEY,
    student_name VARCHAR(150) NOT NULL,
    origin VARCHAR(150) NOT NULL,
    quote TEXT NOT NULL,
    avatar_url VARCHAR(500) NULL,
    display_order INTEGER NOT NULL DEFAULT 0,
    is_published BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE NULL
);

CREATE INDEX idx_stories_published_order ON stories (is_published, display_order);

CREATE TABLE partners (
    id UUID PRIMARY KEY,
    slug VARCHAR(64) NOT NULL,
    name VARCHAR(150) NOT NULL,
    logo_url VARCHAR(500) NULL,
    website_url VARCHAR(500) NULL,
    display_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE NULL,
    CONSTRAINT uk_partners_slug UNIQUE (slug)
);

CREATE INDEX idx_partners_active_order ON partners (is_active, display_order);

CREATE TABLE support_resources (
    id UUID PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    resource_url VARCHAR(500) NULL,
    display_order INTEGER NOT NULL DEFAULT 0,
    is_published BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE NULL
);

CREATE INDEX idx_support_resources_published_order ON support_resources (is_published, display_order);

CREATE TABLE faq_items (
    id UUID PRIMARY KEY,
    question VARCHAR(300) NOT NULL,
    answer TEXT NOT NULL,
    category VARCHAR(50) NOT NULL DEFAULT 'geral',
    display_order INTEGER NOT NULL DEFAULT 0,
    is_published BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE NULL
);

CREATE INDEX idx_faq_items_published_order ON faq_items (is_published, display_order);
CREATE INDEX idx_faq_items_category ON faq_items (category);

CREATE TABLE legal_documents (
    id UUID PRIMARY KEY,
    version VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    intro TEXT NOT NULL,
    minors_heading VARCHAR(200) NOT NULL,
    minors_body TEXT NOT NULL,
    content_json TEXT NOT NULL,
    is_current BOOLEAN NOT NULL DEFAULT FALSE,
    published_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_legal_documents_version UNIQUE (version)
);

CREATE INDEX idx_legal_documents_current ON legal_documents (is_current);
