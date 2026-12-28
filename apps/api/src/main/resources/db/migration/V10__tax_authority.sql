-- =====================================================================================
-- Conversa com a Receita Federal (apuração assistida da CBS): a credencial da empresa, cada pedido
-- feito e o extrato nota a nota, para conferir com o que está registrado aqui.
-- =====================================================================================

-- ----------------------------------------------------------------------------- credencial
-- Uma por raiz do CNPJ. O segredo fica cifrado pela aplicação (AES-GCM); a chave não está no banco.
CREATE TABLE authority_credential (
    id            uuid         PRIMARY KEY,
    tenant_id     uuid         NOT NULL,
    company_id    uuid         NOT NULL REFERENCES company (id),
    tax_id_root   varchar(8)   NOT NULL,
    client_id     varchar(200) NOT NULL,
    client_secret bytea        NOT NULL,
    saved_at      timestamptz  NOT NULL,
    saved_by      varchar(120) NOT NULL,
    version       bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uk_authority_credential_root UNIQUE (tenant_id, tax_id_root)
);

-- A Receita dá dois acessos por hora a cada credencial: o token vale para todas as réplicas da API.
-- Fica fora da credencial para a renovação de hora em hora não encher a trilha de auditoria.
CREATE TABLE authority_token (
    credential_id uuid        PRIMARY KEY REFERENCES authority_credential (id) ON DELETE CASCADE,
    tenant_id     uuid        NOT NULL,
    token         bytea,
    obtained_at   timestamptz,
    expires_at    timestamptz
);

-- ----------------------------------------------------------------------------- pedidos
CREATE TABLE authority_request (
    id                uuid          PRIMARY KEY,
    tenant_id         uuid          NOT NULL,
    company_id        uuid          NOT NULL REFERENCES company (id),
    tax_id_root       varchar(8)    NOT NULL,
    kind              varchar(12)   NOT NULL CHECK (kind IN ('CREDITS', 'DEBITS', 'PAYMENT_SLIP')),
    status            varchar(10)   NOT NULL CHECK (status IN ('REQUESTED', 'WAITING', 'DONE', 'FAILED')),
    period            date,
    amount            numeric(15,2) CHECK (amount > 0),
    ticket            varchar(200),
    requested_at      timestamptz   NOT NULL,
    requested_by      varchar(120)  NOT NULL,
    finished_at       timestamptz,
    error_code        varchar(80),
    error_message     varchar(500),
    documents         integer,
    confirmed_credits integer,
    slip              jsonb,
    version           bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ck_authority_request_period CHECK ((kind = 'PAYMENT_SLIP') = (period IS NOT NULL)),
    CONSTRAINT ck_authority_request_finished CHECK ((status IN ('DONE', 'FAILED')) = (finished_at IS NOT NULL))
);
CREATE INDEX ix_authority_request_recent ON authority_request (tenant_id, tax_id_root, requested_at DESC);
-- Pedir de novo enquanto o primeiro não voltou gastaria a cota do dia à toa.
CREATE UNIQUE INDEX uk_authority_request_running
    ON authority_request (tenant_id, tax_id_root, kind, coalesce(period, date '1900-01-01'))
    WHERE status IN ('REQUESTED', 'WAITING');

-- ----------------------------------------------------------------------------- extrato
-- A última resposta da Receita, uma linha por chave. Cada consulta troca o extrato inteiro da raiz.
CREATE TABLE authority_statement (
    tenant_id    uuid        NOT NULL,
    tax_id_root  varchar(8)  NOT NULL,
    type         varchar(8)  NOT NULL CHECK (type IN ('SALE', 'PURCHASE')),
    generated_at timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, tax_id_root, type)
);
CREATE TABLE authority_statement_line (
    tenant_id   uuid          NOT NULL,
    tax_id_root varchar(8)    NOT NULL,
    type        varchar(8)    NOT NULL,
    access_key  varchar(100)  NOT NULL,
    model       varchar(2),
    period      date          NOT NULL,
    issued_at   timestamptz,
    assessed    numeric(15,2) NOT NULL,   -- CBS que a Receita apurou na nota
    settled     numeric(15,2) NOT NULL,   -- compra: crédito já liberado; venda: débito já pago
    pending     numeric(15,2) NOT NULL,   -- compra: crédito ainda preso; venda: débito em aberto
    PRIMARY KEY (tenant_id, tax_id_root, type, access_key),
    FOREIGN KEY (tenant_id, tax_id_root, type) REFERENCES authority_statement ON DELETE CASCADE
);

DO $$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['authority_credential', 'authority_token', 'authority_request', 'authority_statement',
                             'authority_statement_line'] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant())', t);
        EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON %I TO razao_app', t);
    END LOOP;
END
$$;

CREATE TRIGGER trg_audit AFTER INSERT OR UPDATE OR DELETE ON authority_credential
    FOR EACH ROW EXECUTE FUNCTION write_audit();
-- O andamento do pedido não interessa à trilha; quem pediu, sim.
CREATE TRIGGER trg_audit AFTER INSERT ON authority_request
    FOR EACH ROW EXECUTE FUNCTION write_audit();
