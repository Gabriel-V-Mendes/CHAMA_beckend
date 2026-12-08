-- Schema de empresas parceiras e oportunidades promovidas (cursos, eventos e vagas de trabalho)
-- Segue Spec 03, Spec 04 (LGPD/Segurança) e Spec 07. Portável entre PostgreSQL e H2.

CREATE TABLE partner_companies (
    id UUID PRIMARY KEY,
    owner_user_id UUID NOT NULL,
    company_name VARCHAR(150) NOT NULL,
    slug VARCHAR(100) NOT NULL,
    -- CNPJ armazenado cifrado (AES-256-GCM) + blind index (HMAC-SHA256 com pepper) para proteção contra vazamento do BD
    cnpj_encrypted TEXT NOT NULL,
    cnpj_hash VARCHAR(64) NOT NULL,
    cnpj_last4 VARCHAR(4) NOT NULL,
    -- Cópia cifrada AES-256-GCM do e-mail corporativo para proteção em repouso (login autenticado via users.email)
    corporate_email_encrypted TEXT NOT NULL,
    logo_url VARCHAR(500) NULL,
    description TEXT NOT NULL,
    what_we_do TEXT NOT NULL,
    industry VARCHAR(100) NOT NULL,
    city VARCHAR(100) NULL,
    state_uf VARCHAR(2) NULL,
    website_url VARCHAR(500) NULL,
    linkedin_url VARCHAR(500) NULL,
    instagram_url VARCHAR(500) NULL,
    youtube_url VARCHAR(500) NULL,
    verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING_REVIEW',
    verified_at TIMESTAMP WITH TIME ZONE NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE NULL,
    CONSTRAINT fk_partner_companies_owner FOREIGN KEY (owner_user_id) REFERENCES users (id),
    CONSTRAINT uk_partner_companies_owner UNIQUE (owner_user_id),
    CONSTRAINT uk_partner_companies_slug UNIQUE (slug),
    CONSTRAINT uk_partner_companies_cnpj_hash UNIQUE (cnpj_hash),
    CONSTRAINT chk_partner_companies_cnpj_last4 CHECK (CHAR_LENGTH(cnpj_last4) = 4),
    CONSTRAINT chk_partner_companies_status CHECK (verification_status IN ('PENDING_REVIEW', 'APPROVED', 'SUSPENDED')),
    CONSTRAINT chk_partner_companies_state_uf CHECK (state_uf IS NULL OR (CHAR_LENGTH(state_uf) = 2 AND state_uf = UPPER(state_uf)))
);

CREATE INDEX idx_partner_companies_status ON partner_companies (verification_status);
CREATE INDEX idx_partner_companies_industry ON partner_companies (industry);
CREATE INDEX idx_partner_companies_state_uf_city ON partner_companies (state_uf, city);

CREATE TABLE partner_opportunities (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    type VARCHAR(20) NOT NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    modality VARCHAR(20) NOT NULL DEFAULT 'ONLINE',
    city VARCHAR(100) NULL,
    state_uf VARCHAR(2) NULL,
    application_url VARCHAR(500) NULL,
    starts_at TIMESTAMP WITH TIME ZONE NULL,
    expires_at TIMESTAMP WITH TIME ZONE NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE NULL,
    CONSTRAINT fk_partner_opportunities_company FOREIGN KEY (company_id) REFERENCES partner_companies (id) ON DELETE CASCADE,
    CONSTRAINT chk_partner_opportunities_type CHECK (type IN ('COURSE', 'EVENT', 'JOB')),
    CONSTRAINT chk_partner_opportunities_modality CHECK (modality IN ('PRESENCIAL', 'ONLINE', 'HIBRIDO')),
    CONSTRAINT chk_partner_opportunities_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'ARCHIVED')),
    CONSTRAINT chk_partner_opportunities_location CHECK (modality = 'ONLINE' OR (city IS NOT NULL AND state_uf IS NOT NULL)),
    CONSTRAINT chk_partner_opportunities_state_uf CHECK (state_uf IS NULL OR (CHAR_LENGTH(state_uf) = 2 AND state_uf = UPPER(state_uf))),
    CONSTRAINT chk_partner_opportunities_dates CHECK (starts_at IS NULL OR expires_at IS NULL OR expires_at >= starts_at)
);

CREATE INDEX idx_partner_opportunities_company_id ON partner_opportunities (company_id);
CREATE INDEX idx_partner_opportunities_status_type ON partner_opportunities (status, type);
CREATE INDEX idx_partner_opportunities_state_uf_city ON partner_opportunities (state_uf, city);
CREATE INDEX idx_partner_opportunities_expires_at ON partner_opportunities (expires_at);
