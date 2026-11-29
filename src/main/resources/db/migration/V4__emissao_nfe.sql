-- =====================================================================================
-- Emissão de NF-e: perfis de emissão do escritório, configuração por empresa e notas autorizadas.
-- =====================================================================================

-- Modelo reutilizável: o contador configura uma vez e liga às empresas.
CREATE TABLE perfil_emissao (
    id                         uuid         PRIMARY KEY,
    escritorio_id              uuid         NOT NULL,
    nome                       varchar(100) NOT NULL,
    padrao                     boolean      NOT NULL DEFAULT false,
    natureza_operacao          varchar(60)  NOT NULL,
    cfop_interno               varchar(4)   NOT NULL,
    cfop_interestadual         varchar(4)   NOT NULL,
    finalidade                 smallint     NOT NULL,
    consumidor_final           boolean      NOT NULL,
    presenca                   smallint     NOT NULL,
    modalidade_frete           smallint     NOT NULL,
    forma_pagamento            varchar(2)   NOT NULL,
    unidade_padrao             varchar(6)   NOT NULL,
    origem_mercadoria          smallint     NOT NULL,
    icms_cst                   varchar(2)   NOT NULL,
    icms_aliquota_interna      numeric(7,4),
    icms_aliquota_interestadual numeric(7,4),
    pis_cst                    varchar(2)   NOT NULL,
    pis_aliquota               numeric(7,4),
    cofins_cst                 varchar(2)   NOT NULL,
    cofins_aliquota            numeric(7,4),
    ibs_cbs_cst                varchar(3)   NOT NULL,
    c_class_trib               varchar(6)   NOT NULL,
    informacoes_complementares varchar(2000),
    criado_em                  timestamptz  NOT NULL,
    versao                     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uk_perfil_nome UNIQUE (escritorio_id, nome)
);
-- No máximo um perfil padrão por escritório.
CREATE UNIQUE INDEX uk_perfil_padrao ON perfil_emissao (escritorio_id) WHERE padrao;

-- Dados de emissão que são da empresa (não do perfil): IE, endereço, série e numeração.
CREATE TABLE configuracao_emissao (
    empresa_id          uuid         PRIMARY KEY REFERENCES empresa (id),
    escritorio_id       uuid         NOT NULL,
    perfil_padrao_id    uuid         REFERENCES perfil_emissao (id),
    inscricao_estadual  varchar(14)  NOT NULL,
    logradouro          varchar(60)  NOT NULL,
    numero_endereco     varchar(60)  NOT NULL,
    complemento         varchar(60),
    bairro              varchar(60)  NOT NULL,
    municipio           varchar(60)  NOT NULL,
    cep                 varchar(8)   NOT NULL,
    serie               smallint     NOT NULL CHECK (serie BETWEEN 0 AND 999),
    proximo_numero      integer      NOT NULL CHECK (proximo_numero BETWEEN 1 AND 999999999),
    ambiente            varchar(12)  NOT NULL CHECK (ambiente IN ('HOMOLOGACAO', 'PRODUCAO')),
    versao              bigint       NOT NULL DEFAULT 0
);

-- Só notas autorizadas ficam aqui; rejeitada não consome número. O XML autorizado (nfeProc)
-- é o documento fiscal com validade jurídica e fica junto, na mesma transação.
CREATE TABLE nota_fiscal (
    id                     uuid          PRIMARY KEY,
    escritorio_id          uuid          NOT NULL,
    empresa_id             uuid          NOT NULL REFERENCES empresa (id),
    documento_fiscal_id    uuid          NOT NULL REFERENCES documento_fiscal (id),
    perfil_id              uuid          NOT NULL,
    serie                  smallint      NOT NULL,
    numero                 integer       NOT NULL,
    chave_acesso           varchar(44)   NOT NULL,
    emitida_em             timestamptz   NOT NULL,
    competencia            date          NOT NULL,
    ambiente               varchar(12)   NOT NULL,
    status                 varchar(12)   NOT NULL CHECK (status IN ('AUTORIZADA')),
    destinatario_documento varchar(14)   NOT NULL,
    destinatario_nome      varchar(60)   NOT NULL,
    valor_total            numeric(15,2) NOT NULL,
    cbs                    numeric(15,2) NOT NULL,
    ibs                    numeric(15,2) NOT NULL,
    protocolo              varchar(15)   NOT NULL,
    autorizada_em          timestamptz   NOT NULL,
    xml                    text          NOT NULL,
    CONSTRAINT uk_nota_numero UNIQUE (empresa_id, serie, numero),
    CONSTRAINT uk_nota_chave UNIQUE (chave_acesso)
);
CREATE INDEX ix_nota_empresa_competencia ON nota_fiscal (empresa_id, competencia);

DO $$
DECLARE
    tabela text;
BEGIN
    FOREACH tabela IN ARRAY ARRAY['perfil_emissao', 'configuracao_emissao', 'nota_fiscal']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tabela);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tabela);
        EXECUTE format(
            'CREATE POLICY isolamento_escritorio ON %I USING (escritorio_id = app_escritorio()) WITH CHECK (escritorio_id = app_escritorio())',
            tabela);
    END LOOP;
END
$$;

GRANT SELECT, INSERT, UPDATE, DELETE ON perfil_emissao TO razao_app;
GRANT SELECT, INSERT, UPDATE ON configuracao_emissao TO razao_app;
-- Nota autorizada não muda: cancelamento vira evento, não UPDATE.
GRANT SELECT, INSERT ON nota_fiscal TO razao_app;
