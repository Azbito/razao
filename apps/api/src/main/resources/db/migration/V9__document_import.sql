-- =====================================================================================
-- Importação de XML: o arquivo original fica guardado (a lei pede por 5 anos) e o item aceita nota
-- que não traz o grupo da CBS e do IBS.
-- =====================================================================================
ALTER TABLE tax_document_item
    ALTER COLUMN tax_situation          DROP NOT NULL,
    ALTER COLUMN tax_classification DROP NOT NULL;

CREATE TABLE document_xml (
    document_id uuid        PRIMARY KEY REFERENCES tax_document (id),
    tenant_id   uuid        NOT NULL,
    xml         bytea       NOT NULL,   -- os bytes como vieram: mudar a codificação quebraria a assinatura
    stored_at   timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE document_xml ENABLE ROW LEVEL SECURITY;
ALTER TABLE document_xml FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON document_xml
    USING (tenant_id = app_tenant()) WITH CHECK (tenant_id = app_tenant());
-- Sem UPDATE nem DELETE: o arquivo guardado é prova.
GRANT SELECT, INSERT ON document_xml TO razao_app;
