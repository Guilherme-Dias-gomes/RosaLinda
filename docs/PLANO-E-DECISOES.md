# Plano de execução e decisões arquiteturais

Documento da Fase 1 (inspeção e planejamento). Atualizado conforme o projeto avança.

## 1. Estado encontrado na inspeção (14/12/2026)

| Item | Situação |
|---|---|
| Pasta do projeto | Vazia, sem repositório git |
| GitHub | CLI `gh` autenticada; nenhum repositório existente na conta |
| Java / Maven | Não instalados. Foi baixado um JDK 21 portátil (Temurin) em `%USERPROFILE%\.jdks`; o Maven vem pelo Maven Wrapper (`mvnw`) |
| Node / npm | Node 24, npm 11 |
| Docker | Instalado (Docker Desktop); usado para PostgreSQL local e Testcontainers |
| Supabase | Projeto `gavvhtpfqtuhnloyscfx` responde (REST exige chave). **Sem credencial de banco disponível**; nenhum acesso foi feito ao banco |
| Vercel / Render | Sem CLI nem credenciais. A conexão é feita pelo painel web, com login do responsável |

## 2. Stack escolhida (versões fixadas)

- Backend: Java 21 LTS, Spring Boot 4.1.3, Spring Security 7, Spring Data JPA/Hibernate, Flyway, Bean Validation, Actuator, springdoc-openapi 3.x, JUnit 5, Mockito, Testcontainers.
- Frontend: Angular 21 (linha LTS), Angular Material 21, componentes standalone, signals, Reactive Forms.
- Banco: PostgreSQL do Supabase, acessado **somente** pelo backend via JDBC.

## 3. Decisões arquiteturais

### 3.1 Monólito modular
Um único backend Spring Boot, organizado por domínio (`auth`, `user`, `customer`, `catalog`, `stock`, `sales`, `finance`, `expense`, `dashboard`, `report`, `audit`), cada um com controller, DTO, service, repository e entity. Sem microsserviços.

### 3.2 Schema próprio `erp` no PostgreSQL
As tabelas ficam no schema `erp`, e não em `public`. O schema `public` do Supabase é exposto pela Data API (PostgREST); um schema próprio não é. Além disso, RLS é ativado em todas as tabelas, sem políticas, como defesa em profundidade: os papéis `anon` e `authenticated` não enxergam nada mesmo que o schema venha a ser exposto por engano.

### 3.3 Usuário de banco com privilégios mínimos
O backend conecta com um papel dedicado (`erp_app`), dono apenas do schema `erp`, sem acesso aos schemas `auth`, `storage` etc. e sem ser superusuário. A chave da API REST (`sb_secret_...`) **não** é usada em lugar nenhum. O script para criar esse papel está em [SUPABASE.md](SUPABASE.md).

### 3.4 Conexão: pooler do Supabase em modo sessão
A conexão direta (`db.<ref>.supabase.co`) usa somente IPv6 no plano gratuito, e o Render não tem saída IPv6. Por isso o backend usa o **Supavisor em modo sessão** (porta 5432 do host `aws-0-<região>.pooler.supabase.com`), que aceita IPv4 e é compatível com prepared statements do Hibernate e com o Flyway. O pool Hikari fica pequeno (máx. 5 conexões) para respeitar os limites do plano gratuito.

### 3.5 Autenticação: JWT em cookie HttpOnly + proxy same-origin
- Login por e-mail e senha (BCrypt). O backend emite um JWT HS256 de 8 h num cookie `HttpOnly; Secure; SameSite=Strict`. O token nunca fica em `localStorage`.
- O frontend chama sempre o caminho relativo `/api/...`. Na Vercel, um *rewrite* encaminha `/api/*` para o backend no Render. Para o navegador tudo é a mesma origem: o cookie `SameSite=Strict` funciona, não há dependência de cookies de terceiros e o CORS fica fechado por padrão (`APP_CORS_ALLOWED_ORIGINS` existe para cenários sem proxy).
- CSRF: token em cookie `XSRF-TOKEN` lido pelo Angular e devolvido no cabeçalho `X-XSRF-TOKEN` (mecanismo nativo do `HttpClient`).
- Revogação: cada usuário tem `token_version`. Logout, troca de senha e desativação incrementam a versão e invalidam tokens antigos. A cada requisição o usuário é recarregado do banco (verifica se está ativo e qual é o perfil atual).
- Limite de tentativas de login: 5 falhas em 15 min por e-mail e IP bloqueiam novas tentativas temporariamente. O controle fica em memória, o que serve para uma instância única.
- Recuperação de acesso: no MVP, o ADMIN redefine a senha do funcionário, sem envio de e-mail. Recuperação por e-mail fica como próximo passo, porque exige um serviço SMTP.

### 3.6 Modelo financeiro (contas a receber)
Toda venda confirmada gera uma **obrigação** (`receivables`) igual ao total, dividida em **parcelas** (`receivable_installments`). Todo dinheiro recebido, inclusive o pago no caixa, é um **pagamento** (`payments`) distribuído entre parcelas por **alocações** (`payment_allocations`).

```
Saldo devedor do cliente = Σ parcelas de obrigações válidas (venda não cancelada)
                         − Σ alocações de pagamentos válidos (não estornados)
```

- Venda à vista: obrigação = total, uma parcela "entrada" totalmente quitada no ato.
- Venda parcial: parcela de entrada (valor pago) + saldo em N parcelas com vencimento.
- Fiado: saldo em N parcelas, sem entrada.
- Arredondamento: o restante é dividido em centavos (`BigDecimal`, escala 2, `HALF_EVEN`) e a última parcela absorve a diferença.
- Pagamento posterior: aplicado a uma venda específica ou, sem venda informada, às parcelas em aberto do cliente pela ordem de vencimento (mais antiga primeiro). Pagamento maior que o saldo é **rejeitado** (não existe crédito antecipado no MVP).
- Estorno: o pagamento nunca é apagado. Recebe o status `REVERSED`, com motivo, usuário e data, e suas alocações deixam de contar.
- Idempotência: vendas, pagamentos e despesas exigem `Idempotency-Key` (UUID gerado pelo frontend a cada formulário). Repetir a mesma chave devolve o registro já criado, sem duplicar. Há também uma restrição `UNIQUE` no banco.
- Concorrência: pagamentos travam a linha do cliente (`SELECT … FOR UPDATE`) antes de calcular o saldo; o estoque usa atualização condicional (`UPDATE … SET estoque = estoque - q WHERE estoque >= q`) com `CHECK (estoque >= 0)`, sempre na ordem dos IDs dos produtos para evitar deadlock.

### 3.7 Estoque
`products.stock_quantity` é um saldo corrente mantido **somente** pelo serviço de estoque, sempre junto com uma linha em `stock_movements` (tipo, quantidade, saldo após, motivo, usuário, venda). Isso é redundância controlada, necessária para o bloqueio condicional e para a restrição `CHECK`. O saldo pode ser conferido somando as movimentações (há teste para isso).

### 3.8 Cancelamento (regra adotada; confirmar com a loja)
- Uma venda só pode ser cancelada se **não houver pagamentos válidos alocados a ela**. Se o cliente já pagou algo, primeiro o ADMIN estorna esses pagamentos, informando o motivo (por exemplo, "valor devolvido ao cliente"), e depois cancela a venda.
- O cancelamento devolve o estoque (movimentação `ESTORNO_CANCELAMENTO`), anula a obrigação e registra motivo, usuário e data.
- Assim o sistema nunca "inventa" devolução de dinheiro nem crédito automaticamente.
- Devolução parcial de itens **não** está no MVP (ver [LIMITACOES.md](LIMITACOES.md)).

### 3.9 Pedidos em aberto
O MVP registra apenas vendas confirmadas. A tabela de vendas já tem um status preparado para `OPEN` (pedido), mas o fluxo de pedido e reserva de estoque fica para uma próxima fase, como recurso explícito.

### 3.10 Hospedagem do backend: Render (plano gratuito)
| Critério | Render Free | Consequência |
|---|---|---|
| Docker | Sim | Deploy por `Dockerfile` |
| Memória | 512 MB | JVM ajustada (`-XX:MaxRAMPercentage=75`, Serial GC) |
| Suspensão | Após cerca de 15 min sem tráfego | A primeira requisição depois da pausa leva de 30 a 60 s ou mais (cold start) |
| Horas | 750 h/mês por workspace | Suficiente para um serviço |
| Disco | Efêmero | Sem problema: todo dado fica no Supabase |
| GitHub | Deploy automático a cada push | Via `render.yaml` (Blueprint) |
| IPv6 | Não | Por isso o pooler do Supabase (item 3.4) |

Alternativas avaliadas: Koyeb (gratuito, 512 MB, também suspende), Fly.io (sem plano gratuito para contas novas) e Google Cloud Run (exige cartão e conta de faturamento). Railway, Fly.io e Cloud Run exigem cartão; o Render é o caminho mais simples sem cartão. **Os limites devem ser reconferidos na documentação do Render na hora de criar o serviço**, porque planos gratuitos mudam com frequência.

### 3.11 Permissões por perfil
| Recurso | ADMIN | VENDEDOR |
|---|---|---|
| Usuários | total | — |
| Clientes | total | cadastrar, editar, consultar |
| Produtos/categorias | total | consultar (sem preço de custo) |
| Estoque: entrada/ajuste | sim | — (só consulta) |
| Nova venda | sim | sim (desconto até o limite configurado) |
| Cancelar venda | sim | — |
| Registrar pagamento | sim | sim |
| Estornar pagamento | sim | — |
| Dashboard | completo | — |
| Contas a pagar / relatórios | sim | — |

## 4. Ordem de implementação
1. Fundação: estrutura, migrations, segurança, erros, health check, OpenAPI.
2. Autenticação e usuários.
3. Clientes.
4. Categorias e produtos.
5. Estoque.
6. Vendas.
7. Contas a receber e pagamentos.
8. Dashboard.
9. Contas a pagar.
10. Relatórios e CSV.
11. Cancelamento e estornos.
12. Frontend Angular conectado a cada módulo.
13. Testes, documentação, GitHub, Render e Vercel.

## 5. Dependências do responsável (ações externas)
1. **Supabase**: criar o papel `erp_app` (script em SUPABASE.md) e copiar a connection string do pooler para variáveis de ambiente. Não colar senhas no chat nem em arquivos versionados.
2. **GitHub**: autorizar a criação do repositório (privado).
3. **Render**: criar a conta, conectar o GitHub e cadastrar as variáveis de ambiente.
4. **Vercel**: criar a conta, importar o repositório e definir o diretório `frontend`.
5. Considerar comprometida a chave `sb_secret_` compartilhada anteriormente e **revogá-la** em Project Settings → API Keys.
