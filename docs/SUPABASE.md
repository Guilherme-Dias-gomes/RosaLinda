# Configuração do Supabase

Projeto: `gavvhtpfqtuhnloyscfx` (`https://gavvhtpfqtuhnloyscfx.supabase.co`).

O backend usa **somente a conexão PostgreSQL (JDBC)**. A API REST do Supabase (PostgREST) e as chaves
`sb_publishable_...` / `sb_secret_...` **não são usadas** pelo sistema.

## 0. Chave comprometida (fazer primeiro)

A chave secreta compartilhada durante a definição do projeto deve ser considerada **comprometida**:

1. Abra **Project Settings → API Keys**.
2. Na seção de chaves secretas, **revogue/apague** a chave exposta. Se precisar de uma chave secreta no futuro, crie uma nova.
3. Chaves `sb_secret_` ignoram o RLS e **nunca** podem ir para o navegador, para o Angular ou para variáveis públicas da Vercel. Se um dia forem necessárias, ficam exclusivamente no backend.

## 1. Criar o papel de banco com privilégio mínimo

No **SQL Editor** do Supabase, execute o script abaixo **trocando a senha**. Gere uma senha forte em um gerenciador de senhas e **não a cole no chat nem em arquivos do repositório**.

```sql
-- Papel usado exclusivamente pelo backend do ERP (cria ou, se ja existir, troca a senha).
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'erp_app') THEN
    CREATE ROLE erp_app WITH LOGIN PASSWORD 'TROQUE_POR_SENHA_FORTE' NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;
  ELSE
    ALTER ROLE erp_app WITH LOGIN PASSWORD 'TROQUE_POR_SENHA_FORTE';
  END IF;
END $$;

-- No Supabase o usuario "postgres" nao e superusuario: ele precisa ser membro do papel
-- para criar um schema em nome dele (sem isso o script inteiro falha e nada e criado).
GRANT erp_app TO postgres;

-- Schema proprio, fora do "public" (que e exposto pela Data API).
CREATE SCHEMA IF NOT EXISTS erp AUTHORIZATION erp_app;

-- Permite conectar e criar objetos apenas no proprio schema.
GRANT CONNECT ON DATABASE postgres TO erp_app;
REVOKE ALL ON SCHEMA erp FROM PUBLIC;
ALTER ROLE erp_app SET search_path = erp;
ALTER ROLE erp_app SET statement_timeout = '30s';

-- Conferencia: deve mostrar erp_app | true
SELECT rolname, rolcanlogin FROM pg_roles WHERE rolname = 'erp_app';
```

O que o papel `erp_app` **não** pode fazer: ler `auth.users`, `storage` ou outros schemas do Supabase; criar bancos ou papéis; ignorar RLS em tabelas de outros donos.

As tabelas são criadas pelo **Flyway** na primeira inicialização do backend (migrations em
`backend/src/main/resources/db/migration`). A migration V2 ativa o RLS sem políticas e revoga o acesso de `anon` e `authenticated` ao schema `erp`.

> Antes de aplicar as migrations, confira em **Table Editor/SQL** que o schema `erp` está vazio. As migrations só criam objetos dentro de `erp` e não alteram nem apagam nada em `public` ou em outros schemas.

## 2. Connection string (pooler em modo sessão)

1. Clique em **Connect** (topo do painel). Na janela "Connect to your project", escolha a aba
   **Direct — Connection string**. Ignore as abas **Framework**, **Server**, **ORM** e **MCP**: elas
   são para apps que usam a biblioteca do Supabase ou a API REST, e este sistema acessa o banco
   só pelo backend Java via JDBC.
2. Na aba Direct, escolha o método **Session pooler** (não "Direct connection" nem "Transaction
   pooler"). Se houver opção de tipo, **URI** ou **JDBC** servem: só precisamos do host.
3. Anote host, porta (5432) e região (ex.: `aws-0-sa-east-1.pooler.supabase.com`). O usuário
   mostrado (`postgres.<ref>`) deve ser trocado por `erp_app.<ref>`, e a senha é a do passo 1,
   nunca a do `postgres`.
4. Monte as variáveis do backend:

```
SPRING_DATASOURCE_URL=jdbc:postgresql://aws-0-<REGIAO>.pooler.supabase.com:5432/postgres?sslmode=require
SPRING_DATASOURCE_USERNAME=erp_app.gavvhtpfqtuhnloyscfx
SPRING_DATASOURCE_PASSWORD=<senha definida no passo 1>
```

Por que o pooler em **modo sessão**:
- A conexão direta `db.<ref>.supabase.co` só tem IPv6 no plano gratuito, e o Render não tem saída IPv6.
- O modo **transação** (porta 6543) não suporta bem prepared statements do Hibernate nem o Flyway.

O pool do backend usa no máximo 5 conexões (`DB_POOL_MAX`), dentro dos limites do plano gratuito.

## 3. Onde guardar as credenciais

| Local | Como |
|---|---|
| Render | Painel do serviço → **Environment** (variáveis secretas) |
| Máquina local | Arquivo `.env` (já está no `.gitignore`) ou variáveis de ambiente do sistema |
| Gerenciador de senhas | Cópia de segurança da senha do `erp_app` |
| Nunca | Código, commits, Vercel, chat, prints, logs |

## 4. Backup e recuperação

**Não conte com o plano gratuito para backup.** Nele não há PITR, e os backups diários gerenciados não estão disponíveis para restauração pelo usuário. Antes de usar o sistema como controle financeiro oficial:

### Exportação manual (recomendada semanalmente, e antes de cada deploy com migration)
Com o cliente PostgreSQL 17 instalado:

```bash
# Exporta somente o schema do ERP (estrutura + dados), comprimido.
pg_dump "postgresql://erp_app.gavvhtpfqtuhnloyscfx@aws-0-<REGIAO>.pooler.supabase.com:5432/postgres?sslmode=require" \
  --schema=erp --format=custom --no-owner --file=erp-$(date +%F).dump
```

Guarde o arquivo **fora** do repositório (por exemplo, em um drive com acesso restrito): ele contém dados pessoais de clientes.

### Restauração (em um banco vazio ou de homologação)
```bash
pg_restore --no-owner --role=erp_app --schema=erp --dbname="<connection string de destino>" erp-AAAA-MM-DD.dump
```

Teste a restauração periodicamente em um banco local (`docker compose up -d db`). Um backup que nunca foi restaurado não garante nada.

### Para produção
Avalie o plano pago do Supabase (backups diários e PITR) ou um job agendado de `pg_dump` para um armazenamento externo.

## 5. Monitoramento de limites
No painel: **Reports** (uso de banco e conexões) e **Usage** (armazenamento, egress). Plano gratuito (confira os valores atuais na página de preços do Supabase): banco de cerca de 500 MB e projeto pausado após 1 semana sem atividade. Um projeto pausado precisa ser reativado no painel, e o backend fica sem banco até isso acontecer.
