# Limitações, problemas conhecidos e próximos passos

## Planos gratuitos (conferir os valores atuais nas páginas oficiais antes de contratar)

| Serviço | Limite | Consequência para a homologação |
|---|---|---|
| Render Free | Suspende após cerca de 15 min sem tráfego; 512 MB de RAM; CPU compartilhada; 750 h/mês | A primeira requisição após a pausa leva de 30 a 60 s ou mais. A API usou cerca de 370 MB em teste com limite de 512 MB e iniciou em cerca de 23 s (pode ser mais lento na CPU compartilhada) |
| Render Free | Sem disco persistente | Sem impacto: os dados ficam no Supabase |
| Supabase Free | Banco de cerca de 500 MB; projeto pausado após 1 semana sem uso; sem PITR e sem backup restaurável pelo usuário | Fazer `pg_dump` manual (SUPABASE.md §4); acessar o sistema pelo menos uma vez por semana |
| Supabase Free | Conexões limitadas no pooler | Pool do backend limitado a 5 conexões |
| Vercel Hobby | Uso não comercial pelos termos do plano; limites de banda e execução | Para uso comercial oficial, avaliar o plano Pro |

**Homologação gratuita não é produção.** Antes de usar o sistema como controle financeiro oficial: plano com backup e PITR, backup externo testado, domínio próprio, monitoramento e revisão de permissões.

## Limitações funcionais do MVP

1. **Devolução parcial de itens não implementada.** Existe o cancelamento integral, com devolução do estoque e anulação da obrigação. Uma devolução parcial exige definir regras de crédito, troca e condição do produto.
2. **Cancelamento com pagamentos**: só depois de estornar os pagamentos. O sistema não cria crédito nem devolução automaticamente.
3. **Sem crédito antecipado**: pagamento maior que o saldo é rejeitado, e não há troco nem saldo a favor do cliente.
4. **Pedidos em aberto / reserva de estoque**: não implementados (status `OPEN` reservado no modelo).
5. **Recuperação de senha por e-mail**: não implementada. O ADMIN redefine a senha do funcionário (exige serviço SMTP para automatizar).
6. **Limite de tentativas de login em memória**: vale para uma instância. Atrás de proxies, o IP vem de `X-Forwarded-For`; um atacante que forje IPs só consegue tentar 5 senhas por e-mail por IP a cada 15 min. Com várias instâncias, mover o controle para o banco.
7. **Desconto apenas no total da venda** (não por item). O lucro bruto por produto não rateia o desconto geral.
8. **Edição de parcelas** (renegociar vencimentos) não disponível; o vencimento é definido na venda.
9. **Relatórios** limitados a 5.000 linhas por consulta (há aviso na tela); a paginação é feita no navegador.
10. **Sem multiloja**: o modelo permite adicionar `store_id` no futuro.
11. **Campos de data nativos**: o formato de exibição segue o idioma do navegador (dd/mm/aaaa em navegadores em português).

## Próximos passos recomendados
1. Devolução parcial e crédito do cliente (com regra definida pela loja).
2. Pedidos com reserva explícita de estoque.
3. Recuperação de senha por e-mail e autenticação em dois fatores para ADMIN.
4. Renegociação de parcelas e juros/multa por atraso (se a loja quiser).
5. Comprovante de venda/recibo para impressão térmica e envio por WhatsApp.
6. Backup automatizado (GitHub Actions agendado com `pg_dump` para armazenamento privado).
7. Observabilidade: alertas de erro e de saúde (UptimeRobot ou similar no `/actuator/health`).
8. Testes end-to-end de interface automatizados no CI (Playwright).
