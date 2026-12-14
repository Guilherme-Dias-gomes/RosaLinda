#!/usr/bin/env bash
# Roteiro de aceite do MVP (secao 17) executado via HTTP, pela mesma origem do frontend.
# Uso: BASE=http://localhost:4200 ADMIN_EMAIL=... ADMIN_PASSWORD=... ./scripts/e2e-aceite.sh
# Cria dados de TESTE (clientes/produtos com o prefixo "E2E"). Nao use em producao com dados reais.
set -euo pipefail
BASE="${BASE:-http://localhost:4200}"
API="$BASE/api/v1"
JAR_A=$(mktemp); JAR_V=$(mktemp)
trap 'rm -f "$JAR_A" "$JAR_V"' EXIT
pass() { echo "  [OK] $*"; }
fail() { echo "  [FALHOU] $*"; exit 1; }
xsrf() { grep XSRF-TOKEN "$1" | awk '{print $7}' | tail -1; }
uuid() { cat /proc/sys/kernel/random/uuid 2>/dev/null || python -c "import uuid;print(uuid.uuid4())"; }
jget() { python -c "import sys,json;d=json.load(sys.stdin);print(eval('d'+sys.argv[1]))" "$1"; }

login() { # jar email senha
  curl -s -c "$1" -b "$1" "$API/auth/csrf" -o /dev/null
  curl -s -c "$1" -b "$1" -X POST "$API/auth/login" -H 'Content-Type: application/json' \
       -d "{\"email\":\"$2\",\"password\":\"$3\"}" -o /dev/null -w "%{http_code}"
}
req() { # jar metodo url [body] [idempotency]
  local args=(-s -c "$1" -b "$1" -X "$2" "$3" -H 'Content-Type: application/json' -H "X-XSRF-TOKEN: $(xsrf "$1")")
  [ -n "${4:-}" ] && args+=(-d "$4")
  [ -n "${5:-}" ] && args+=(-H "Idempotency-Key: $5")
  curl "${args[@]}"
}

echo "1. Administrador entra no sistema"
[ "$(login "$JAR_A" "$ADMIN_EMAIL" "$ADMIN_PASSWORD")" = "200" ] && pass "login" || fail "login admin"

TAG="E2E-$(date +%s)"
echo "2. Cadastra um cliente"
CID=$(req "$JAR_A" POST "$API/customers" "{\"name\":\"$TAG Cliente\",\"phone\":\"(11) 90000-0000\"}" | jget "['id']")
pass "cliente $CID"

echo "3. Cadastra produto com estoque"
PID=$(req "$JAR_A" POST "$API/products" "{\"sku\":\"$TAG\",\"name\":\"$TAG Perfume\",\"categoryId\":2,\"costPrice\":90,\"salePrice\":250,\"minStock\":1,\"initialStock\":3}" | jget "['id']")
pass "produto $PID (estoque 3)"

echo "4-7. Venda de R\$250 com R\$100 pagos no ato"
SALE=$(req "$JAR_A" POST "$API/sales" "{\"customerId\":$CID,\"items\":[{\"productId\":$PID,\"quantity\":1}],\"paidNow\":100,\"paymentMethod\":\"PIX\",\"installments\":1,\"expectedTotal\":250}" "$(uuid)")
echo "$SALE" | jget "['summary']['remaining']" | grep -q "^150" && pass "saldo pendente 150" || fail "saldo da venda: $SALE"
STOCK=$(req "$JAR_A" GET "$API/products/$PID" | jget "['stockQuantity']")
[ "$STOCK" = "2" ] && pass "estoque reduzido para 2" || fail "estoque $STOCK"

echo "8-9. Sai e entra novamente; saldo persistido"
req "$JAR_A" POST "$API/auth/logout" > /dev/null
[ "$(curl -s -b "$JAR_A" -o /dev/null -w '%{http_code}' "$API/customers/$CID/balance")" = "401" ] && pass "sessao encerrada" || fail "logout"
login "$JAR_A" "$ADMIN_EMAIL" "$ADMIN_PASSWORD" > /dev/null
BAL=$(req "$JAR_A" GET "$API/customers/$CID/balance" | jget "['balance']")
[ "${BAL%%.*}" = "150" ] && pass "saldo 150 apos novo login" || fail "saldo $BAL"

echo "10. Vendedor pesquisa o cliente e consulta a divida"
VEMAIL="vend-$TAG@teste.local"
req "$JAR_A" POST "$API/users" "{\"name\":\"$TAG Vendedor\",\"email\":\"$VEMAIL\",\"password\":\"Vendedor-E2E-1\",\"role\":\"VENDEDOR\"}" > /dev/null
login "$JAR_V" "$VEMAIL" "Vendedor-E2E-1" > /dev/null
FOUND=$(req "$JAR_V" GET "$API/customers?q=$TAG" | jget "['content'][0]['balance']")
[ "${FOUND%%.*}" = "150" ] && pass "busca mostra saldo 150 sem calculo manual" || fail "busca $FOUND"

echo "11-12. Vendedor registra pagamento parcial de R\$50"
KEY=$(uuid)
PAY=$(req "$JAR_V" POST "$API/payments" "{\"customerId\":$CID,\"amount\":50,\"method\":\"DINHEIRO\"}" "$KEY")
echo "$PAY" | jget "['customerBalanceAfter']" | grep -q "^100" && pass "saldo atualizado para 100" || fail "pagamento: $PAY"

echo "13. Historico completo"
NPAY=$(req "$JAR_V" GET "$API/payments?customerId=$CID" | jget "['totalElements']")
NSALE=$(req "$JAR_V" GET "$API/sales?customerId=$CID" | jget "['totalElements']")
[ "$NPAY" = "2" ] && [ "$NSALE" = "1" ] && pass "1 venda e 2 pagamentos no historico" || fail "historico $NSALE/$NPAY"

echo "14. Repeticao do mesmo pagamento nao duplica"
CODE=$(req "$JAR_V" POST "$API/payments" "{\"customerId\":$CID,\"amount\":50,\"method\":\"DINHEIRO\"}" "$KEY" -o /dev/null; true)
BAL=$(req "$JAR_V" GET "$API/customers/$CID/balance" | jget "['balance']")
[ "${BAL%%.*}" = "100" ] && pass "saldo continua 100" || fail "duplicou: $BAL"

echo "15. Venda acima do estoque e rejeitada"
R=$(req "$JAR_V" POST "$API/sales" "{\"customerId\":$CID,\"items\":[{\"productId\":$PID,\"quantity\":5}],\"paidNow\":0}" "$(uuid)")
echo "$R" | grep -q ESTOQUE_INSUFICIENTE && pass "rejeitada (ESTOQUE_INSUFICIENTE)" || fail "$R"

echo "17. Vendedor nao executa operacoes administrativas"
for url in "$API/users" "$API/dashboard" "$API/reports/vendas" "$API/expenses"; do
  C=$(curl -s -b "$JAR_V" -o /dev/null -w '%{http_code}' "$url")
  [ "$C" = "403" ] && pass "403 em ${url#$API}" || fail "$url -> $C"
done
C=$(curl -s -o /dev/null -w '%{http_code}' "$API/customers")
[ "$C" = "401" ] && pass "401 sem autenticacao" || fail "anonimo -> $C"

echo "Aceite concluido com sucesso."
