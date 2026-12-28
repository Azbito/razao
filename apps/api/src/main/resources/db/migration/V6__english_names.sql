-- =====================================================================================
-- Nomes do banco em inglês, como no resto do código. Só muda o nome: nenhum valor em dinheiro,
-- data ou documento é tocado. As V1 a V5 já rodaram e continuam como estavam.
--
-- As tabelas têm FORCE ROW LEVEL SECURITY, que vale até para o dono: sem desligar o FORCE, um
-- UPDATE feito aqui não enxergaria nenhuma linha e passaria em silêncio. Ele volta no fim.
-- =====================================================================================

-- O evento guardado no outbox leva o nome da classe Java. Com as classes renomeadas, um evento
-- antigo pendente nunca mais seria entregue, e o documento ficaria sem lançamento.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM event_publication WHERE completion_date IS NULL) THEN
        RAISE EXCEPTION 'Há eventos pendentes no outbox. Suba a versão anterior até event_publication esvaziar e atualize de novo.';
    END IF;
END
$$;

-- ----------------------------------------------------------------------------- escritório da sessão
ALTER FUNCTION app_escritorio() RENAME TO app_tenant;
CREATE OR REPLACE FUNCTION app_tenant() RETURNS uuid
    LANGUAGE sql STABLE
AS $$ SELECT nullif(current_setting('app.tenant_id', true), '')::uuid $$;

-- ----------------------------------------------------------------------------- empresa
ALTER TABLE empresa RENAME TO company;
ALTER TABLE company NO FORCE ROW LEVEL SECURITY;
ALTER TABLE company RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE company RENAME COLUMN cnpj TO tax_id;
ALTER TABLE company RENAME COLUMN razao_social TO legal_name;
ALTER TABLE company RENAME COLUMN uf TO state;
ALTER TABLE company RENAME COLUMN municipio_ibge TO city_code;
ALTER TABLE company RENAME COLUMN criado_em TO created_at;
ALTER TABLE company RENAME COLUMN versao TO version;
ALTER TABLE company RENAME COLUMN logo_chave TO logo_key;
ALTER TABLE company RENAME CONSTRAINT empresa_pkey TO company_pkey;
ALTER TABLE company RENAME CONSTRAINT empresa_municipio_ibge_check TO ck_company_city_code;
ALTER TABLE company RENAME CONSTRAINT uk_empresa_cnpj TO uk_company_tax_id;
UPDATE company SET regime = 'SIMPLIFIED' WHERE regime = 'SIMPLES_NACIONAL';

-- ----------------------------------------------------------------------------- documento fiscal
ALTER TABLE documento_fiscal RENAME TO tax_document;
ALTER TABLE tax_document NO FORCE ROW LEVEL SECURITY;
ALTER TABLE tax_document RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE tax_document RENAME COLUMN empresa_id TO company_id;
ALTER TABLE tax_document RENAME COLUMN tipo TO type;
ALTER TABLE tax_document RENAME COLUMN modelo TO model;
ALTER TABLE tax_document RENAME COLUMN chave_acesso TO access_key;
ALTER TABLE tax_document RENAME COLUMN numero TO number;
ALTER TABLE tax_document RENAME COLUMN emitido_em TO issued_at;
ALTER TABLE tax_document RENAME COLUMN competencia TO period;
ALTER TABLE tax_document RENAME COLUMN valor_operacao TO operation_amount;
ALTER TABLE tax_document RENAME COLUMN ibs_uf TO ibs_state;
ALTER TABLE tax_document RENAME COLUMN ibs_mun TO ibs_city;
ALTER TABLE tax_document RENAME COLUMN imposto_seletivo TO selective_tax;
ALTER TABLE tax_document RENAME COLUMN calculo_simulado TO simulated_calculation;
ALTER TABLE tax_document RENAME COLUMN criado_em TO created_at;
ALTER TABLE tax_document RENAME COLUMN versao TO version;
ALTER TABLE tax_document RENAME CONSTRAINT documento_fiscal_pkey TO tax_document_pkey;
ALTER TABLE tax_document RENAME CONSTRAINT documento_fiscal_empresa_id_fkey TO tax_document_company_id_fkey;
ALTER TABLE tax_document RENAME CONSTRAINT uk_documento_chave TO uk_document_access_key;
ALTER INDEX ix_documento_empresa_competencia RENAME TO ix_document_company_period;
ALTER TABLE tax_document DROP CONSTRAINT documento_fiscal_tipo_check;
UPDATE tax_document SET type = CASE type WHEN 'SAIDA' THEN 'SALE' ELSE 'PURCHASE' END;
ALTER TABLE tax_document ADD CONSTRAINT ck_document_type CHECK (type IN ('PURCHASE', 'SALE'));

ALTER TABLE item_documento RENAME TO tax_document_item;
ALTER TABLE tax_document_item RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE tax_document_item RENAME COLUMN documento_id TO document_id;
ALTER TABLE tax_document_item RENAME COLUMN numero TO number;
ALTER TABLE tax_document_item RENAME COLUMN descricao TO description;
ALTER TABLE tax_document_item RENAME COLUMN ncm TO commodity_code;
ALTER TABLE tax_document_item RENAME COLUMN nbs TO service_code;
ALTER TABLE tax_document_item RENAME COLUMN cst TO tax_situation;
ALTER TABLE tax_document_item RENAME COLUMN c_class_trib TO tax_classification;
ALTER TABLE tax_document_item RENAME COLUMN quantidade TO quantity;
ALTER TABLE tax_document_item RENAME COLUMN unidade TO unit;
ALTER TABLE tax_document_item RENAME COLUMN valor TO amount;
ALTER TABLE tax_document_item RENAME COLUMN base_calculo TO tax_base;
ALTER TABLE tax_document_item RENAME COLUMN aliquota_cbs TO cbs_rate;
ALTER TABLE tax_document_item RENAME COLUMN aliquota_ibs_uf TO ibs_state_rate;
ALTER TABLE tax_document_item RENAME COLUMN ibs_uf TO ibs_state;
ALTER TABLE tax_document_item RENAME COLUMN aliquota_ibs_mun TO ibs_city_rate;
ALTER TABLE tax_document_item RENAME COLUMN ibs_mun TO ibs_city;
ALTER TABLE tax_document_item RENAME COLUMN imposto_seletivo TO selective_tax;
ALTER TABLE tax_document_item RENAME COLUMN memoria_calculo TO calculation_note;
ALTER TABLE tax_document_item RENAME CONSTRAINT item_documento_pkey TO tax_document_item_pkey;
ALTER TABLE tax_document_item RENAME CONSTRAINT item_documento_documento_id_fkey TO tax_document_item_document_id_fkey;
ALTER TABLE tax_document_item RENAME CONSTRAINT uk_item_numero TO uk_item_number;
ALTER TABLE tax_document_item RENAME CONSTRAINT ck_item_ncm_ou_nbs TO ck_item_commodity_or_service;

-- ----------------------------------------------------------------------------- contabilidade
ALTER TABLE conta RENAME TO account;
ALTER TABLE account RENAME COLUMN codigo TO code;
ALTER TABLE account RENAME COLUMN nome TO name;
ALTER TABLE account RENAME COLUMN grupo TO category;
ALTER TABLE account RENAME COLUMN natureza TO normal_side;
ALTER TABLE account RENAME COLUMN analitica TO postable;
ALTER TABLE account RENAME CONSTRAINT conta_pkey TO account_pkey;
ALTER TABLE account DROP CONSTRAINT conta_grupo_check, DROP CONSTRAINT conta_natureza_check;
UPDATE account
   SET category    = CASE category WHEN 'ATIVO' THEN 'ASSET' WHEN 'PASSIVO' THEN 'LIABILITY' WHEN 'PATRIMONIO_LIQUIDO' THEN 'EQUITY'
                                   WHEN 'RECEITA' THEN 'REVENUE' ELSE 'EXPENSE' END,
       normal_side = CASE normal_side WHEN 'DEVEDORA' THEN 'DEBIT' ELSE 'CREDIT' END;
ALTER TABLE account
    ADD CONSTRAINT ck_account_category CHECK (category IN ('ASSET', 'LIABILITY', 'EQUITY', 'REVENUE', 'EXPENSE')),
    ADD CONSTRAINT ck_account_normal_side CHECK (normal_side IN ('DEBIT', 'CREDIT'));

ALTER TABLE lancamento RENAME TO journal_entry;
ALTER TABLE journal_entry NO FORCE ROW LEVEL SECURITY;
ALTER TABLE journal_entry RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE journal_entry RENAME COLUMN empresa_id TO company_id;
ALTER TABLE journal_entry RENAME COLUMN data TO posted_on;
ALTER TABLE journal_entry RENAME COLUMN historico TO memo;
ALTER TABLE journal_entry RENAME COLUMN origem TO origin;
ALTER TABLE journal_entry RENAME COLUMN origem_id TO origin_id;
ALTER TABLE journal_entry RENAME COLUMN criado_em TO created_at;
ALTER TABLE journal_entry RENAME CONSTRAINT lancamento_pkey TO journal_entry_pkey;
ALTER TABLE journal_entry RENAME CONSTRAINT lancamento_empresa_id_fkey TO journal_entry_company_id_fkey;
ALTER TABLE journal_entry RENAME CONSTRAINT uk_lancamento_origem TO uk_entry_origin;
ALTER INDEX ix_lancamento_empresa_data RENAME TO ix_entry_company_posted_on;
ALTER TABLE journal_entry DROP CONSTRAINT lancamento_origem_check;
UPDATE journal_entry
   SET origin = CASE origin WHEN 'DOCUMENTO_FISCAL' THEN 'TAX_DOCUMENT' WHEN 'APURACAO' THEN 'TAX_PERIOD' ELSE 'REVERSAL' END
 WHERE origin <> 'MANUAL';
ALTER TABLE journal_entry ADD CONSTRAINT ck_entry_origin CHECK (origin IN ('MANUAL', 'TAX_DOCUMENT', 'TAX_PERIOD', 'REVERSAL'));

ALTER TABLE partida RENAME TO journal_entry_line;
ALTER TABLE journal_entry_line RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE journal_entry_line RENAME COLUMN lancamento_id TO entry_id;
ALTER TABLE journal_entry_line RENAME COLUMN conta_codigo TO account_code;
ALTER TABLE journal_entry_line RENAME COLUMN tipo TO side;
ALTER TABLE journal_entry_line RENAME COLUMN valor TO amount;
ALTER TABLE journal_entry_line RENAME CONSTRAINT partida_pkey TO journal_entry_line_pkey;
ALTER TABLE journal_entry_line RENAME CONSTRAINT partida_lancamento_id_fkey TO journal_entry_line_entry_id_fkey;
ALTER TABLE journal_entry_line RENAME CONSTRAINT partida_conta_codigo_fkey TO journal_entry_line_account_code_fkey;
ALTER TABLE journal_entry_line RENAME CONSTRAINT partida_tipo_check TO ck_entry_line_side;
ALTER TABLE journal_entry_line RENAME CONSTRAINT partida_valor_check TO ck_entry_line_amount;
ALTER INDEX ix_partida_lancamento RENAME TO ix_entry_line_entry;
ALTER INDEX ix_partida_conta RENAME TO ix_entry_line_account;

ALTER FUNCTION verificar_partidas_dobradas() RENAME TO check_entry_balance;
CREATE OR REPLACE FUNCTION check_entry_balance() RETURNS trigger
    LANGUAGE plpgsql
AS $$
DECLARE
    debits  numeric;
    credits numeric;
BEGIN
    SELECT coalesce(sum(amount) FILTER (WHERE side = 'D'), 0),
           coalesce(sum(amount) FILTER (WHERE side = 'C'), 0)
      INTO debits, credits
      FROM journal_entry_line
     WHERE entry_id = NEW.entry_id;

    IF debits <> credits THEN
        RAISE EXCEPTION 'Lançamento % desbalanceado: débitos %, créditos %', NEW.entry_id, debits, credits
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
DROP TRIGGER trg_partidas_dobradas ON journal_entry_line;
CREATE CONSTRAINT TRIGGER trg_entry_balance
    AFTER INSERT ON journal_entry_line
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_entry_balance();

-- ----------------------------------------------------------------------------- emissão
ALTER TABLE perfil_emissao RENAME TO invoice_profile;
ALTER TABLE invoice_profile RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE invoice_profile RENAME COLUMN nome TO name;
ALTER TABLE invoice_profile RENAME COLUMN padrao TO office_default;
ALTER TABLE invoice_profile RENAME COLUMN natureza_operacao TO operation_description;
ALTER TABLE invoice_profile RENAME COLUMN cfop_interno TO in_state_operation_code;
ALTER TABLE invoice_profile RENAME COLUMN cfop_interestadual TO interstate_operation_code;
ALTER TABLE invoice_profile RENAME COLUMN finalidade TO purpose;
ALTER TABLE invoice_profile RENAME COLUMN consumidor_final TO final_consumer;
ALTER TABLE invoice_profile RENAME COLUMN presenca TO buyer_presence;
ALTER TABLE invoice_profile RENAME COLUMN modalidade_frete TO freight_mode;
ALTER TABLE invoice_profile RENAME COLUMN forma_pagamento TO payment_method;
ALTER TABLE invoice_profile RENAME COLUMN unidade_padrao TO default_unit;
ALTER TABLE invoice_profile RENAME COLUMN origem_mercadoria TO goods_origin;
ALTER TABLE invoice_profile RENAME COLUMN icms_cst TO icms_situation;
ALTER TABLE invoice_profile RENAME COLUMN icms_aliquota_interna TO icms_in_state_rate;
ALTER TABLE invoice_profile RENAME COLUMN icms_aliquota_interestadual TO icms_interstate_rate;
ALTER TABLE invoice_profile RENAME COLUMN pis_cst TO pis_situation;
ALTER TABLE invoice_profile RENAME COLUMN pis_aliquota TO pis_rate;
ALTER TABLE invoice_profile RENAME COLUMN cofins_cst TO cofins_situation;
ALTER TABLE invoice_profile RENAME COLUMN cofins_aliquota TO cofins_rate;
ALTER TABLE invoice_profile RENAME COLUMN ibs_cbs_cst TO ibs_cbs_situation;
ALTER TABLE invoice_profile RENAME COLUMN c_class_trib TO tax_classification;
ALTER TABLE invoice_profile RENAME COLUMN informacoes_complementares TO additional_information;
ALTER TABLE invoice_profile RENAME COLUMN criado_em TO created_at;
ALTER TABLE invoice_profile RENAME COLUMN versao TO version;
ALTER TABLE invoice_profile RENAME CONSTRAINT perfil_emissao_pkey TO invoice_profile_pkey;
ALTER TABLE invoice_profile RENAME CONSTRAINT uk_perfil_nome TO uk_profile_name;
ALTER INDEX uk_perfil_padrao RENAME TO uk_profile_office_default;

ALTER TABLE configuracao_emissao RENAME TO invoice_settings;
ALTER TABLE invoice_settings NO FORCE ROW LEVEL SECURITY;
ALTER TABLE invoice_settings RENAME COLUMN empresa_id TO company_id;
ALTER TABLE invoice_settings RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE invoice_settings RENAME COLUMN perfil_padrao_id TO default_profile_id;
ALTER TABLE invoice_settings RENAME COLUMN inscricao_estadual TO state_registration;
ALTER TABLE invoice_settings RENAME COLUMN logradouro TO street;
ALTER TABLE invoice_settings RENAME COLUMN numero_endereco TO address_number;
ALTER TABLE invoice_settings RENAME COLUMN complemento TO complement;
ALTER TABLE invoice_settings RENAME COLUMN bairro TO district;
ALTER TABLE invoice_settings RENAME COLUMN municipio TO city;
ALTER TABLE invoice_settings RENAME COLUMN cep TO postal_code;
ALTER TABLE invoice_settings RENAME COLUMN serie TO series;
ALTER TABLE invoice_settings RENAME COLUMN proximo_numero TO next_number;
ALTER TABLE invoice_settings RENAME COLUMN ambiente TO environment;
ALTER TABLE invoice_settings RENAME COLUMN versao TO version;
ALTER TABLE invoice_settings RENAME CONSTRAINT configuracao_emissao_pkey TO invoice_settings_pkey;
ALTER TABLE invoice_settings RENAME CONSTRAINT configuracao_emissao_empresa_id_fkey TO invoice_settings_company_id_fkey;
ALTER TABLE invoice_settings RENAME CONSTRAINT configuracao_emissao_perfil_padrao_id_fkey TO invoice_settings_default_profile_id_fkey;
ALTER TABLE invoice_settings RENAME CONSTRAINT configuracao_emissao_serie_check TO ck_settings_series;
ALTER TABLE invoice_settings RENAME CONSTRAINT configuracao_emissao_proximo_numero_check TO ck_settings_next_number;
ALTER TABLE invoice_settings DROP CONSTRAINT configuracao_emissao_ambiente_check;
UPDATE invoice_settings SET environment = CASE environment WHEN 'PRODUCAO' THEN 'PRODUCTION' ELSE 'TEST' END;
ALTER TABLE invoice_settings ADD CONSTRAINT ck_settings_environment CHECK (environment IN ('TEST', 'PRODUCTION'));

ALTER TABLE nota_fiscal RENAME TO invoice;
ALTER TABLE invoice NO FORCE ROW LEVEL SECURITY;
ALTER TABLE invoice RENAME COLUMN escritorio_id TO tenant_id;
ALTER TABLE invoice RENAME COLUMN empresa_id TO company_id;
ALTER TABLE invoice RENAME COLUMN documento_fiscal_id TO tax_document_id;
ALTER TABLE invoice RENAME COLUMN perfil_id TO profile_id;
ALTER TABLE invoice RENAME COLUMN serie TO series;
ALTER TABLE invoice RENAME COLUMN numero TO number;
ALTER TABLE invoice RENAME COLUMN chave_acesso TO access_key;
ALTER TABLE invoice RENAME COLUMN emitida_em TO issued_at;
ALTER TABLE invoice RENAME COLUMN competencia TO period;
ALTER TABLE invoice RENAME COLUMN ambiente TO environment;
ALTER TABLE invoice RENAME COLUMN destinatario_documento TO recipient_tax_id;
ALTER TABLE invoice RENAME COLUMN destinatario_nome TO recipient_name;
ALTER TABLE invoice RENAME COLUMN valor_total TO total_amount;
ALTER TABLE invoice RENAME COLUMN protocolo TO protocol;
ALTER TABLE invoice RENAME COLUMN autorizada_em TO authorized_at;
ALTER TABLE invoice RENAME CONSTRAINT nota_fiscal_pkey TO invoice_pkey;
ALTER TABLE invoice RENAME CONSTRAINT nota_fiscal_empresa_id_fkey TO invoice_company_id_fkey;
ALTER TABLE invoice RENAME CONSTRAINT nota_fiscal_documento_fiscal_id_fkey TO invoice_tax_document_id_fkey;
ALTER TABLE invoice RENAME CONSTRAINT uk_nota_numero TO uk_invoice_number;
ALTER TABLE invoice RENAME CONSTRAINT uk_nota_chave TO uk_invoice_access_key;
ALTER INDEX ix_nota_empresa_competencia RENAME TO ix_invoice_company_period;
ALTER TABLE invoice DROP CONSTRAINT nota_fiscal_status_check;
UPDATE invoice SET environment = CASE environment WHEN 'PRODUCAO' THEN 'PRODUCTION' ELSE 'TEST' END, status = 'AUTHORIZED';
ALTER TABLE invoice
    ADD CONSTRAINT ck_invoice_status CHECK (status IN ('AUTHORIZED')),
    ADD CONSTRAINT ck_invoice_environment CHECK (environment IN ('TEST', 'PRODUCTION'));

-- ----------------------------------------------------------------------------- políticas
-- A apuração antiga (apuracao, apuracao_documento) fica de fora: a V7 passa os dados dela para outra tabela.
DO $$
DECLARE
    name text;
BEGIN
    FOREACH name IN ARRAY ARRAY['company', 'tax_document', 'tax_document_item', 'journal_entry', 'journal_entry_line',
                                'invoice_profile', 'invoice_settings', 'invoice']
    LOOP
        EXECUTE format('ALTER POLICY isolamento_escritorio ON %I RENAME TO tenant_isolation', name);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', name);
    END LOOP;
END
$$;
