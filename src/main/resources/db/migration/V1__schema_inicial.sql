-- =====================================================================================
-- Razão: schema inicial
--
-- Executado pelo dono do schema (razao_owner). A aplicação conecta como razao_app, que:
--   * não é dono das tabelas e não tem BYPASSRLS, então fica sujeito ao Row Level Security;
--   * não tem UPDATE/DELETE em lancamento/partida: escrituração é imutável no banco,
--     não só no código. Correção é feita por estorno.
-- O papel razao_app é criado pela infraestrutura (CloudNativePG / init do compose).
-- =====================================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'razao_app') THEN
        CREATE ROLE razao_app NOLOGIN;
    END IF;
END
$$;

-- Escritório da sessão. Vazio/ausente vira NULL e nenhuma política casa (fail closed).
CREATE FUNCTION app_escritorio() RETURNS uuid
    LANGUAGE sql STABLE
AS $$ SELECT nullif(current_setting('app.escritorio_id', true), '')::uuid $$;

-- ----------------------------------------------------------------------------- empresas
CREATE TABLE empresa (
    id             uuid         PRIMARY KEY,
    escritorio_id  uuid         NOT NULL,
    cnpj           varchar(14)  NOT NULL,
    razao_social   varchar(200) NOT NULL,
    uf             varchar(2)   NOT NULL,
    municipio_ibge integer      NOT NULL CHECK (municipio_ibge BETWEEN 1000000 AND 9999999),
    regime         varchar(20)  NOT NULL,
    criado_em      timestamptz  NOT NULL,
    versao         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uk_empresa_cnpj UNIQUE (escritorio_id, cnpj)
);

-- ----------------------------------------------------------------------------- fiscal
CREATE TABLE documento_fiscal (
    id               uuid          PRIMARY KEY,
    escritorio_id    uuid          NOT NULL,
    empresa_id       uuid          NOT NULL REFERENCES empresa (id),
    tipo             varchar(10)   NOT NULL CHECK (tipo IN ('ENTRADA', 'SAIDA')),
    modelo           varchar(2)    NOT NULL,
    chave_acesso     varchar(44),
    numero           varchar(20)   NOT NULL,
    emitido_em       timestamptz   NOT NULL,
    competencia      date          NOT NULL,
    valor_operacao   numeric(15,2) NOT NULL,
    cbs              numeric(15,2) NOT NULL,
    ibs_uf           numeric(15,2) NOT NULL,
    ibs_mun          numeric(15,2) NOT NULL,
    imposto_seletivo numeric(15,2) NOT NULL,
    calculo_simulado boolean       NOT NULL,
    criado_em        timestamptz   NOT NULL,
    versao           bigint        NOT NULL DEFAULT 0,
    -- A mesma NF-e é saída de uma empresa e entrada de outra (às vezes do mesmo escritório).
    CONSTRAINT uk_documento_chave UNIQUE (empresa_id, chave_acesso)
);
CREATE INDEX ix_documento_empresa_competencia ON documento_fiscal (empresa_id, competencia);

CREATE TABLE item_documento (
    id                uuid          PRIMARY KEY,
    escritorio_id     uuid          NOT NULL,
    documento_id      uuid          NOT NULL REFERENCES documento_fiscal (id),
    numero            integer       NOT NULL,
    descricao         varchar(500)  NOT NULL,
    ncm               varchar(8),
    nbs               varchar(9),
    cst               varchar(3)    NOT NULL,
    c_class_trib      varchar(6)    NOT NULL,
    quantidade        numeric(15,4) NOT NULL,
    unidade           varchar(6)    NOT NULL,
    valor             numeric(15,2) NOT NULL,
    base_calculo      numeric(15,2) NOT NULL,
    aliquota_cbs      numeric(9,4)  NOT NULL,
    cbs               numeric(15,2) NOT NULL,
    aliquota_ibs_uf   numeric(9,4)  NOT NULL,
    ibs_uf            numeric(15,2) NOT NULL,
    aliquota_ibs_mun  numeric(9,4)  NOT NULL,
    ibs_mun           numeric(15,2) NOT NULL,
    imposto_seletivo  numeric(15,2) NOT NULL,
    memoria_calculo   text,
    CONSTRAINT uk_item_numero UNIQUE (documento_id, numero),
    CONSTRAINT ck_item_ncm_ou_nbs CHECK ((ncm IS NULL) <> (nbs IS NULL))
);

-- ----------------------------------------------------------------------------- contabilidade
CREATE TABLE conta (
    codigo    varchar(20)  PRIMARY KEY,
    nome      varchar(200) NOT NULL,
    grupo     varchar(30)  NOT NULL CHECK (grupo IN ('ATIVO', 'PASSIVO', 'PATRIMONIO_LIQUIDO', 'RECEITA', 'DESPESA')),
    natureza  varchar(10)  NOT NULL CHECK (natureza IN ('DEVEDORA', 'CREDORA')),
    analitica boolean      NOT NULL
);

CREATE TABLE lancamento (
    id            uuid         PRIMARY KEY,
    escritorio_id uuid         NOT NULL,
    empresa_id    uuid         NOT NULL REFERENCES empresa (id),
    data          date         NOT NULL,
    historico     varchar(500) NOT NULL,
    origem        varchar(20)  NOT NULL CHECK (origem IN ('MANUAL', 'DOCUMENTO_FISCAL', 'APURACAO', 'ESTORNO')),
    origem_id     uuid,
    criado_em     timestamptz  NOT NULL,
    -- Idempotência do consumo de eventos e "um estorno por lançamento".
    CONSTRAINT uk_lancamento_origem UNIQUE (escritorio_id, origem, origem_id)
);
CREATE INDEX ix_lancamento_empresa_data ON lancamento (empresa_id, data);

CREATE TABLE partida (
    id            uuid          PRIMARY KEY,
    escritorio_id uuid          NOT NULL,
    lancamento_id uuid          NOT NULL REFERENCES lancamento (id),
    conta_codigo  varchar(20)   NOT NULL REFERENCES conta (codigo),
    tipo          varchar(1)    NOT NULL CHECK (tipo IN ('D', 'C')),
    valor         numeric(15,2) NOT NULL CHECK (valor > 0)
);
CREATE INDEX ix_partida_lancamento ON partida (lancamento_id);
CREATE INDEX ix_partida_conta ON partida (conta_codigo);

-- Partidas dobradas garantidas pelo banco, no COMMIT (constraint trigger adiada):
-- mesmo um INSERT feito por fora da aplicação não deixa um lançamento desbalanceado.
CREATE FUNCTION verificar_partidas_dobradas() RETURNS trigger
    LANGUAGE plpgsql
AS $$
DECLARE
    debitos  numeric;
    creditos numeric;
BEGIN
    SELECT coalesce(sum(valor) FILTER (WHERE tipo = 'D'), 0),
           coalesce(sum(valor) FILTER (WHERE tipo = 'C'), 0)
      INTO debitos, creditos
      FROM partida
     WHERE lancamento_id = NEW.lancamento_id;

    IF debitos <> creditos THEN
        RAISE EXCEPTION 'Lançamento % desbalanceado: débitos %, créditos %', NEW.lancamento_id, debitos, creditos
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;

CREATE CONSTRAINT TRIGGER trg_partidas_dobradas
    AFTER INSERT ON partida
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION verificar_partidas_dobradas();

-- ----------------------------------------------------------------------------- apuração
CREATE TABLE apuracao (
    id                   uuid          PRIMARY KEY,
    escritorio_id        uuid          NOT NULL,
    empresa_id           uuid          NOT NULL REFERENCES empresa (id),
    competencia          date          NOT NULL CHECK (extract(day FROM competencia) = 1),
    debito_cbs           numeric(15,2) NOT NULL DEFAULT 0,
    credito_cbs          numeric(15,2) NOT NULL DEFAULT 0,
    debito_ibs           numeric(15,2) NOT NULL DEFAULT 0,
    credito_ibs          numeric(15,2) NOT NULL DEFAULT 0,
    imposto_seletivo     numeric(15,2) NOT NULL DEFAULT 0,
    credito_anterior_cbs numeric(15,2) NOT NULL DEFAULT 0,
    credito_anterior_ibs numeric(15,2) NOT NULL DEFAULT 0,
    qtd_documentos       integer       NOT NULL DEFAULT 0,
    status               varchar(10)   NOT NULL DEFAULT 'ABERTA' CHECK (status IN ('ABERTA', 'FECHADA')),
    fechada_em           timestamptz,
    versao               bigint        NOT NULL DEFAULT 0,
    CONSTRAINT uk_apuracao_competencia UNIQUE (empresa_id, competencia)
);

CREATE TABLE apuracao_documento (
    documento_id  uuid        PRIMARY KEY,
    escritorio_id uuid        NOT NULL,
    apuracao_id   uuid        NOT NULL REFERENCES apuracao (id),
    extemporaneo  boolean     NOT NULL,
    registrado_em timestamptz NOT NULL DEFAULT now()
);

-- ----------------------------------------------------------------------------- outbox (Spring Modulith, schema v2)
CREATE TABLE event_publication (
    id                     uuid        NOT NULL PRIMARY KEY,
    listener_id            text        NOT NULL,
    event_type             text        NOT NULL,
    serialized_event       text        NOT NULL,
    publication_date       timestamptz NOT NULL,
    completion_date        timestamptz,
    status                 text,
    completion_attempts    integer,
    last_resubmission_date timestamptz
);
CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);

-- ----------------------------------------------------------------------------- Row Level Security
DO $$
DECLARE
    tabela text;
BEGIN
    FOREACH tabela IN ARRAY ARRAY['empresa', 'documento_fiscal', 'item_documento', 'lancamento', 'partida',
                                  'apuracao', 'apuracao_documento']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tabela);
        -- FORCE: a política vale até para o dono da tabela.
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tabela);
        EXECUTE format(
            'CREATE POLICY isolamento_escritorio ON %I USING (escritorio_id = app_escritorio()) WITH CHECK (escritorio_id = app_escritorio())',
            tabela);
    END LOOP;
END
$$;

-- ----------------------------------------------------------------------------- permissões da aplicação
GRANT USAGE ON SCHEMA public TO razao_app;
GRANT EXECUTE ON FUNCTION app_escritorio() TO razao_app;
GRANT SELECT, INSERT, UPDATE ON empresa, documento_fiscal, item_documento, apuracao TO razao_app;
GRANT SELECT, INSERT ON lancamento, partida, apuracao_documento TO razao_app;
GRANT SELECT ON conta TO razao_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON event_publication TO razao_app;
