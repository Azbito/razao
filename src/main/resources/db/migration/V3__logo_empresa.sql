-- Chave do logo no bucket (Cloudflare R2 / MinIO). A imagem não fica no banco.
ALTER TABLE empresa ADD COLUMN logo_chave varchar(300);
