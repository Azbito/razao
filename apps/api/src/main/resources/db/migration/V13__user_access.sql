-- =====================================================================================
-- Permissão por usuário. O isolamento entre escritórios (tenant_isolation) continua igual; aqui
-- entram políticas RESTRICTIVE, que se somam a ele:
--   * a pessoa só enxerga as empresas liberadas (por raiz do CNPJ: matriz e filiais apuram juntas);
--   * só grava nas tabelas das áreas em que a função dela tem escrita.
-- A leitura por área é conferida na API. Sem função atribuída não se vê nada.
--
-- app.system = 'on' marca o que roda sem ninguém clicar (eventos, fila). Sem nenhuma marca, nega.
-- =====================================================================================

-- ----------------------------------------------------------------------------- equipe
CREATE TABLE office_role (
    id            uuid        PRIMARY KEY,
    tenant_id     uuid        NOT NULL,
    name          varchar(60) NOT NULL,
    administrator boolean     NOT NULL DEFAULT false,
    CONSTRAINT uk_office_role_tenant_id UNIQUE (tenant_id, id)
);
CREATE UNIQUE INDEX uk_office_role_name ON office_role (tenant_id, lower(name));

CREATE TABLE office_role_permission (
    role_id   uuid        NOT NULL,
    tenant_id uuid        NOT NULL,
    area      varchar(20) NOT NULL CHECK (area IN
        ('COMPANIES', 'CREDENTIALS', 'DOCUMENTS', 'INVOICING', 'ACCOUNTING', 'TAXES', 'HISTORY')),
    level     varchar(5)  NOT NULL CHECK (level IN ('READ', 'WRITE')),
    PRIMARY KEY (role_id, area),
    FOREIGN KEY (tenant_id, role_id) REFERENCES office_role (tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE office_member (
    id            uuid         PRIMARY KEY,
    tenant_id     uuid         NOT NULL,
    user_id       varchar(64)  NOT NULL,
    name          varchar(120) NOT NULL,
    email         varchar(254),
    role_id       uuid,
    all_companies boolean      NOT NULL DEFAULT false,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uk_office_member_user UNIQUE (tenant_id, user_id),
    CONSTRAINT uk_office_member_tenant_id UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, role_id) REFERENCES office_role (tenant_id, id)
);
CREATE INDEX ix_office_member_role ON office_member (tenant_id, role_id);

CREATE TABLE office_member_company (
    member_id   uuid       NOT NULL,
    tenant_id   uuid       NOT NULL,
    tax_id_root varchar(8) NOT NULL,
    PRIMARY KEY (member_id, tax_id_root),
    FOREIGN KEY (tenant_id, member_id) REFERENCES office_member (tenant_id, id) ON DELETE CASCADE
);

-- ----------------------------------------------------------------------------- quem é e o que pode
-- SECURITY DEFINER com search_path fixo. Continuam sujeitas a tenant_isolation (FORCE RLS vale para o dono).
CREATE FUNCTION app_is_system() RETURNS boolean
    LANGUAGE sql STABLE
AS $$ SELECT coalesce(current_setting('app.system', true), '') = 'on' $$;

CREATE FUNCTION app_is_admin() RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp
AS $$
    SELECT app_is_system()
        OR coalesce(current_setting('app.office_admin', true), '') = 'on'
        OR EXISTS (SELECT 1 FROM office_member m JOIN office_role r ON r.id = m.role_id
                    WHERE m.tenant_id = app_tenant() AND m.user_id = app_user_id() AND r.administrator)
$$;

CREATE FUNCTION app_is_member() RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp
AS $$
    SELECT app_is_admin()
        OR EXISTS (SELECT 1 FROM office_member m
                    WHERE m.tenant_id = app_tenant() AND m.user_id = app_user_id() AND m.role_id IS NOT NULL)
$$;

CREATE FUNCTION app_all_companies() RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp
AS $$
    SELECT app_is_admin()
        OR EXISTS (SELECT 1 FROM office_member m
                    WHERE m.tenant_id = app_tenant() AND m.user_id = app_user_id()
                      AND m.role_id IS NOT NULL AND m.all_companies)
$$;

CREATE FUNCTION app_company_roots() RETURNS varchar[]
    LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp
AS $$
    SELECT coalesce(array_agg(c.tax_id_root), '{}')
      FROM office_member m JOIN office_member_company c ON c.member_id = m.id
     WHERE m.tenant_id = app_tenant() AND m.user_id = app_user_id() AND m.role_id IS NOT NULL
$$;

CREATE FUNCTION app_can_write(areas text[]) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp
AS $$
    SELECT app_is_admin()
        OR EXISTS (SELECT 1 FROM office_member m JOIN office_role_permission p ON p.role_id = m.role_id
                    WHERE m.tenant_id = app_tenant() AND m.user_id = app_user_id()
                      AND p.area = ANY (areas) AND p.level = 'WRITE')
$$;

-- ----------------------------------------------------------------------------- RLS das tabelas da equipe
DO $$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['office_role', 'office_role_permission', 'office_member', 'office_member_company'] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant())', t);
        EXECUTE format('CREATE POLICY admin_update ON %I AS RESTRICTIVE FOR UPDATE USING ((SELECT app_is_admin()))', t);
        EXECUTE format('CREATE POLICY admin_delete ON %I AS RESTRICTIVE FOR DELETE USING ((SELECT app_is_admin()))', t);
        EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON %I TO razao_app', t);
        IF t <> 'office_member' THEN
            EXECUTE format('CREATE POLICY admin_insert ON %I AS RESTRICTIVE FOR INSERT WITH CHECK ((SELECT app_is_admin()))', t);
        END IF;
    END LOOP;
END
$$;
-- Quem entra pela primeira vez se registra sem função nenhuma, para o administrador liberar.
CREATE POLICY self_registration ON office_member AS RESTRICTIVE FOR INSERT
    WITH CHECK ((SELECT app_is_admin()) OR (user_id = app_user_id() AND role_id IS NULL AND NOT all_companies));

CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON office_role
    FOR EACH ROW EXECUTE FUNCTION write_audit();
CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON office_member
    FOR EACH ROW EXECUTE FUNCTION write_audit();

-- ----------------------------------------------------------------------------- RLS dos dados
-- (SELECT ...) faz a função rodar uma vez por consulta, e não uma vez por linha.
DO $$
DECLARE
    spec    record;
    every   constant text := '(SELECT app_all_companies())';
    by_root constant text := 'tax_id_root = ANY ((SELECT app_company_roots())::varchar[])';
    by_id   constant text := 'company_id IN (SELECT id FROM company)';
    visible text;
    writes  text;
BEGIN
    FOR spec IN
        SELECT * FROM (VALUES
            ('company',                    by_root, 'COMPANIES'),
            ('company_certificate',        by_root, 'CREDENTIALS'),
            ('authority_credential',       by_root, 'CREDENTIALS'),
            ('authority_token',            'EXISTS (SELECT 1 FROM authority_credential p WHERE p.id = credential_id)', 'CREDENTIALS,TAXES'),
            ('authority_request',          by_root, 'CREDENTIALS,TAXES'),
            ('authority_statement',        by_root, 'TAXES'),
            ('authority_statement_line',   by_root, 'TAXES'),
            ('tax_document',               by_id, 'DOCUMENTS,INVOICING,TAXES'),
            ('tax_document_item',          'EXISTS (SELECT 1 FROM tax_document p WHERE p.id = document_id)', 'DOCUMENTS,INVOICING,TAXES'),
            ('document_xml',               'EXISTS (SELECT 1 FROM tax_document p WHERE p.id = document_id)', 'DOCUMENTS,INVOICING,TAXES'),
            ('invoice',                    by_id, 'INVOICING'),
            ('invoice_event',              by_id, 'INVOICING'),
            ('service_invoice',            by_id, 'INVOICING'),
            ('invoice_settings',           by_id, 'INVOICING'),
            ('service_settings',           by_id, 'INVOICING'),
            ('invoice_profile',            '(SELECT app_is_member())', 'INVOICING'),
            ('service_profile',            '(SELECT app_is_member())', 'INVOICING'),
            ('simplified_tax_rate',        by_root, 'TAXES'),
            ('journal_entry',              by_id, 'ACCOUNTING'),
            ('journal_entry_line',         'EXISTS (SELECT 1 FROM journal_entry p WHERE p.id = entry_id)', 'ACCOUNTING'),
            ('tax_period_closing',         by_root, 'TAXES'),
            ('tax_period_closing_company', by_id, 'TAXES')
        ) AS s(name, scope, areas)
    LOOP
        visible := format('%s OR %s', every, spec.scope);
        writes := format('(SELECT app_can_write(%L::text[]))', string_to_array(spec.areas, ','));
        EXECUTE format('CREATE POLICY user_select ON %I AS RESTRICTIVE FOR SELECT USING (%s)', spec.name, visible);
        EXECUTE format('CREATE POLICY user_insert ON %I AS RESTRICTIVE FOR INSERT WITH CHECK ((%s) AND %s)', spec.name, visible, writes);
        -- A área fica no WITH CHECK para a recusa dar erro, em vez de "0 linhas alteradas" em silêncio.
        EXECUTE format('CREATE POLICY user_update ON %I AS RESTRICTIVE FOR UPDATE USING (%s) WITH CHECK (%s)', spec.name, visible, writes);
        EXECUTE format('CREATE POLICY user_delete ON %I AS RESTRICTIVE FOR DELETE USING ((%s) AND %s)', spec.name, visible, writes);
    END LOOP;
END
$$;

-- A trilha é gravada por gatilho; aqui só se limita quem a lê.
CREATE POLICY user_select ON audit_log AS RESTRICTIVE FOR SELECT
    USING ((SELECT app_all_companies())
           OR (company_id IS NULL AND (SELECT app_is_member()))
           OR company_id IN (SELECT id FROM company));

GRANT EXECUTE ON FUNCTION app_is_system(), app_is_admin(), app_is_member(), app_all_companies(),
    app_company_roots(), app_can_write(text[]) TO razao_app;
