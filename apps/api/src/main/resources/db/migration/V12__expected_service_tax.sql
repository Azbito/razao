-- A alíquota do ISS que vale é a que o município informou ao sistema nacional. A do cadastro do serviço é só
-- previsão: guardar o que foi previsto permite avisar quando a nota sai com outro valor.
-- Nula nas notas anteriores a esta versão. Os gatilhos da V11 já impedem mudá-la depois.
ALTER TABLE service_invoice ADD COLUMN expected_iss numeric(15,2);
