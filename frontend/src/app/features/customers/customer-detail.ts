import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { Customer, DebtStatement, PAYMENT_METHOD_LABELS, Page, Payment, SaleSummary } from '../../core/models';
import { confirmAction } from '../../shared/confirm-dialog';
import { EmptyState } from '../../shared/empty-state';
import { Notify } from '../../shared/notify';
import { StatusChip } from '../../shared/status-chip';
import { PaymentDialog } from '../receivables/payment-dialog';
import { CustomerFormDialog } from './customer-form';

/** Detalhes do cliente: responde "quanto essa pessoa ainda deve?" e explica a origem de cada valor. */
@Component({
  selector: 'app-customer-detail',
  imports: [CurrencyPipe, DatePipe, RouterLink, MatButtonModule, MatIconModule, MatTabsModule, MatTableModule,
    MatPaginatorModule, MatProgressBarModule, MatTooltipModule, StatusChip, EmptyState],
  template: `
    @if (customer(); as c) {
      <div class="page-header">
        <div>
          <a routerLink="/clientes" class="muted back no-print">← Clientes</a>
          <h1>{{ c.name }} @if (!c.active) { <app-status value="INATIVO" /> }</h1>
          <div class="muted">{{ c.phone ?? 'Sem telefone' }} @if (c.email) { · {{ c.email }} }</div>
        </div>
        <div class="actions no-print">
          <button mat-flat-button (click)="pay()" [disabled]="(statement()?.summary?.balance ?? 0) <= 0">
            <mat-icon>payments</mat-icon> Registrar pagamento</button>
          <button mat-stroked-button [routerLink]="['/vendas/nova']" [queryParams]="{ cliente: c.id }">
            <mat-icon>point_of_sale</mat-icon> Nova venda</button>
          <button mat-stroked-button (click)="edit(c)"><mat-icon>edit</mat-icon> Editar</button>
          <button mat-stroked-button (click)="print()"><mat-icon>print</mat-icon> Imprimir demonstrativo</button>
          @if (auth.isAdmin()) {
            <button mat-button (click)="toggleActive(c)">{{ c.active ? 'Desativar' : 'Reativar' }}</button>
          }
        </div>
      </div>

      @if (statement(); as st) {
        <div class="kpis">
          <div class="kpi" [class.danger]="st.summary.balance > 0" [class.ok]="st.summary.balance === 0">
            <div class="ico"><mat-icon>account_balance_wallet</mat-icon></div>
            <div class="body"><div class="label">Saldo devedor atual</div>
            <div class="value">{{ st.summary.balance | currency }}</div>
            <div class="note">{{ st.summary.openInstallments }} parcela(s) em aberto</div></div>
          </div>
          <div class="kpi" [class.danger]="st.summary.overdueAmount > 0">
            <div class="ico"><mat-icon>event_busy</mat-icon></div>
            <div class="body"><div class="label">Vencido</div>
            <div class="value">{{ st.summary.overdueAmount | currency }}</div>
            <div class="note">{{ st.summary.overdueInstallments }} parcela(s) vencida(s)</div></div>
          </div>
          <div class="kpi">
            <div class="ico"><mat-icon>shopping_bag</mat-icon></div>
            <div class="body"><div class="label">Total comprado</div>
            <div class="value">{{ st.summary.totalPurchased | currency }}</div>
            <div class="note">Última compra: {{ (st.summary.lastPurchaseAt | date: 'dd/MM/yyyy') ?? '—' }}</div></div>
          </div>
          <div class="kpi">
            <div class="ico"><mat-icon>savings</mat-icon></div>
            <div class="body"><div class="label">Total pago</div>
            <div class="value">{{ st.summary.totalPaid | currency }}</div>
            <div class="note">Último pagamento: {{ (st.summary.lastPaymentAt | date: 'dd/MM/yyyy') ?? '—' }}</div></div>
          </div>
        </div>

        <div class="panel">
          <h2>Demonstrativo de débitos <span class="muted small">(gerado em {{ st.generatedOn | date: 'dd/MM/yyyy' }})</span></h2>
          <p class="muted small">Saldo devedor = total das compras válidas − pagamentos válidos. Vendas canceladas e
            pagamentos estornados não entram no cálculo.</p>
          @for (s of st.sales; track s.saleId) {
            <div class="sale-debt">
              <div class="sale-head">
                <a [routerLink]="['/vendas', s.saleId]"><strong>Venda nº {{ s.saleNumber }}</strong></a>
                <span class="muted">{{ s.date | date: 'dd/MM/yyyy' }}</span>
                <span class="spacer"></span>
                <span>Total {{ s.total | currency }}</span>
                <span class="ok-text">Pago {{ s.paid | currency }}</span>
                <span class="danger-text">Em aberto {{ s.remaining | currency }}</span>
              </div>
              <table class="mini">
                <tr><th>Parcela</th><th>Vencimento</th><th class="num">Valor</th><th class="num">Pago</th><th class="num">Em aberto</th><th></th></tr>
                @for (i of s.installments; track i.installmentId) {
                  <tr>
                    <td>{{ i.number === 0 ? 'Entrada' : i.number }}</td>
                    <td>{{ i.dueDate | date: 'dd/MM/yyyy' }}</td>
                    <td class="num">{{ i.amount | currency }}</td>
                    <td class="num">{{ i.paid | currency }}</td>
                    <td class="num">{{ i.remaining | currency }}</td>
                    <td>
                      @if (i.remaining === 0) { <app-status value="PAGA" /> }
                      @else if (i.overdue) { <span class="chip chip-danger">Vencida há {{ i.daysOverdue }} dia(s)</span> }
                      @else { <app-status value="A_VENCER" /> }
                    </td>
                  </tr>
                }
              </table>
            </div>
          } @empty {
            <app-empty icon="task_alt" title="Nenhum débito em aberto" hint="Este cliente não deve nada à loja." />
          }
          <div class="total-line">Saldo devedor total: <strong>{{ st.summary.balance | currency }}</strong></div>
        </div>
      }

      <mat-tab-group class="panel no-print" animationDuration="0ms">
        <mat-tab label="Histórico de compras">
          <table mat-table [dataSource]="sales()?.content ?? []">
            <ng-container matColumnDef="number"><th mat-header-cell *matHeaderCellDef>Venda</th>
              <td mat-cell *matCellDef="let s">{{ s.number }}</td></ng-container>
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Data</th>
              <td mat-cell *matCellDef="let s">{{ s.date | date: 'dd/MM/yyyy HH:mm' }}</td></ng-container>
            <ng-container matColumnDef="total"><th mat-header-cell *matHeaderCellDef class="num">Total</th>
              <td mat-cell *matCellDef="let s" class="num">{{ s.total | currency }}</td></ng-container>
            <ng-container matColumnDef="remaining"><th mat-header-cell *matHeaderCellDef class="num">Em aberto</th>
              <td mat-cell *matCellDef="let s" class="num">{{ s.remaining | currency }}</td></ng-container>
            <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Situação</th>
              <td mat-cell *matCellDef="let s"><app-status [value]="s.financialStatus" /></td></ng-container>
            <tr mat-header-row *matHeaderRowDef="saleCols"></tr>
            <tr mat-row *matRowDef="let r; columns: saleCols" class="clickable" (click)="router.navigate(['/vendas', r.id])"></tr>
          </table>
          @if (sales()?.content?.length === 0) { <app-empty icon="receipt_long" title="Nenhuma compra registrada" /> }
          <mat-paginator [length]="sales()?.totalElements ?? 0" [pageSize]="10" (page)="loadSales($event)" />
        </mat-tab>
        <mat-tab label="Histórico de pagamentos">
          <table mat-table [dataSource]="payments()?.content ?? []">
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Data</th>
              <td mat-cell *matCellDef="let p">{{ p.paidAt | date: 'dd/MM/yyyy HH:mm' }}</td></ng-container>
            <ng-container matColumnDef="method"><th mat-header-cell *matHeaderCellDef>Forma</th>
              <td mat-cell *matCellDef="let p">{{ methodLabels[p.method] }}</td></ng-container>
            <ng-container matColumnDef="applied"><th mat-header-cell *matHeaderCellDef>Aplicado em</th>
              <td mat-cell *matCellDef="let p">
                @for (a of p.allocations; track a.installmentId) {
                  <div class="small">Venda {{ a.saleNumber }} / {{ a.installmentNumber === 0 ? 'entrada' : 'parc. ' + a.installmentNumber }}: {{ a.amount | currency }}</div>
                }
              </td></ng-container>
            <ng-container matColumnDef="user"><th mat-header-cell *matHeaderCellDef>Recebido por</th>
              <td mat-cell *matCellDef="let p">{{ p.userName }}</td></ng-container>
            <ng-container matColumnDef="amount"><th mat-header-cell *matHeaderCellDef class="num">Valor</th>
              <td mat-cell *matCellDef="let p" class="num" [class.strike]="p.status === 'REVERSED'">{{ p.amount | currency }}</td></ng-container>
            <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Situação</th>
              <td mat-cell *matCellDef="let p">
                <app-status [value]="p.status" />
                @if (p.reversalReason) { <div class="small muted" [matTooltip]="p.reversalReason">{{ p.reversalReason }}</div> }
              </td></ng-container>
            <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
              <td mat-cell *matCellDef="let p">
                @if (auth.isAdmin() && p.status === 'CONFIRMED') {
                  <button mat-button (click)="reverse(p)">Estornar</button>
                }
              </td></ng-container>
            <tr mat-header-row *matHeaderRowDef="payCols"></tr>
            <tr mat-row *matRowDef="let r; columns: payCols"></tr>
          </table>
          @if (payments()?.content?.length === 0) { <app-empty icon="payments" title="Nenhum pagamento registrado" /> }
          <mat-paginator [length]="payments()?.totalElements ?? 0" [pageSize]="10" (page)="loadPayments($event)" />
        </mat-tab>
        <mat-tab label="Dados cadastrais">
          <dl class="data">
            <dt>CPF</dt><dd>{{ c.cpf ?? '—' }}</dd>
            <dt>Endereço</dt><dd>{{ c.address ?? '—' }}</dd>
            <dt>Observações</dt><dd>{{ c.notes ?? '—' }}</dd>
            <dt>Cadastrado em</dt><dd>{{ c.createdAt | date: 'dd/MM/yyyy' }}</dd>
          </dl>
        </mat-tab>
      </mat-tab-group>
    } @else {
      <mat-progress-bar mode="indeterminate" />
    }
  `,
  styles: `
    .back { text-decoration: none; font-size: 13px; }
    .small { font-size: 12px; }
    .sale-debt { border: 1px solid var(--border); border-radius: 10px; padding: 10px 12px; margin-bottom: 10px; }
    .sale-head { display: flex; gap: 12px; flex-wrap: wrap; align-items: baseline; margin-bottom: 6px; }
    table.mini { width: 100%; border-collapse: collapse; font-size: 13px; }
    table.mini th { text-align: left; color: var(--muted); font-weight: 500; padding: 4px 6px; }
    table.mini td { padding: 4px 6px; border-top: 1px solid var(--border); }
    .total-line { text-align: right; font-size: 16px; margin-top: 8px; }
    .strike { text-decoration: line-through; color: var(--muted); }
    dl.data { display: grid; grid-template-columns: 160px 1fr; gap: 8px; padding: 16px; }
    dt { color: var(--muted); }
    dd { margin: 0; white-space: pre-line; }
  `,
})
export class CustomerDetailPage {
  id = input.required<string>();
  auth = inject(Auth);
  router = inject(Router);
  private api = inject(Api);
  private dialog = inject(MatDialog);
  private notify = inject(Notify);
  methodLabels: Record<string, string> = PAYMENT_METHOD_LABELS;
  customer = signal<Customer | null>(null);
  statement = signal<DebtStatement | null>(null);
  sales = signal<Page<SaleSummary> | null>(null);
  payments = signal<Page<Payment> | null>(null);
  saleCols = ['number', 'date', 'total', 'remaining', 'status'];
  payCols = ['date', 'method', 'applied', 'user', 'amount', 'status', 'actions'];

  constructor() {
    effect(() => {
      const id = Number(this.id());
      this.api.customer(id).subscribe((c) => this.customer.set(c));
      this.reload();
    });
  }

  private get cid(): number {
    return Number(this.id());
  }

  reload(): void {
    this.api.statement(this.cid).subscribe((s) => this.statement.set(s));
    this.loadSales();
    this.loadPayments();
  }

  loadSales(e?: PageEvent): void {
    this.api.sales({ customerId: this.cid, page: e?.pageIndex ?? 0, size: 10 }).subscribe((p) => this.sales.set(p));
  }

  loadPayments(e?: PageEvent): void {
    this.api.payments({ customerId: this.cid, page: e?.pageIndex ?? 0, size: 10 }).subscribe((p) => this.payments.set(p));
  }

  pay(): void {
    const c = this.customer()!;
    this.dialog.open(PaymentDialog, {
      width: '480px', maxWidth: '95vw',
      data: { customerId: c.id, customerName: c.name, saleId: null, saleNumber: null,
              outstanding: this.statement()?.summary.balance ?? 0 },
    }).afterClosed().subscribe((r) => r && this.reload());
  }

  edit(c: Customer): void {
    this.dialog.open(CustomerFormDialog, { data: c, width: '640px', maxWidth: '95vw' }).afterClosed()
      .subscribe((u) => u && this.customer.set(u));
  }

  toggleActive(c: Customer): void {
    confirmAction(this.dialog, {
      title: c.active ? 'Desativar cliente' : 'Reativar cliente',
      message: c.active ? 'O cliente deixa de aparecer na busca padrão. O histórico financeiro é preservado.' : 'O cliente volta a aparecer nas buscas.',
      danger: c.active,
    }).subscribe((ok) => ok && this.api.setCustomerActive(c.id, !c.active).subscribe((u) => {
      this.customer.set(u);
      this.notify.success(u.active ? 'Cliente reativado.' : 'Cliente desativado.');
    }));
  }

  reverse(p: Payment): void {
    confirmAction(this.dialog, {
      title: 'Estornar pagamento',
      message: `O pagamento de R$ ${p.amount.toFixed(2).replace('.', ',')} continuará no histórico como estornado e o valor volta para o saldo devedor.`,
      reasonLabel: 'Motivo do estorno',
      confirmLabel: 'Estornar',
      danger: true,
    }).subscribe((reason) => typeof reason === 'string' && this.api.reversePayment(p.id, reason).subscribe(() => {
      this.notify.success('Pagamento estornado.');
      this.reload();
    }));
  }

  print(): void {
    window.print();
  }
}
