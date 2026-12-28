-- As entidades usam int nestes campos e o Hibernate valida o tipo ao iniciar: com smallint a API não sobe.
ALTER TABLE perfil_emissao
    ALTER COLUMN finalidade        TYPE integer,
    ALTER COLUMN presenca          TYPE integer,
    ALTER COLUMN modalidade_frete  TYPE integer,
    ALTER COLUMN origem_mercadoria TYPE integer;

ALTER TABLE configuracao_emissao ALTER COLUMN serie TYPE integer;
ALTER TABLE nota_fiscal          ALTER COLUMN serie TYPE integer;
