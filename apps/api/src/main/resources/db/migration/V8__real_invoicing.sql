-- =====================================================================================
-- Emissão de verdade: certificado A1 por empresa, nota com situação (aguardando, autorizada,
-- rejeitada, cancelada), eventos da NF-e e fila de trabalho para quando a SEFAZ não responde.
-- =====================================================================================
-- ----------------------------------------------------------------------------- fila de trabalho
-- O que precisa ser tentado de novo mais tarde. A linha nasce na mesma transação do registro a que
-- se refere e some quando o trabalho termina.
CREATE TABLE scheduled_work (
    id         uuid         PRIMARY KEY,
    tenant_id  uuid         NOT NULL,
    kind       varchar(40)  NOT NULL,
    record_id  uuid         NOT NULL,
    run_after  timestamptz  NOT NULL,
    attempts   integer      NOT NULL DEFAULT 0,
    last_error varchar(500),
    created_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uk_scheduled_work UNIQUE (kind, record_id)
);
CREATE INDEX ix_scheduled_work_due ON scheduled_work (run_after);
ALTER TABLE scheduled_work ENABLE ROW LEVEL SECURITY;
ALTER TABLE scheduled_work FORCE ROW LEVEL SECURITY;
-- Como o outbox: com escritório na sessão, só o dele; o trabalhador agendado (sem escritório) vê todos.
CREATE POLICY tenant_isolation ON scheduled_work
    USING (app_tenant() IS NULL OR tenant_id = app_tenant())
    WITH CHECK (app_tenant() IS NULL OR tenant_id = app_tenant());
GRANT SELECT, INSERT, UPDATE, DELETE ON scheduled_work TO razao_app;

-- ----------------------------------------------------------------------------- certificado digital
-- Um A1 por raiz do CNPJ: serve para a matriz e as filiais. Arquivo e senha ficam cifrados pela
-- aplicação (AES-GCM); a chave não está no banco.
CREATE TABLE company_certificate (
    id                   uuid         PRIMARY KEY,
    tenant_id            uuid         NOT NULL,
    company_id           uuid         NOT NULL REFERENCES company (id),
    tax_id_root          varchar(8)   NOT NULL,
    tax_id               varchar(14)  NOT NULL,
    subject              varchar(300) NOT NULL,
    issuer               varchar(300) NOT NULL,
    valid_from           timestamptz  NOT NULL,
    valid_to             timestamptz  NOT NULL,
    certificate          bytea        NOT NULL,
    certificate_password bytea        NOT NULL,
    uploaded_at          timestamptz  NOT NULL,
    uploaded_by          varchar(120) NOT NULL,
    version              bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uk_certificate_root UNIQUE (tenant_id, tax_id_root)
);
ALTER TABLE company_certificate ENABLE ROW LEVEL SECURITY;
ALTER TABLE company_certificate FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON company_certificate
    USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant());
CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON company_certificate
    FOR EACH ROW EXECUTE FUNCTION write_audit();
GRANT SELECT, INSERT, UPDATE, DELETE ON company_certificate TO razao_app;

-- ----------------------------------------------------------------------------- nota fiscal
ALTER TABLE invoice DROP CONSTRAINT ck_invoice_status;
ALTER TABLE invoice
    ADD CONSTRAINT ck_invoice_status CHECK (status IN ('PENDING', 'AUTHORIZED', 'REJECTED', 'CANCELLING', 'CANCELLED')),
    ALTER COLUMN protocol     DROP NOT NULL,
    ALTER COLUMN authorized_at DROP NOT NULL,
    -- Enquanto aguarda guarda a NF-e assinada; depois, o nfeProc (NF-e + protocolo).
    ADD COLUMN status_code     varchar(3),
    ADD COLUMN status_reason   varchar(500),
    -- O que o módulo fiscal precisa para registrar a venda quando a autorização chegar.
    ADD COLUMN pending_payload text,
    ADD COLUMN cancelled_at    timestamptz,
    ADD COLUMN version         bigint NOT NULL DEFAULT 0;

ALTER TABLE invoice DROP CONSTRAINT ck_invoice_document;
ALTER TABLE invoice
    ADD CONSTRAINT ck_invoice_document CHECK (
        environment = 'TEST' OR status IN ('PENDING', 'REJECTED') OR tax_document_id IS NOT NULL),
    ADD CONSTRAINT ck_invoice_protocol CHECK (status IN ('PENDING', 'REJECTED') OR protocol IS NOT NULL),
    ADD CONSTRAINT ck_invoice_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL));

-- Homologação e produção têm numerações separadas, e o número da rejeitada fica livre.
ALTER TABLE invoice DROP CONSTRAINT uk_invoice_number;
CREATE UNIQUE INDEX uk_invoice_number ON invoice (company_id, environment, series, number) WHERE status <> 'REJECTED';
CREATE INDEX ix_invoice_open ON invoice (company_id, period) WHERE status IN ('PENDING', 'CANCELLING');

-- Enquanto aguarda, só o resultado da SEFAZ entra. Autorizada, só o cancelamento.
CREATE TRIGGER trg_invoice_pending BEFORE UPDATE ON invoice
    FOR EACH ROW WHEN (OLD.status = 'PENDING') EXECUTE FUNCTION only_columns_may_change(
        'status', 'protocol', 'authorized_at', 'xml', 'tax_document_id', 'status_code', 'status_reason',
        'pending_payload', 'version');
CREATE TRIGGER trg_invoice_authorized BEFORE UPDATE ON invoice
    FOR EACH ROW WHEN (OLD.status IN ('AUTHORIZED', 'CANCELLING')) EXECUTE FUNCTION only_columns_may_change(
        'status', 'cancelled_at', 'version');
CREATE TRIGGER trg_invoice_final BEFORE UPDATE ON invoice
    FOR EACH ROW WHEN (OLD.status IN ('REJECTED', 'CANCELLED')) EXECUTE FUNCTION forbid_undo();
GRANT UPDATE ON invoice TO razao_app;

-- ----------------------------------------------------------------------------- eventos da NF-e
CREATE TABLE invoice_event (
    id              uuid          PRIMARY KEY,
    tenant_id       uuid          NOT NULL,
    company_id      uuid          NOT NULL REFERENCES company (id),
    invoice_id      uuid          NOT NULL REFERENCES invoice (id),
    kind            varchar(12)   NOT NULL CHECK (kind IN ('CANCELLATION', 'CORRECTION')),
    sequence        integer       NOT NULL CHECK (sequence BETWEEN 1 AND 20),
    text            varchar(1000) NOT NULL,
    status          varchar(10)   NOT NULL CHECK (status IN ('PENDING', 'REGISTERED', 'REJECTED')),
    protocol        varchar(15),
    registered_at   timestamptz,
    status_code     varchar(3),
    status_reason   varchar(500),
    xml             text          NOT NULL,
    requested_at    timestamptz   NOT NULL,
    requested_by    varchar(120)  NOT NULL,
    version         bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ck_event_registered CHECK ((status = 'REGISTERED') = (registered_at IS NOT NULL))
);
CREATE UNIQUE INDEX uk_invoice_event ON invoice_event (invoice_id, kind, sequence) WHERE status <> 'REJECTED';
ALTER TABLE invoice_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice_event FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON invoice_event
    USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant());
CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON invoice_event
    FOR EACH ROW EXECUTE FUNCTION write_audit();
CREATE TRIGGER trg_event_immutable BEFORE UPDATE ON invoice_event
    FOR EACH ROW EXECUTE FUNCTION only_columns_may_change(
        'status', 'protocol', 'registered_at', 'status_code', 'status_reason', 'xml', 'version');
CREATE TRIGGER trg_event_final BEFORE UPDATE ON invoice_event
    FOR EACH ROW WHEN (OLD.status <> 'PENDING') EXECUTE FUNCTION forbid_undo();
GRANT SELECT, INSERT, UPDATE ON invoice_event TO razao_app;

-- ----------------------------------------------------------------------------- perfil de emissão
ALTER TABLE invoice_profile
    ALTER COLUMN icms_situation TYPE varchar(3),                   -- CSOSN do Simples tem 3 dígitos
    ADD COLUMN icms_base_reduction numeric(7,4),             -- pRedBC (CST 20)
    ADD COLUMN icms_benefit_code   varchar(10),              -- cBenef
    ADD COLUMN simplified_credit_rate numeric(7,4),          -- pCredSN (CSOSN 101)
    ADD COLUMN activity_code       varchar(2);               -- cAtivSN

-- Dentro do Simples, o MEI usa outro código de regime (CRT 4) e não destaca CBS nem IBS.
ALTER TABLE invoice_settings ADD COLUMN micro_entrepreneur boolean NOT NULL DEFAULT false;

-- ----------------------------------------------------------------------------- ICMS por estado
-- Alíquota geral de cada estado, para sugerir o diferencial (DIFAL) da venda a consumidor final de
-- outra UF. Há produtos com alíquota própria: por isso o pedido pode informar outra.
CREATE TABLE state_icms_rate (
    state      varchar(2)   NOT NULL,
    valid_from date         NOT NULL,
    rate       numeric(7,4) NOT NULL CHECK (rate BETWEEN 0 AND 100),
    fund_rate  numeric(7,4) NOT NULL DEFAULT 0 CHECK (fund_rate BETWEEN 0 AND 100),
    source     varchar(300) NOT NULL,
    PRIMARY KEY (state, valid_from)
);
INSERT INTO state_icms_rate (state, valid_from, rate, fund_rate, source)
SELECT v.state, DATE '2026-04-01', v.rate, v.fund, 'Alíquota geral publicada por tabelas privadas em 2026; confira no regulamento do estado'
  FROM (VALUES ('AC', 19, 0), ('AL', 20.5, 0), ('AM', 20, 0), ('AP', 18, 0), ('BA', 20.5, 0), ('CE', 20, 0), ('DF', 20, 0),
               ('ES', 17, 0), ('GO', 19, 0), ('MA', 23, 0), ('MG', 18, 0), ('MS', 17, 0), ('MT', 17, 0), ('PA', 19, 0),
               ('PB', 20, 0), ('PE', 20.5, 0), ('PI', 22.5, 0), ('PR', 19.5, 0), ('RJ', 20, 2), ('RN', 20, 0), ('RO', 19.5, 0),
               ('RR', 20, 0), ('RS', 17, 0), ('SC', 17, 0), ('SE', 19, 1), ('SP', 18, 0), ('TO', 20, 0))
       AS v (state, rate, fund);
GRANT SELECT ON state_icms_rate TO razao_app;

-- ----------------------------------------------------------------------------- Simples Nacional
-- Alíquotas efetivas do mês, por atividade, como saem do cálculo da guia única (PGDAS-D). Quem
-- informa é o contador: dependem da receita dos últimos 12 meses, que o sistema pode não ter.
CREATE TABLE simplified_tax_rate (
    tenant_id     uuid         NOT NULL,
    tax_id_root   varchar(8)   NOT NULL,
    period        date         NOT NULL CHECK (extract(day FROM period) = 1),
    activity_code varchar(2)   NOT NULL,
    total_rate    numeric(7,4) NOT NULL CHECK (total_rate BETWEEN 0 AND 100),
    cbs_rate      numeric(7,4) NOT NULL CHECK (cbs_rate >= 0),
    ibs_rate      numeric(7,4) NOT NULL CHECK (ibs_rate >= 0),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    updated_by    varchar(120) NOT NULL DEFAULT app_user_name(),
    PRIMARY KEY (tenant_id, tax_id_root, period, activity_code),
    CHECK (cbs_rate + ibs_rate <= total_rate)
);
ALTER TABLE simplified_tax_rate ENABLE ROW LEVEL SECURITY;
ALTER TABLE simplified_tax_rate FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON simplified_tax_rate
    USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant());
GRANT SELECT, INSERT, UPDATE, DELETE ON simplified_tax_rate TO razao_app;

ALTER TABLE tax_document_item   NO FORCE ROW LEVEL SECURITY;
ALTER TABLE tax_document NO FORCE ROW LEVEL SECURITY;
ALTER TABLE company          NO FORCE ROW LEVEL SECURITY;
ALTER TABLE tax_document_item ADD COLUMN activity_code varchar(2);
UPDATE tax_document_item i
   SET activity_code = CASE WHEN i.service_code IS NULL THEN '01' ELSE '07' END
  FROM tax_document d JOIN company e ON e.id = d.company_id
 WHERE d.id = i.document_id AND d.type = 'SALE' AND e.regime = 'SIMPLIFIED';
ALTER TABLE tax_document_item   FORCE ROW LEVEL SECURITY;
ALTER TABLE tax_document FORCE ROW LEVEL SECURITY;
ALTER TABLE company          FORCE ROW LEVEL SECURITY;

ALTER TABLE tax_period_closing_company ADD COLUMN simplified_tax numeric(15,2) NOT NULL DEFAULT 0;
