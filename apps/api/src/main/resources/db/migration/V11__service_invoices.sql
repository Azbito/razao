-- =====================================================================================
-- NFS-e: emissão pelo padrão nacional, cancelamento e importação. O documento fiscal passa a
-- guardar o ISS e o que o cliente retém na fonte.
-- =====================================================================================

-- ----------------------------------------------------------------------------- plano de contas
INSERT INTO account (code, name, category, normal_side, postable) VALUES
    ('1.1.4.08', 'Tributos federais retidos a compensar',          'ASSET',     'DEBIT',  true),
    ('2.1.3.11', 'ISS retido de prestadores a recolher',           'LIABILITY', 'CREDIT', true),
    ('2.1.3.12', 'Tributos federais retidos de prestadores a recolher', 'LIABILITY', 'CREDIT', true);

-- ----------------------------------------------------------------------------- documento fiscal
ALTER TABLE tax_document
    ADD COLUMN iss              numeric(15,2) NOT NULL DEFAULT 0 CHECK (iss >= 0),
    -- Parte do ISS que o cliente segura e recolhe no lugar de quem prestou.
    ADD COLUMN iss_withheld     numeric(15,2) NOT NULL DEFAULT 0 CHECK (iss_withheld >= 0),
    -- IRRF, INSS, CSLL, PIS e COFINS retidos na fonte, somados.
    ADD COLUMN federal_withheld numeric(15,2) NOT NULL DEFAULT 0 CHECK (federal_withheld >= 0),
    ADD CONSTRAINT ck_document_withheld CHECK (iss_withheld <= iss AND iss_withheld + federal_withheld <= document_total);

-- NFS-e anterior a outubro de 2026 pode vir sem NBS: aí o serviço é o código da lista nacional.
ALTER TABLE tax_document_item
    ADD COLUMN service_list_code varchar(6),
    DROP CONSTRAINT ck_item_commodity_or_service,
    ADD CONSTRAINT ck_item_commodity_or_service
        CHECK ((commodity_code IS NULL) <> (service_code IS NULL AND service_list_code IS NULL));

-- ----------------------------------------------------------------------------- dados da empresa
CREATE TABLE service_settings (
    company_id             uuid        PRIMARY KEY REFERENCES company (id),
    tenant_id              uuid        NOT NULL,
    -- Só quando a prefeitura mantém a empresa no cadastro nacional; senão a nota é recusada.
    municipal_registration varchar(15),
    series                 integer     NOT NULL CHECK (series BETWEEN 1 AND 49999),
    next_number            bigint      NOT NULL CHECK (next_number BETWEEN 1 AND 999999999999999),
    environment            varchar(12) NOT NULL CHECK (environment IN ('TEST', 'PRODUCTION')),
    micro_entrepreneur     boolean     NOT NULL,
    -- O município do serviço não informou a alíquota ao sistema nacional: a nota precisa levá-la.
    sends_iss_rate         boolean     NOT NULL,
    version                bigint      NOT NULL DEFAULT 0
);

-- ----------------------------------------------------------------------------- serviços do escritório
CREATE TABLE service_profile (
    id                  uuid         PRIMARY KEY,
    tenant_id           uuid         NOT NULL,
    name                varchar(80)  NOT NULL,
    service_list_code   varchar(6)   NOT NULL CHECK (service_list_code ~ '^\d{6}$'),
    city_service_code   varchar(3)   CHECK (city_service_code ~ '^\d{3}$'),
    service_code        varchar(9)   NOT NULL CHECK (service_code ~ '^\d{9}$'),
    operation_indicator varchar(6)   CHECK (operation_indicator ~ '^\d{6}$'),
    tax_situation       varchar(3)   NOT NULL,
    tax_classification  varchar(6)   NOT NULL,
    activity_code       varchar(2),
    iss_rate            numeric(4,2) NOT NULL CHECK (iss_rate BETWEEN 0 AND 5),
    description         varchar(2000) NOT NULL,
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uk_service_profile_name UNIQUE (tenant_id, name)
);

-- ----------------------------------------------------------------------------- NFS-e emitida aqui
CREATE TABLE service_invoice (
    id                  uuid          PRIMARY KEY,
    tenant_id           uuid          NOT NULL,
    company_id          uuid          NOT NULL REFERENCES company (id),
    tax_document_id     uuid          REFERENCES tax_document (id),
    profile_id          uuid          NOT NULL,
    environment         varchar(12)   NOT NULL CHECK (environment IN ('TEST', 'PRODUCTION')),
    status              varchar(12)   NOT NULL CHECK (status IN ('PENDING', 'AUTHORIZED', 'REJECTED', 'CANCELLING', 'CANCELLED')),
    -- A declaração (DPS) é numerada aqui; o número e a chave da NFS-e quem dá é o sistema nacional.
    series              integer       NOT NULL,
    declaration_number  bigint        NOT NULL,
    declaration_id      varchar(45)   NOT NULL,
    number              varchar(13),
    access_key          varchar(50),
    issued_at           timestamptz   NOT NULL,
    competence          date          NOT NULL,
    period              date          NOT NULL CHECK (extract(day FROM period) = 1),
    customer_tax_id     varchar(14)   NOT NULL,
    customer_name       varchar(150)  NOT NULL,
    -- Atividade do Simples Nacional com que a venda entra na apuração; nula no regime regular.
    activity_code       varchar(2),
    description         varchar(2000) NOT NULL,
    amount              numeric(15,2) NOT NULL CHECK (amount > 0),
    -- Antes da autorização são a previsão; depois, o que a NFS-e diz.
    iss                 numeric(15,2) NOT NULL,
    withheld            numeric(15,2) NOT NULL,
    cbs                 numeric(15,2) NOT NULL,
    ibs                 numeric(15,2) NOT NULL,
    -- O que o cliente paga: sem desconto e retenções, com CBS e IBS quando já são cobrados.
    net_amount          numeric(15,2) NOT NULL,
    authorized_at       timestamptz,
    status_code         varchar(10),
    status_reason       varchar(500),
    -- A declaração assinada enquanto aguarda; depois, a NFS-e assinada pelo sistema nacional.
    xml                 text          NOT NULL,
    cancel_code         varchar(1),
    cancel_reason       varchar(255),
    cancel_requested_by varchar(120),
    -- O pedido assinado enquanto aguarda; depois, o evento registrado.
    cancel_xml          text,
    cancelled_at        timestamptz,
    version             bigint        NOT NULL DEFAULT 0,
    CONSTRAINT uk_service_declaration UNIQUE (company_id, environment, series, declaration_number),
    CONSTRAINT ck_service_authorized CHECK (status IN ('PENDING', 'REJECTED')
        OR (number IS NOT NULL AND access_key IS NOT NULL AND authorized_at IS NOT NULL)),
    CONSTRAINT ck_service_document CHECK (environment = 'TEST' OR status IN ('PENDING', 'REJECTED') OR tax_document_id IS NOT NULL),
    CONSTRAINT ck_service_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    CONSTRAINT ck_service_cancelling CHECK (status NOT IN ('CANCELLING', 'CANCELLED') OR cancel_xml IS NOT NULL)
);
CREATE UNIQUE INDEX uk_service_invoice_key ON service_invoice (company_id, access_key) WHERE access_key IS NOT NULL;
CREATE INDEX ix_service_invoice_period ON service_invoice (company_id, period, issued_at DESC);
CREATE INDEX ix_service_invoice_open ON service_invoice (company_id, period) WHERE status IN ('PENDING', 'CANCELLING');

CREATE TRIGGER trg_service_pending BEFORE UPDATE ON service_invoice
    FOR EACH ROW WHEN (OLD.status = 'PENDING') EXECUTE FUNCTION only_columns_may_change(
        'status', 'number', 'access_key', 'authorized_at', 'xml', 'tax_document_id', 'status_code', 'status_reason',
        'iss', 'withheld', 'cbs', 'ibs', 'net_amount', 'version');
CREATE TRIGGER trg_service_authorized BEFORE UPDATE ON service_invoice
    FOR EACH ROW WHEN (OLD.status IN ('AUTHORIZED', 'CANCELLING')) EXECUTE FUNCTION only_columns_may_change(
        'status', 'status_code', 'status_reason', 'cancel_code', 'cancel_reason', 'cancel_requested_by', 'cancel_xml',
        'cancelled_at', 'version');
CREATE TRIGGER trg_service_final BEFORE UPDATE ON service_invoice
    FOR EACH ROW WHEN (OLD.status IN ('REJECTED', 'CANCELLED')) EXECUTE FUNCTION forbid_undo();
-- Nota autorizada só pode ser cancelada. A da NF-e (V8) deixava voltar para "aguardando" ou "recusada".
CREATE TRIGGER trg_service_only_cancels BEFORE UPDATE ON service_invoice
    FOR EACH ROW WHEN (OLD.status IN ('AUTHORIZED', 'CANCELLING') AND NEW.status IN ('PENDING', 'REJECTED'))
    EXECUTE FUNCTION forbid_undo();
CREATE TRIGGER trg_invoice_only_cancels BEFORE UPDATE ON invoice
    FOR EACH ROW WHEN (OLD.status IN ('AUTHORIZED', 'CANCELLING') AND NEW.status IN ('PENDING', 'REJECTED'))
    EXECUTE FUNCTION forbid_undo();

-- ----------------------------------------------------------------------------- trilha, RLS e permissões
-- O pedido de cancelamento assinado é um documento inteiro: fica fora da trilha, como os outros XML.
CREATE OR REPLACE FUNCTION write_audit() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, pg_temp
AS $$
DECLARE
    -- Colunas que não vão para a trilha: documentos grandes, segredos e controle interno.
    hidden   text[] := ARRAY['xml', 'cancel_xml', 'pending_payload', 'xmin', 'version', 'certificate', 'certificate_password',
                             'client_secret'];
    new_row  jsonb  := CASE WHEN TG_OP <> 'DELETE' THEN to_jsonb(NEW) - hidden END;
    old_row  jsonb  := CASE WHEN TG_OP <> 'INSERT' THEN to_jsonb(OLD) - hidden END;
    row_data jsonb  := coalesce(new_row, old_row);
    changed  jsonb;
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
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['service_settings', 'service_profile', 'service_invoice'] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant())', t);
        EXECUTE format('CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION write_audit()', t);
    END LOOP;
END
$$;
GRANT SELECT, INSERT, UPDATE ON service_settings, service_invoice TO razao_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON service_profile TO razao_app;
