# Arquitetura

## Visão geral

```mermaid
flowchart LR
    U[Navegador<br/>funcionário] -- HTTPS --> V[Vercel<br/>Angular SPA]
    V -- "rewrite /api/*<br/>(mesma origem)" --> R[Render<br/>Spring Boot API]
    R -- "JDBC/TLS<br/>Supavisor modo sessão" --> S[(Supabase<br/>PostgreSQL<br/>schema erp)]
```

- **Monólito modular** em Spring Boot. Cada domínio tem controller, DTO, service, repository e entity.
- O **frontend nunca acessa o banco**: fala somente com a API própria, por caminho relativo `/api`.
- O **backend é a autoridade** sobre preços, totais, saldos e estoque. O frontend só exibe os valores e repete
  algumas validações para dar feedback mais rápido ao usuário.

## Estrutura de pastas

```
/
├─ backend/                      Spring Boot 4.1 (Java 21)
│  ├─ src/main/java/br/com/loja/erp/
│  │  ├─ auth/        login, logout, sessão, troca de senha
│  │  ├─ user/        usuários e perfis (ADMIN, VENDEDOR)
│  │  ├─ customer/    clientes (exclusão lógica)
│  │  ├─ catalog/     categorias e produtos
│  │  ├─ stock/       movimentações e saldo de estoque
│  │  ├─ sales/       vendas, itens, cancelamento
│  │  ├─ finance/     obrigações, parcelas, pagamentos, alocações, saldos
│  │  ├─ expense/     contas a pagar
│  │  ├─ dashboard/   indicadores
│  │  ├─ report/      relatórios e CSV
│  │  ├─ audit/       auditoria
│  │  ├─ security/    JWT em cookie, CSRF, limite de login, filtros
│  │  ├─ common/      erros padronizados, paginação, dinheiro, períodos
│  │  └─ config/      propriedades, relógio, OpenAPI, admin inicial
│  ├─ src/main/resources/db/migration/   migrations Flyway (V1, V2, ...)
│  └─ src/test/      testes unitários e de integração (Testcontainers)
├─ frontend/                     Angular 21 + Angular Material
│  └─ src/app/
│     ├─ core/       API, modelos, autenticação, guards, interceptor
│     ├─ shared/     componentes e utilitários reutilizáveis
│     ├─ layout/     menu lateral, cabeçalho
│     └─ features/   uma pasta por tela/domínio
├─ docs/                         documentação
├─ scripts/e2e-aceite.sh         roteiro automatizado dos critérios de aceite
├─ docker-compose.yml            PostgreSQL local
├─ render.yaml                   Blueprint do backend no Render
└─ .github/workflows/ci.yml      CI: testes do backend e do frontend
```

## Modelo de dados

```mermaid
erDiagram
    users ||--o{ sales : "registra"
    users ||--o{ stock_movements : "registra"
    users ||--o{ payments : "recebe"
    users ||--o{ expenses : "lança"
    users ||--o{ audit_logs : "executa"
    customers ||--o{ sales : "compra"
    customers ||--o{ receivables : "deve"
    customers ||--o{ payments : "paga"
    categories ||--o{ products : "classifica"
    products ||--o{ sale_items : "vendido em"
    products ||--o{ stock_movements : "movimenta"
    sales ||--|{ sale_items : "contém"
    sales ||--o| receivables : "gera"
    sales ||--o{ stock_movements : "origina"
    receivables ||--|{ receivable_installments : "dividida em"
    payments ||--|{ payment_allocations : "distribuído em"
    receivable_installments ||--o{ payment_allocations : "quitada por"
    expense_categories ||--o{ expenses : "classifica"

    users { bigint id PK; varchar email UK; varchar password_hash; varchar role; bool active; int token_version }
    customers { bigint id PK; varchar name; varchar phone; varchar cpf UK "opcional"; bool active }
    categories { bigint id PK; varchar name UK; bool active }
    products { bigint id PK; varchar sku UK; varchar barcode UK; numeric cost_price; numeric sale_price; int stock_quantity "CHECK >= 0"; int min_stock; varchar variation_group; varchar size; varchar color }
    sales { bigint id PK; bigint number UK; varchar status; numeric subtotal; numeric discount; numeric total; varchar idempotency_key UK; timestamptz confirmed_at; timestamptz cancelled_at; varchar cancel_reason }
    sale_items { bigint id PK; int quantity; numeric unit_price "preço praticado"; numeric unit_cost "custo preservado"; numeric total }
    stock_movements { bigint id PK; varchar type; int quantity "+/-"; int balance_after; varchar reason }
    receivables { bigint id PK; bigint sale_id UK; numeric amount; varchar status }
    receivable_installments { bigint id PK; int number "0 = entrada"; date due_date; numeric amount }
    payments { bigint id PK; numeric amount; varchar method; varchar status "CONFIRMED/REVERSED"; timestamptz paid_at; varchar idempotency_key UK; varchar reversal_reason }
    payment_allocations { bigint id PK; numeric amount }
    expenses { bigint id PK; numeric amount; date competence_date; date due_date; date paid_date; varchar status; varchar idempotency_key UK }
    audit_logs { bigint id PK; varchar action; varchar entity; bigint entity_id; varchar details }
```

### Decisões de modelagem
- **Dinheiro**: `NUMERIC(12,2)` no banco e `BigDecimal` (escala 2, arredondamento `HALF_EVEN`) no Java. Não há `float`/`double` em nenhum cálculo monetário.
- **Datas**: instantes em `TIMESTAMPTZ` (UTC); vencimentos e competências em `DATE`. Os períodos ("hoje", "mês") são calculados no fuso `America/Sao_Paulo`.
- **Preço e custo preservados** em `sale_items`: relatórios antigos não mudam quando o preço do produto muda.
- **Saldo de estoque** (`products.stock_quantity`) é uma redundância controlada: só o `StockService` o altera, sempre por `UPDATE` condicional, junto com uma linha em `stock_movements`. O JPA tem o campo como somente leitura (`updatable = false`).
- **Saldo financeiro não é armazenado**: é sempre calculado a partir de parcelas e alocações.
- **Exclusão lógica**: clientes, produtos, categorias e usuários são desativados, nunca apagados. Vendas, pagamentos e despesas não têm endpoint de exclusão; correções são feitas por cancelamento ou estorno.
- **Pedidos (`orders`)**: o status `OPEN` existe em `sales` para a fase futura de pedidos/reserva; o MVP registra apenas vendas confirmadas.
- **Multiloja futura**: dá para adicionar `store_id` às tabelas de domínio sem reescrever as regras, que estão concentradas nos serviços.

## Fluxo de venda

```mermaid
sequenceDiagram
    participant F as Frontend
    participant API as SaleService (1 transação)
    participant DB as PostgreSQL
    F->>API: POST /sales (Idempotency-Key, itens, desconto, pago agora, expectedTotal)
    API->>DB: chave já usada? → devolve a venda existente (200)
    API->>DB: trava o cliente (SELECT ... FOR UPDATE)
    API->>DB: carrega os produtos (preço e custo atuais)
    API->>API: calcula subtotal, valida desconto (limite do VENDEDOR) e compara com expectedTotal
    API->>DB: INSERT sale + items
    loop por produto, em ordem de id
        API->>DB: UPDATE stock = stock - q WHERE stock - q >= 0 RETURNING saldo
        Note over API,DB: 0 linhas → ESTOQUE_INSUFICIENTE → ROLLBACK de tudo
        API->>DB: INSERT stock_movement (SAIDA_VENDA)
    end
    API->>DB: INSERT receivable + parcelas (0 = entrada; 1..N restante)
    API->>DB: INSERT payment (pago no ato) + allocation na entrada
    API->>DB: INSERT audit_log
    API-->>F: 201 + venda com status financeiro derivado
```

## Fluxo de pagamento

1. `POST /payments` com `Idempotency-Key` (gerada pelo frontend ao abrir o formulário).
2. Se a chave já existe, devolve o pagamento existente (200), sem duplicar.
3. Trava a linha do cliente (`FOR UPDATE`) para serializar pagamentos simultâneos.
4. Lista as parcelas em aberto (de uma venda específica, se informada), da mais antiga para a mais nova.
5. Rejeita valores ≤ 0, com mais de 2 casas decimais ou maiores que o saldo em aberto (409 `VALOR_EXCEDE_SALDO`).
6. Distribui o valor entre as parcelas (alocações) e devolve o saldo atualizado.

**Estorno** (`POST /payments/{id}/reverse`, somente ADMIN, motivo obrigatório): o pagamento passa a `REVERSED`, com data, usuário e motivo. Ele continua no histórico, e suas alocações deixam de contar no saldo.

## Regras de cálculo de saldo

```
Saldo devedor do cliente = Σ valor das parcelas de obrigações ATIVAS (vendas não canceladas)
                         − Σ alocações de pagamentos CONFIRMADOS (não estornados)
Total comprado           = Σ total das vendas CONFIRMADAS do cliente
Total pago               = Σ pagamentos CONFIRMADOS do cliente
Status da venda          = PAGA (restante 0) | PARCIAL (pago > 0) | PENDENTE (nada pago) | CANCELADA
Vencido                  = Σ restante das parcelas com vencimento < hoje
```

- Cancelamento: a obrigação passa a `CANCELLED` e sai do cálculo. O cancelamento só é aceito se a venda não tiver pagamentos válidos (ver PLANO-E-DECISOES.md §3.8).
- Divisão em parcelas: em centavos, as parcelas iniciais recebem o valor arredondado para baixo e a última absorve a diferença. Exemplo: R$ 100,00 em 3x = 33,33 + 33,33 + 33,34.
- Há um teste de integração que recalcula o saldo diretamente por SQL e confere com o valor da API.

## Indicadores (não são equivalentes)

| Indicador | Definição |
|---|---|
| Faturamento | Total das vendas confirmadas no período (data de confirmação), pagas ou não |
| Recebimentos | Pagamentos confirmados no período (data do pagamento) |
| Contas a receber | Saldo em aberto atual de todas as parcelas |
| Despesas | Obrigações da loja (competência, vencimento ou pagamento) |
| Fluxo de caixa | Recebimentos − despesas pagas, por dia |
| Lucro bruto | Receita dos itens − custo preservado na venda (antes de descontos gerais). **Não é lucro líquido** |

## Segurança

| Medida | Implementação |
|---|---|
| Autenticação | Login por e-mail e senha; BCrypt (custo 12); JWT HS256 de 8 h em cookie `HttpOnly; Secure; SameSite=Strict` |
| Revogação | `token_version` por usuário; logout, troca de senha, desativação e mudança de perfil invalidam os tokens antigos |
| Autorização | `@PreAuthorize` por perfil em cada controller (o backend sempre verifica, não só o frontend) |
| CSRF | Cookie `XSRF-TOKEN` + cabeçalho `X-XSRF-TOKEN` em toda escrita (testado) |
| CORS | Fechado por padrão (mesma origem via proxy); liberação explícita por `APP_CORS_ALLOWED_ORIGINS` |
| Força bruta | 5 falhas em 15 min por e-mail+IP → 429 |
| Entrada | Bean Validation, limite de 256 KB por requisição, paginação máx. 100, ordenação por lista branca |
| SQL injection | Somente consultas parametrizadas (JPQL/SQL nativo com parâmetros) |
| Erros | JSON padronizado, sem stacktrace e sem valores de dados nos logs de integridade |
| Auditoria | `audit_logs` na mesma transação: vendas, cancelamentos, pagamentos, estornos, preços, estoque, usuários e permissões |
| Banco | Schema `erp` fora da Data API; RLS ativado sem políticas; papel de privilégio mínimo |
| Cabeçalhos | HSTS, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, CSP (Vercel) |
| Actuator | Somente `health` e `info`, sem detalhes |
| CSV | Neutralização de injeção de fórmulas (`=`, `+`, `-`, `@`) |
