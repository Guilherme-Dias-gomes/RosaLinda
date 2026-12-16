# Publicação (GitHub → Render + Vercel)

Pré-requisito: Supabase configurado ([SUPABASE.md](SUPABASE.md)).

## 1. GitHub
O repositório é um monorepo (`backend/`, `frontend/`, `docs/`). Branch principal: `main`.
O workflow `.github/workflows/ci.yml` roda a cada push e pull request:
- backend: `./mvnw verify` (testes unitários e de integração com PostgreSQL via Testcontainers);
- frontend: `npm ci`, build de produção e testes.

Recomendado: em **Settings → Branches**, proteger a `main` exigindo o CI verde antes do merge.

## 2. Backend no Render
1. Crie uma conta em render.com e conecte-a ao GitHub, autorizando **apenas** este repositório.
2. **New → Blueprint** → escolha o repositório. O Render lê o `render.yaml` da raiz.
3. Preencha as variáveis marcadas como secretas:
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` (ver SUPABASE.md);
   - `APP_BOOTSTRAP_ADMIN_EMAIL` e `APP_BOOTSTRAP_ADMIN_PASSWORD` (12 ou mais caracteres) para criar o primeiro administrador;
   - `JWT_SECRET` é gerado automaticamente pelo Render.
4. Ajuste `region` no `render.yaml` para a região mais próxima do seu Supabase, se necessário.
5. Aguarde o deploy e acesse `https://<nome-do-servico>.onrender.com/actuator/health`, que deve responder `{"status":"UP"...}`.
6. Depois do primeiro login, **apague** `APP_BOOTSTRAP_ADMIN_PASSWORD` das variáveis do Render.

Deploy automático: todo push na `main` gera uma nova imagem (`autoDeploy: true`). As migrations Flyway são aplicadas na inicialização.

> O nome do serviço define a URL. Se `erp-loja-api` já estiver em uso, o Render gera outro nome: atualize a URL em `frontend/vercel.json`.

## 3. Frontend na Vercel
1. Crie uma conta em vercel.com e conecte-a ao GitHub.
2. **Add New → Project** → importe o repositório.
3. **Root Directory**: `frontend`. Os comandos de build e o diretório de saída (`dist/frontend/browser`) vêm do `frontend/vercel.json`.
4. Não há variáveis de ambiente a cadastrar: o frontend chama `/api`, que a Vercel encaminha ao backend (rewrite em `vercel.json`). **Nunca** cadastre senhas ou chaves do Supabase na Vercel.
5. Confirme que a URL do backend em `frontend/vercel.json` (`rewrites[0].destination`) é a do seu serviço no Render.

Deploy automático: push na `main` = produção. Branches e pull requests recebem **preview deployments**.

### Por que proxy em vez de chamar o Render direto?
- O navegador vê uma única origem (`*.vercel.app`): o cookie de sessão `SameSite=Strict` funciona e não depende de cookies de terceiros, que Safari e Chrome bloqueiam.
- O CORS fica restrito a uma única origem. Atenção: a Vercel repassa o cabeçalho `Origin` do navegador ao Render, então `APP_CORS_ALLOWED_ORIGINS` precisa conter a URL do frontend (ex.: `https://rosa-linda-rosy.vercel.app`). Sem isso, o login (POST) retorna 403 "Invalid CORS request".
- Trocar de hospedagem do backend exige mudar uma única linha.

> A URL do backend fica em `vercel.json` (ela não é segredo). Se preferir defini-la por variável de ambiente, use uma Edge Function como proxy; não é necessário no MVP.

> Preview deployments também encaminham `/api` para o **mesmo** backend. Em homologação isso é aceitável; em produção, avalie um backend separado para previews.

## 4. Verificação pós-deploy
```bash
BASE=https://<seu-projeto>.vercel.app ADMIN_EMAIL=<admin> ADMIN_PASSWORD=<senha> ./scripts/e2e-aceite.sh
```
O roteiro executa os critérios de aceite do MVP pela URL pública. Ele cria dados de teste com o prefixo `E2E`: rode-o somente em homologação.

## 5. Primeira requisição lenta
Depois de cerca de 15 min sem uso, o Render suspende o serviço gratuito. A primeira requisição seguinte leva de 30 a 60 s ou mais. Nesse caso o login mostra uma mensagem pedindo para aguardar e tentar de novo. Ver [LIMITACOES.md](LIMITACOES.md).
