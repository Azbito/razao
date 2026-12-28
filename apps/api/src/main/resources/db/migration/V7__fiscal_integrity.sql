-- =====================================================================================
-- Apuração por raiz do CNPJ, alíquotas com vigência, crédito confirmado, trilha de auditoria
-- e travas de imutabilidade no banco.
--
-- As tabelas têm FORCE ROW LEVEL SECURITY, que vale até para o dono: sem desligar o FORCE, um
-- UPDATE feito aqui não enxergaria nenhuma linha e passaria em silêncio. Ele volta no fim.
-- =====================================================================================
ALTER TABLE company      NO FORCE ROW LEVEL SECURITY;
ALTER TABLE tax_document NO FORCE ROW LEVEL SECURITY;
ALTER TABLE apuracao     NO FORCE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------- quem fez
-- Preenchidos pela aplicação a cada conexão, junto com app.tenant_id.
CREATE FUNCTION app_user_id() RETURNS varchar
    LANGUAGE sql STABLE
AS $$ SELECT nullif(current_setting('app.user_id', true), '') $$;

CREATE FUNCTION app_user_name() RETURNS varchar
    LANGUAGE sql STABLE
AS $$ SELECT coalesce(nullif(current_setting('app.user_name', true), ''), 'system') $$;

-- ----------------------------------------------------------------------------- empresa
-- Os 8 primeiros caracteres identificam a pessoa jurídica: matriz e filiais apuram juntas (LC 214, art. 42).
ALTER TABLE company
    ADD COLUMN tax_id_root         varchar(8) GENERATED ALWAYS AS (left(tax_id, 8)) STORED,
    -- Crédito dos tributos antigos na compra: depende do regime da empresa, não do documento.
    ADD COLUMN recovers_icms       boolean NOT NULL DEFAULT true,
    ADD COLUMN recovers_pis_cofins boolean NOT NULL DEFAULT false;
CREATE INDEX ix_company_tax_id_root ON company (tenant_id, tax_id_root);

-- ----------------------------------------------------------------------------- alíquotas
-- Tabela nacional, igual para todos os escritórios. Sem linha vigente o cálculo é recusado:
-- melhor parar do que usar a alíquota do ano passado.
CREATE TABLE tax_rate (
    tax        varchar(10)  NOT NULL CHECK (tax IN ('CBS', 'IBS_STATE', 'IBS_CITY')),
    valid_from date         NOT NULL,
    valid_to   date         NOT NULL,
    rate       numeric(7,4) NOT NULL CHECK (rate >= 0),
    source     varchar(300) NOT NULL,
    PRIMARY KEY (tax, valid_from),
    CHECK (valid_to >= valid_from)
);
INSERT INTO tax_rate (tax, valid_from, valid_to, rate, source) VALUES
    ('CBS',       '2027-01-01', '2027-12-31', 10.4, 'Resolução do Senado de 09/12/2026: referência de 10,5%, menos 0,1 ponto do IBS'),
    ('IBS_STATE', '2027-01-01', '2028-12-31', 0.05, 'LC 214/2025, art. 344'),
    ('IBS_CITY',  '2027-01-01', '2028-12-31', 0.05, 'LC 214/2025, art. 344');

-- ----------------------------------------------------------------------------- documento fiscal
ALTER TABLE tax_document
    ALTER COLUMN access_key TYPE varchar(50),           -- NFS-e nacional tem 50 posições
    ADD COLUMN source              varchar(10)   NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'IMPORTED', 'ISSUED')),
    ADD COLUMN status              varchar(10)   NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CANCELLED')),
    ADD COLUMN series              varchar(5),
    ADD COLUMN counterparty_tax_id varchar(14),
    ADD COLUMN counterparty_name   varchar(150),
    ADD COLUMN document_total      numeric(15,2),
    ADD COLUMN icms                numeric(15,2) NOT NULL DEFAULT 0,
    ADD COLUMN pis                 numeric(15,2) NOT NULL DEFAULT 0,
    ADD COLUMN cofins              numeric(15,2) NOT NULL DEFAULT 0,
    ADD COLUMN ipi                 numeric(15,2) NOT NULL DEFAULT 0,
    ADD COLUMN icms_st             numeric(15,2) NOT NULL DEFAULT 0,
    -- Data do lançamento. Difere da emissão quando a compra chega depois do mês fechado.
    ADD COLUMN posted_on           date,
    -- Falso no período de teste: CBS e IBS aparecem no documento, mas não são cobrados nem geram crédito.
    ADD COLUMN taxes_due           boolean       NOT NULL DEFAULT false,
    ADD COLUMN credit_status       varchar(10)   NOT NULL DEFAULT 'NONE' CHECK (credit_status IN ('NONE', 'PENDING', 'CONFIRMED')),
    ADD COLUMN credit_period       date,
    -- Um por confirmação: desfazer e confirmar de novo gera outro lançamento contábil.
    ADD COLUMN credit_confirmation_id uuid,
    ADD COLUMN credit_source       varchar(13)   CHECK (credit_source IN ('MANUAL', 'TAX_AUTHORITY')),
    ADD COLUMN credited_cbs        numeric(15,2) NOT NULL DEFAULT 0,
    ADD COLUMN credited_ibs        numeric(15,2) NOT NULL DEFAULT 0,
    ADD COLUMN cancelled_at        timestamptz,
    ADD COLUMN cancel_reason       varchar(255);

UPDATE tax_document
   SET document_total = operation_amount,
       posted_on      = (issued_at AT TIME ZONE 'America/Sao_Paulo')::date,
       taxes_due      = period >= DATE '2027-03-01';
UPDATE tax_document
   SET document_total = operation_amount + selective_tax + cbs + ibs_state + ibs_city,
       credit_status  = CASE WHEN type = 'PURCHASE' THEN 'PENDING' ELSE 'NONE' END
 WHERE taxes_due;

ALTER TABLE tax_document
    ALTER COLUMN document_total SET NOT NULL,
    ALTER COLUMN posted_on      SET NOT NULL,
    ADD CONSTRAINT ck_document_credit CHECK (
        (credit_status = 'CONFIRMED') = (credit_period IS NOT NULL)
        AND (credit_status = 'NONE' OR (type = 'PURCHASE' AND taxes_due))),
    ADD CONSTRAINT ck_document_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL));

-- Documento cancelado libera a chave e o número para o registro certo.
ALTER TABLE tax_document DROP CONSTRAINT uk_document_access_key;
CREATE UNIQUE INDEX uk_document_access_key ON tax_document (company_id, access_key) WHERE status = 'ACTIVE';
-- A mesma nota lançada duas vezes sem a chave. Na venda, número e série são da própria empresa.
CREATE UNIQUE INDEX uk_document_number ON tax_document
    (company_id, type, model, coalesce(series, ''), number,
     (CASE WHEN type = 'PURCHASE' THEN coalesce(counterparty_tax_id, '') ELSE '' END))
    WHERE status = 'ACTIVE';
CREATE INDEX ix_document_credit_period ON tax_document (company_id, credit_period) WHERE credit_period IS NOT NULL;

-- ----------------------------------------------------------------------------- fechamento da apuração
-- Mês aberto não tem linha: é sempre somado dos documentos. Fechar grava a fotografia; reabrir
-- marca a linha como reaberta e o próximo fechamento cria outra. O histórico inteiro fica.
CREATE TABLE tax_period_closing (
    id                 uuid          PRIMARY KEY,
    tenant_id          uuid          NOT NULL,
    tax_id_root        varchar(8)    NOT NULL,
    head_company_id    uuid          NOT NULL REFERENCES company (id),
    period             date          NOT NULL CHECK (extract(day FROM period) = 1),
    status             varchar(10)   NOT NULL CHECK (status IN ('CLOSED', 'REOPENED')),
    -- Falso no período de teste: valores informativos, nada a recolher nem a transportar.
    collected          boolean       NOT NULL,
    document_count     integer       NOT NULL,
    debit_cbs          numeric(15,2) NOT NULL,
    credit_cbs         numeric(15,2) NOT NULL,
    carried_cbs        numeric(15,2) NOT NULL,
    debit_ibs          numeric(15,2) NOT NULL,
    credit_ibs         numeric(15,2) NOT NULL,
    carried_ibs        numeric(15,2) NOT NULL,
    selective_tax      numeric(15,2) NOT NULL,
    pending_credit_cbs numeric(15,2) NOT NULL,
    pending_credit_ibs numeric(15,2) NOT NULL,
    closed_at          timestamptz   NOT NULL,
    closed_by          varchar(120)  NOT NULL,
    reopened_at        timestamptz,
    reopened_by        varchar(120),
    reopen_reason      varchar(255),
    version            bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ck_closing_reopened CHECK ((status = 'REOPENED') = (reopened_at IS NOT NULL))
);
CREATE UNIQUE INDEX uk_closing_period ON tax_period_closing (tenant_id, tax_id_root, period) WHERE status = 'CLOSED';

-- Parte de cada estabelecimento: é o que a contabilidade de cada um lança.
CREATE TABLE tax_period_closing_company (
    id            uuid          PRIMARY KEY,
    tenant_id     uuid          NOT NULL,
    closing_id    uuid          NOT NULL REFERENCES tax_period_closing (id),
    company_id    uuid          NOT NULL REFERENCES company (id),
    debit_cbs     numeric(15,2) NOT NULL,
    credit_cbs    numeric(15,2) NOT NULL,
    debit_ibs     numeric(15,2) NOT NULL,
    credit_ibs    numeric(15,2) NOT NULL,
    selective_tax numeric(15,2) NOT NULL,
    CONSTRAINT uk_closing_company UNIQUE (closing_id, company_id)
);

INSERT INTO tax_period_closing (id, tenant_id, tax_id_root, head_company_id, period, status, collected, document_count,
        debit_cbs, credit_cbs, carried_cbs, debit_ibs, credit_ibs, carried_ibs, selective_tax,
        pending_credit_cbs, pending_credit_ibs, closed_at, closed_by)
SELECT a.id, a.escritorio_id, c.tax_id_root, a.empresa_id, a.competencia, 'CLOSED', a.competencia >= DATE '2027-03-01',
       a.qtd_documentos, a.debito_cbs, a.credito_cbs, a.credito_anterior_cbs, a.debito_ibs, a.credito_ibs,
       a.credito_anterior_ibs, a.imposto_seletivo, 0, 0, coalesce(a.fechada_em, now()), 'system'
  FROM apuracao a JOIN company c ON c.id = a.empresa_id
 WHERE a.status = 'FECHADA'
ON CONFLICT DO NOTHING;
INSERT INTO tax_period_closing_company (id, tenant_id, closing_id, company_id, debit_cbs, credit_cbs, debit_ibs, credit_ibs, selective_tax)
SELECT gen_random_uuid(), c.tenant_id, c.id, c.head_company_id, c.debit_cbs, c.credit_cbs, c.debit_ibs, c.credit_ibs, c.selective_tax
  FROM tax_period_closing c;
DROP TABLE apuracao_documento;
DROP TABLE apuracao;

-- ----------------------------------------------------------------------------- plano de contas
INSERT INTO account (code, name, category, normal_side, postable) VALUES
    ('1.1.4.03', 'CBS a apropriar',                        'ASSET',   'DEBIT', true),
    ('1.1.4.04', 'IBS a apropriar',                        'ASSET',   'DEBIT', true),
    ('1.1.4.05', 'ICMS a recuperar',                       'ASSET',   'DEBIT', true),
    ('1.1.4.06', 'PIS a recuperar',                        'ASSET',   'DEBIT', true),
    ('1.1.4.07', 'COFINS a recuperar',                     'ASSET',   'DEBIT', true),
    ('1.1.5',    'Operações entre estabelecimentos',       'ASSET',   'DEBIT', false),
    ('1.1.5.01', 'Conta corrente matriz e filiais',        'ASSET',   'DEBIT', true),
    ('2.1.3.04', 'ICMS a recolher',                        'LIABILITY', 'CREDIT',  true),
    ('2.1.3.05', 'PIS a recolher',                         'LIABILITY', 'CREDIT',  true),
    ('2.1.3.06', 'COFINS a recolher',                      'LIABILITY', 'CREDIT',  true),
    ('2.1.3.07', 'IPI a recolher',                         'LIABILITY', 'CREDIT',  true),
    ('2.1.3.08', 'ICMS-ST a recolher',                     'LIABILITY', 'CREDIT',  true),
    ('2.1.3.09', 'Simples Nacional a recolher',            'LIABILITY', 'CREDIT',  true),
    ('2.1.3.10', 'ISS a recolher',                         'LIABILITY', 'CREDIT',  true),
    ('3.1.1.02', 'Receita bruta de serviços',              'REVENUE', 'CREDIT',  true),
    ('3.2',      'Deduções da receita',                    'REVENUE', 'DEBIT', false),
    ('3.2.1.01', 'ICMS sobre vendas',                      'REVENUE', 'DEBIT', true),
    ('3.2.1.02', 'PIS sobre vendas',                       'REVENUE', 'DEBIT', true),
    ('3.2.1.03', 'COFINS sobre vendas',                    'REVENUE', 'DEBIT', true),
    ('3.2.1.04', 'Simples Nacional sobre vendas',          'REVENUE', 'DEBIT', true),
    ('3.2.1.05', 'ISS sobre serviços',                     'REVENUE', 'DEBIT', true),
    ('4.1.1.03', 'Serviços de terceiros',                  'EXPENSE', 'DEBIT', true);

ALTER TABLE journal_entry DROP CONSTRAINT ck_entry_origin;
ALTER TABLE journal_entry ADD CONSTRAINT ck_entry_origin
    CHECK (origin IN ('MANUAL', 'TAX_DOCUMENT', 'TAX_PERIOD', 'REVERSAL', 'TAX_CREDIT', 'SIMPLIFIED_TAX'));

-- ----------------------------------------------------------------------------- nota em homologação
-- Nota de teste não é venda: fica na lista de notas e não vira documento, lançamento nem apuração.
ALTER TABLE invoice ALTER COLUMN tax_document_id DROP NOT NULL;
ALTER TABLE invoice ADD CONSTRAINT ck_invoice_document
    CHECK (environment = 'TEST' OR tax_document_id IS NOT NULL);

-- ----------------------------------------------------------------------------- imutabilidade
-- Partida só entra na transação que criou o lançamento. A conferência de débito e crédito não
-- bastava: um par balanceado acrescentado depois mudava o valor sem deixar rastro.
CREATE FUNCTION forbid_late_entry_line() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM journal_entry l
                    WHERE l.id = NEW.entry_id AND l.xmin = pg_current_xact_id()::xid) THEN
        RAISE EXCEPTION 'Lançamento % já gravado não recebe partida nova', NEW.entry_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER trg_entry_line_same_transaction BEFORE INSERT ON journal_entry_line
    FOR EACH ROW EXECUTE FUNCTION forbid_late_entry_line();

CREATE FUNCTION require_entry_lines() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    IF (SELECT count(*) FROM journal_entry_line WHERE entry_id = NEW.id) < 2 THEN
        RAISE EXCEPTION 'Lançamento % sem partidas', NEW.id USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE CONSTRAINT TRIGGER trg_entry_has_lines AFTER INSERT ON journal_entry
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION require_entry_lines();

-- Depois de gravada, a linha só muda nas colunas listadas no gatilho. O resto é recusado.
CREATE FUNCTION only_columns_may_change() RETURNS trigger
    LANGUAGE plpgsql
AS $$
DECLARE
    allowed text[] := TG_ARGV;
BEGIN
    IF (to_jsonb(NEW) - allowed) IS DISTINCT FROM (to_jsonb(OLD) - allowed) THEN
        RAISE EXCEPTION '% não pode ser alterado depois de gravado', TG_TABLE_NAME
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER trg_document_immutable BEFORE UPDATE ON tax_document
    FOR EACH ROW EXECUTE FUNCTION only_columns_may_change(
        'status', 'cancelled_at', 'cancel_reason', 'credit_status', 'credit_period', 'credit_source', 'credit_confirmation_id',
        'credited_cbs', 'credited_ibs', 'version');
CREATE TRIGGER trg_closing_immutable BEFORE UPDATE ON tax_period_closing
    FOR EACH ROW EXECUTE FUNCTION only_columns_may_change('status', 'reopened_at', 'reopened_by', 'reopen_reason', 'version');

-- Cancelar e reabrir não têm volta: o caminho é registrar ou fechar de novo.
CREATE FUNCTION forbid_undo() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION '% já está como % e não muda mais', TG_TABLE_NAME, OLD.status
        USING ERRCODE = 'integrity_constraint_violation';
END
$$;
CREATE TRIGGER trg_document_cancelled_final BEFORE UPDATE ON tax_document
    FOR EACH ROW WHEN (OLD.status = 'CANCELLED') EXECUTE FUNCTION forbid_undo();
CREATE TRIGGER trg_closing_reopened_final BEFORE UPDATE ON tax_period_closing
    FOR EACH ROW WHEN (OLD.status = 'REOPENED') EXECUTE FUNCTION forbid_undo();
REVOKE UPDATE ON tax_document_item FROM razao_app;

-- ----------------------------------------------------------------------------- trilha de auditoria
-- Escrita por gatilho, não pela aplicação: vale também para quem altera por SQL com o usuário dela.
CREATE TABLE audit_log (
    id         bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tenant_id  uuid         NOT NULL,
    company_id uuid,
    at         timestamptz  NOT NULL DEFAULT now(),
    user_id    varchar(64),
    user_name  varchar(120) NOT NULL,
    record     varchar(40)  NOT NULL,
    record_id  uuid         NOT NULL,
    operation  varchar(6)   NOT NULL CHECK (operation IN ('INSERT', 'UPDATE', 'DELETE')),
    -- Só o que mudou, como {"coluna": [antes, depois]}.
    changes    jsonb
);
CREATE INDEX ix_audit_company ON audit_log (tenant_id, company_id, id DESC);
CREATE INDEX ix_audit_record ON audit_log (record_id, id);

CREATE FUNCTION write_audit() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp
AS $$
DECLARE
    -- Colunas que não vão para a trilha: documentos grandes, segredos e controle interno.
    hidden  text[] := ARRAY['xml', 'pending_payload', 'xmin', 'version', 'certificate', 'certificate_password', 'client_secret'];
    new_row     jsonb  := CASE WHEN TG_OP <> 'DELETE' THEN to_jsonb(NEW) - hidden END;
    old_row   jsonb  := CASE WHEN TG_OP <> 'INSERT' THEN to_jsonb(OLD) - hidden END;
    row_data    jsonb  := coalesce(new_row, old_row);
    changed jsonb;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        SELECT jsonb_object_agg(n.key, jsonb_build_array(old_row -> n.key, n.value)) INTO changed
          FROM jsonb_each(new_row) n
         WHERE n.value IS DISTINCT FROM old_row -> n.key;
        IF changed IS NULL THEN
            RETURN NULL;
        END IF;
    END IF;
    INSERT INTO audit_log (tenant_id, company_id, user_id, user_name, record, record_id, operation, changes)
    VALUES ((row_data ->> 'tenant_id')::uuid,
            coalesce(row_data ->> 'company_id', row_data ->> 'head_company_id',
                     CASE WHEN TG_TABLE_NAME = 'company' THEN row_data ->> 'id' END)::uuid,
            app_user_id(), app_user_name(), TG_TABLE_NAME,
            coalesce(row_data ->> 'id', row_data ->> 'company_id')::uuid, TG_OP, changed);
    RETURN NULL;
END
$$;

DO $$
DECLARE
    name text;
BEGIN
    FOREACH name IN ARRAY ARRAY['company', 'tax_document', 'journal_entry', 'tax_period_closing',
                                  'invoice_profile', 'invoice_settings', 'invoice']
    LOOP
        EXECUTE format('CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION write_audit()', name);
    END LOOP;
END
$$;

-- ----------------------------------------------------------------------------- reenvio sem repetir
-- Resposta guardada por chave de idempotência: o mesmo pedido reenviado recebe a mesma resposta.
CREATE TABLE idempotency_key (
    tenant_id    uuid         NOT NULL,
    key          varchar(80)  NOT NULL,
    request_hash varchar(64)  NOT NULL,
    status       integer,
    location     varchar(300),
    body         text,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, key)
);
CREATE INDEX ix_idempotency_created ON idempotency_key (created_at);

-- ----------------------------------------------------------------------------- outbox por escritório
-- Com escritório na sessão, só os eventos dele. Sem escritório (reenvio agendado), todos.
ALTER TABLE event_publication ADD COLUMN tenant_id uuid DEFAULT app_tenant();
ALTER TABLE event_publication ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON event_publication
    USING (app_tenant() IS NULL OR tenant_id = app_tenant())
    WITH CHECK (app_tenant() IS NULL OR tenant_id = app_tenant());

-- ----------------------------------------------------------------------------- RLS e permissões
DO $$
DECLARE
    name text;
BEGIN
    FOREACH name IN ARRAY ARRAY['tax_period_closing', 'tax_period_closing_company', 'audit_log', 'idempotency_key']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', name);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', name);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant())', name);
    END LOOP;
END
$$;
ALTER TABLE company          FORCE ROW LEVEL SECURITY;
ALTER TABLE tax_document FORCE ROW LEVEL SECURITY;

GRANT EXECUTE ON FUNCTION app_user_id(), app_user_name() TO razao_app;
GRANT SELECT ON tax_rate, audit_log TO razao_app;
GRANT SELECT, INSERT, UPDATE ON tax_period_closing TO razao_app;
GRANT SELECT, INSERT ON tax_period_closing_company TO razao_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON idempotency_key TO razao_app;
