-- Defesa em profundidade: o backend acessa o banco como dono das tabelas (papel erp_app),
-- portanto RLS nao se aplica a ele. Ativamos RLS SEM politicas para que qualquer outro papel
-- (por exemplo anon/authenticated do Supabase, caso o schema venha a ser exposto por engano)
-- nao consiga ler nem gravar nada.
DO $$
DECLARE
    t RECORD;
BEGIN
    FOR t IN SELECT tablename FROM pg_tables
             WHERE schemaname = current_schema() AND tablename <> 'flyway_schema_history' LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t.tablename);
    END LOOP;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        EXECUTE format('REVOKE ALL ON SCHEMA %I FROM anon', current_schema());
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        EXECUTE format('REVOKE ALL ON SCHEMA %I FROM authenticated', current_schema());
    END IF;
END $$;
