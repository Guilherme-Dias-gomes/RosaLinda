# ERP Loja — roupas, perfumaria e cosméticos (MVP)

ERP web para uma loja de pequeno porte. Substitui as anotações em papel: localize o cliente e veja na hora
quanto ele deve, de onde vem cada valor, as parcelas vencidas e o histórico de compras e pagamentos.

**Stack:** Angular 21 + Angular Material · Spring Boot 4.1 (Java 21) · PostgreSQL (Supabase) · Flyway ·
Testcontainers · Vercel (frontend) · Render (API).

## Funcionalidades
- Login de funcionários (ADMIN / VENDEDOR), sessão em cookie HttpOnly, CSRF, revogação no logout.
- Clientes com saldo devedor na listagem, **Consultar saldo**, demonstrativo de débitos imprimível e históricos.
- Produtos com SKU por variação (tamanho/cor), categorias, estoque mínimo, entradas e ajustes com justificativa e histórico de movimentações.
- Nova venda rápida (busca e leitor de código de barras): à vista, parcial ou fiado, parcelada, com desconto limitado por perfil.
- Contas a receber: devedores, parcelas vencidas, pagamentos parciais ou integrais **idempotentes**, estornos.
- Cancelamento de venda com devolução de estoque e auditoria.
- Contas a pagar (competência × vencimento × pagamento).
- Dashboard (faturamento ≠ recebimentos ≠ a receber) e 12 relatórios com exportação CSV.

## Executar localmente

Requisitos: Java 21, Node 20.19+ (testado com 24), Docker.

```bash
# 1. Banco local
docker compose up -d db

# 2. Backend (perfil dev; cria o admin inicial na primeira execução)
cd backend
APP_BOOTSTRAP_ADMIN_EMAIL=admin@loja.local APP_BOOTSTRAP_ADMIN_PASSWORD='Admin-Local-123' ./mvnw spring-boot:run
#   API: http://localhost:8080/api/v1  ·  Swagger: http://localhost:8080/swagger-ui.html

# 3. Frontend (proxy /api -> localhost:8080)
cd frontend
npm ci
npm start
#   http://localhost:4200
```

No Windows/PowerShell, defina as variáveis com `$env:APP_BOOTSTRAP_ADMIN_EMAIL="..."` antes de `.\mvnw.cmd spring-boot:run`.

Alternativa sem configurar banco: `./mvnw spring-boot:test-run` sobe um PostgreSQL temporário em container (os dados se perdem ao encerrar).

## Variáveis de ambiente
Ver [.env.example](.env.example). Principais (backend): `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`,
`SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`, `APP_CORS_ALLOWED_ORIGINS`, `APP_BOOTSTRAP_ADMIN_EMAIL`,
`APP_BOOTSTRAP_ADMIN_PASSWORD`, `SPRING_PROFILES_ACTIVE=prod`. O frontend **não** tem segredos.

## Migrations
O Flyway aplica automaticamente, na inicialização, as migrations de `backend/src/main/resources/db/migration`, no schema `erp`.
Nova alteração de banco = novo arquivo `V<n>__descricao.sql`. **Nunca edite uma migration já aplicada.**

## Testes
```bash
cd backend && ./mvnw verify          # 48 testes (unitários + integração com PostgreSQL real; requer Docker)
cd frontend && npx ng test --watch=false
./scripts/e2e-aceite.sh               # critérios de aceite via HTTP (BASE, ADMIN_EMAIL, ADMIN_PASSWORD)
```

## Documentação
- [docs/PLANO-E-DECISOES.md](docs/PLANO-E-DECISOES.md) — inspeção inicial, decisões e permissões
- [docs/ARQUITETURA.md](docs/ARQUITETURA.md) — arquitetura, pastas, modelo de dados (ER), fluxos de venda e pagamento, regras de saldo, segurança
- [docs/SUPABASE.md](docs/SUPABASE.md) — papel de banco, conexão, chaves, backup e recuperação
- [docs/DEPLOY.md](docs/DEPLOY.md) — GitHub, Render, Vercel
- [docs/LIMITACOES.md](docs/LIMITACOES.md) — limites dos planos gratuitos, problemas conhecidos, próximos passos
