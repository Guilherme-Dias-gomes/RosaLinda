-- ERP Loja - esquema inicial
-- Todas as tabelas ficam no schema "erp" (definido em spring.flyway.default-schema),
-- que NAO e exposto pela Data API do Supabase.
-- Valores monetarios: NUMERIC(12,2). Datas/horas: TIMESTAMPTZ (UTC) e DATE.

CREATE TABLE users (
    id             BIGSERIAL PRIMARY KEY,
    name           VARCHAR(120)  NOT NULL,
    email          VARCHAR(160)  NOT NULL,
    password_hash  VARCHAR(100)  NOT NULL,
    role           VARCHAR(20)   NOT NULL CHECK (role IN ('ADMIN', 'VENDEDOR')),
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    token_version  INTEGER       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE customers (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(160) NOT NULL,
    phone       VARCHAR(30),
    email       VARCHAR(160),
    cpf         VARCHAR(11),
    address     VARCHAR(300),
    notes       VARCHAR(1000),
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_customers_cpf CHECK (cpf IS NULL OR cpf ~ '^[0-9]{11}$')
);
CREATE UNIQUE INDEX ux_customers_cpf ON customers (cpf) WHERE cpf IS NOT NULL;
CREATE INDEX ix_customers_name ON customers (lower(name));
CREATE INDEX ix_customers_phone ON customers (phone);

CREATE TABLE categories (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(80)  NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_categories_name ON categories (lower(name));

CREATE TABLE products (
    id               BIGSERIAL PRIMARY KEY,
    sku              VARCHAR(60)   NOT NULL,
    barcode          VARCHAR(60),
    name             VARCHAR(160)  NOT NULL,
    category_id      BIGINT        NOT NULL REFERENCES categories (id),
    brand            VARCHAR(80),
    description      VARCHAR(1000),
    -- Variacoes (roupas): cada combinacao tamanho/cor e um SKU distinto,
    -- agrupado por variation_group (ex.: "CAMISETA-BASICA").
    variation_group  VARCHAR(60),
    size             VARCHAR(20),
    color            VARCHAR(40),
    cost_price       NUMERIC(12,2) NOT NULL CHECK (cost_price >= 0),
    sale_price       NUMERIC(12,2) NOT NULL CHECK (sale_price >= 0),
    -- Saldo corrente mantido exclusivamente pelo servico de estoque,
    -- sempre acompanhado de uma linha em stock_movements.
    stock_quantity   INTEGER       NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    min_stock        INTEGER       NOT NULL DEFAULT 0 CHECK (min_stock >= 0),
    active           BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_products_sku ON products (lower(sku));
CREATE UNIQUE INDEX ux_products_barcode ON products (barcode) WHERE barcode IS NOT NULL;
CREATE INDEX ix_products_name ON products (lower(name));
CREATE INDEX ix_products_category ON products (category_id);
CREATE INDEX ix_products_variation_group ON products (variation_group) WHERE variation_group IS NOT NULL;

CREATE SEQUENCE sale_number_seq START 1000;

CREATE TABLE sales (
    id               BIGSERIAL PRIMARY KEY,
    number           BIGINT        NOT NULL DEFAULT nextval('sale_number_seq'),
    customer_id      BIGINT        REFERENCES customers (id),
    user_id          BIGINT        NOT NULL REFERENCES users (id),
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('OPEN', 'CONFIRMED', 'CANCELLED')),
    subtotal         NUMERIC(12,2) NOT NULL CHECK (subtotal >= 0),
    discount         NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (discount >= 0),
    total            NUMERIC(12,2) NOT NULL CHECK (total >= 0),
    notes            VARCHAR(500),
    idempotency_key  VARCHAR(64)   NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    confirmed_at     TIMESTAMPTZ,
    cancelled_at     TIMESTAMPTZ,
    cancelled_by     BIGINT        REFERENCES users (id),
    cancel_reason    VARCHAR(500),
    CONSTRAINT ck_sales_total CHECK (total = subtotal - discount),
    CONSTRAINT ck_sales_cancel CHECK (status <> 'CANCELLED' OR (cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL))
);
CREATE UNIQUE INDEX ux_sales_number ON sales (number);
CREATE UNIQUE INDEX ux_sales_idempotency ON sales (idempotency_key);
CREATE INDEX ix_sales_customer ON sales (customer_id);
CREATE INDEX ix_sales_confirmed_at ON sales (confirmed_at);

CREATE TABLE sale_items (
    id          BIGSERIAL PRIMARY KEY,
    sale_id     BIGINT        NOT NULL REFERENCES sales (id),
    product_id  BIGINT        NOT NULL REFERENCES products (id),
    quantity    INTEGER       NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(12,2) NOT NULL CHECK (unit_price >= 0),  -- preco praticado na venda
    unit_cost   NUMERIC(12,2) NOT NULL CHECK (unit_cost >= 0),   -- custo preservado na venda
    total       NUMERIC(12,2) NOT NULL CHECK (total >= 0)
);
CREATE INDEX ix_sale_items_sale ON sale_items (sale_id);
CREATE INDEX ix_sale_items_product ON sale_items (product_id);

CREATE TABLE stock_movements (
    id             BIGSERIAL PRIMARY KEY,
    product_id     BIGINT       NOT NULL REFERENCES products (id),
    type           VARCHAR(30)  NOT NULL CHECK (type IN ('ENTRADA', 'SAIDA_VENDA', 'ESTORNO_CANCELAMENTO',
                                                         'AJUSTE_POSITIVO', 'AJUSTE_NEGATIVO', 'DEVOLUCAO')),
    quantity       INTEGER      NOT NULL CHECK (quantity <> 0),  -- positivo entra, negativo sai
    balance_after  INTEGER      NOT NULL CHECK (balance_after >= 0),
    reason         VARCHAR(500),
    sale_id        BIGINT       REFERENCES sales (id),
    user_id        BIGINT       NOT NULL REFERENCES users (id),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_stock_movements_product ON stock_movements (product_id, created_at DESC);
CREATE INDEX ix_stock_movements_created ON stock_movements (created_at);
CREATE INDEX ix_stock_movements_sale ON stock_movements (sale_id) WHERE sale_id IS NOT NULL;

-- Obrigacao financeira gerada por uma venda confirmada (uma por venda).
CREATE TABLE receivables (
    id           BIGSERIAL PRIMARY KEY,
    sale_id      BIGINT        NOT NULL REFERENCES sales (id),
    customer_id  BIGINT        REFERENCES customers (id),
    amount       NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    status       VARCHAR(20)   NOT NULL CHECK (status IN ('ACTIVE', 'CANCELLED')),
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    cancelled_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_receivables_sale ON receivables (sale_id);
CREATE INDEX ix_receivables_customer ON receivables (customer_id);

CREATE TABLE receivable_installments (
    id             BIGSERIAL PRIMARY KEY,
    receivable_id  BIGINT        NOT NULL REFERENCES receivables (id),
    number         INTEGER       NOT NULL CHECK (number >= 0),   -- 0 = entrada paga no ato
    due_date       DATE          NOT NULL,
    amount         NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    CONSTRAINT ux_installment_number UNIQUE (receivable_id, number)
);
CREATE INDEX ix_installments_due ON receivable_installments (due_date);

CREATE TABLE payments (
    id               BIGSERIAL PRIMARY KEY,
    customer_id      BIGINT        REFERENCES customers (id),
    sale_id          BIGINT        REFERENCES sales (id),  -- preenchido quando aplicado a uma venda especifica
    amount           NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    method           VARCHAR(20)   NOT NULL CHECK (method IN ('DINHEIRO', 'PIX', 'DEBITO', 'CREDITO')),
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('CONFIRMED', 'REVERSED')),
    paid_at          TIMESTAMPTZ   NOT NULL,
    user_id          BIGINT        NOT NULL REFERENCES users (id),
    notes            VARCHAR(500),
    idempotency_key  VARCHAR(64)   NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    reversed_at      TIMESTAMPTZ,
    reversed_by      BIGINT        REFERENCES users (id),
    reversal_reason  VARCHAR(500),
    CONSTRAINT ck_payments_reversal CHECK (status <> 'REVERSED' OR (reversed_at IS NOT NULL AND reversal_reason IS NOT NULL))
);
CREATE UNIQUE INDEX ux_payments_idempotency ON payments (idempotency_key);
CREATE INDEX ix_payments_customer ON payments (customer_id);
CREATE INDEX ix_payments_paid_at ON payments (paid_at);

CREATE TABLE payment_allocations (
    id              BIGSERIAL PRIMARY KEY,
    payment_id      BIGINT        NOT NULL REFERENCES payments (id),
    installment_id  BIGINT        NOT NULL REFERENCES receivable_installments (id),
    amount          NUMERIC(12,2) NOT NULL CHECK (amount > 0)
);
CREATE INDEX ix_allocations_payment ON payment_allocations (payment_id);
CREATE INDEX ix_allocations_installment ON payment_allocations (installment_id);

CREATE TABLE expense_categories (
    id      BIGSERIAL PRIMARY KEY,
    name    VARCHAR(80) NOT NULL,
    active  BOOLEAN     NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX ux_expense_categories_name ON expense_categories (lower(name));

CREATE TABLE expenses (
    id                BIGSERIAL PRIMARY KEY,
    description       VARCHAR(200)  NOT NULL,
    category_id       BIGINT        NOT NULL REFERENCES expense_categories (id),
    amount            NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    competence_date   DATE          NOT NULL,
    due_date          DATE          NOT NULL,
    paid_date         DATE,
    payment_method    VARCHAR(20)   CHECK (payment_method IN ('DINHEIRO', 'PIX', 'DEBITO', 'CREDITO', 'BOLETO', 'TRANSFERENCIA')),
    status            VARCHAR(20)   NOT NULL CHECK (status IN ('PENDENTE', 'PAGA', 'CANCELADA')),
    notes             VARCHAR(1000),
    idempotency_key   VARCHAR(64)   NOT NULL,
    created_by        BIGINT        NOT NULL REFERENCES users (id),
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_expenses_paid CHECK (status <> 'PAGA' OR (paid_date IS NOT NULL AND payment_method IS NOT NULL))
);
CREATE UNIQUE INDEX ux_expenses_idempotency ON expenses (idempotency_key);
CREATE INDEX ix_expenses_due ON expenses (due_date);
CREATE INDEX ix_expenses_competence ON expenses (competence_date);

CREATE TABLE audit_logs (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       REFERENCES users (id),
    action      VARCHAR(60)  NOT NULL,
    entity      VARCHAR(60)  NOT NULL,
    entity_id   BIGINT,
    details     VARCHAR(2000),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_entity ON audit_logs (entity, entity_id);
CREATE INDEX ix_audit_created ON audit_logs (created_at);

-- Dados iniciais (somente configuracao; nenhum dado real da loja).
INSERT INTO categories (name) VALUES
    ('Roupas'), ('Perfumes'), ('Cremes corporais'), ('Cosméticos'), ('Acessórios'), ('Outros');

INSERT INTO expense_categories (name) VALUES
    ('Compra de mercadorias'), ('Aluguel'), ('Energia'), ('Água'), ('Internet'),
    ('Transporte'), ('Embalagens'), ('Outras despesas');
