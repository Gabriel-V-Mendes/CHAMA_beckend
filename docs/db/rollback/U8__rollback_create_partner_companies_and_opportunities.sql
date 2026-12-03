-- Rollback manual da migração V8__create_partner_companies_and_opportunities.sql
-- Pré-requisito: executar antes de U1 (partner_companies possui FK owner_user_id -> users.id).
-- ATENÇÃO: operação destrutiva de empresas parceiras e oportunidades cadastradas.

DROP TABLE IF EXISTS partner_opportunities;
DROP TABLE IF EXISTS partner_companies;
