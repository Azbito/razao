-- Mesmo modelo de papéis da produção (CloudNativePG):
--   razao_owner: dono do schema, roda as migrations (Flyway)
--   razao_app:   a aplicação; sujeito a RLS, sem DDL, sem UPDATE/DELETE em lançamentos
CREATE ROLE razao_owner LOGIN PASSWORD 'razao_owner';
CREATE ROLE razao_app LOGIN PASSWORD 'razao_app';
CREATE DATABASE razao OWNER razao_owner;
\connect razao
ALTER SCHEMA public OWNER TO razao_owner;
