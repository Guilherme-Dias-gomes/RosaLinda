import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { PAYMENT_METHOD_LABELS, Payment, SaleDetail } from '../../core/models';
import { confirmAction } from '../../shared/confirm-dialog';
import { Notify } from '../../shared/notify';
import { StatusChip } from '../../shared/status-chip';
import { PaymentDialog } from '../receivables/payment-dialog';

@Component({
  selector: 'app-sale-detail',
  imports: [CurrencyPipe, DatePipe, RouterLink, MatButtonModule, MatIconModule, MatProgressBarModule, StatusChip],
  template: `
    @if (sale(); as s) {
      <div class="page-header">
        <div>
          <a routerLink="/vendas" class="muted back no-print">← Vendas</a>
          <h1>Venda nº {{ s.summary.number }} <app-status [value]="s.summary.financialStatus" /></h1>
          <div class="muted">{{ s.summary.date | date: 'dd/MM/yyyy HH:mm' }} · vendedor {{ s.summary.userName }}</div>
        </div>
        <div class="actions no-print">
          @if (s.summary.remaining > 0 && s.summary.customerId) {
            <button mat-flat-button (click)="pay(s)"><mat-icon>payments</mat-icon> Registrar pagamento</button>
          }
          <button mat-stroked-button (click)="print()"><mat-icon>print</mat-icon> Imprimir</button>
          @if (auth.isAdmin() && s.summary.status === 'CONFIRMED') {
            <button mat-button class="danger-text" (click)="cancel(s)">Cancelar venda</button>
          }
        </div>
      </div>

      @if (s.summary.status === 'CANCELLED') {
        <div class="panel cancelled">
          <strong>Venda cancelada</strong> em {{ s.cancelledAt | date: 'dd/MM/yyyy HH:mm' }} por {{ s.cancelledByName }}.
          Motivo: {{ s.cancelReason }}. O estoque foi devolvido e a venda não compõe saldo nem faturamento.
        </div>
      }

      <div class="grid">
        <div class="panel">
          <h2>Itens</h2>
          <table class="mini">
            <tr><th>Produto</th><th class="num">Qtd.</th><th class="num">Preço unit.</th><th class="num">Subtotal</th></tr>
            @for (i of s.items; track i.id) {
              <tr><td>{{ i.productName }} <span class="muted small">{{ i.sku }}</span></td>
                <td class="num">{{ i.quantity }}</td><td class="num">{{ i.unitPrice | currency }}</td>
                <td class="num">{{ i.total | currency }}</td></tr>
            }
            <tr class="sum"><td colspan="3">Subtotal</td><td class="num">{{ s.subtotal | currency }}</td></tr>
            <tr><td colspan="3">Desconto</td><td class="num">− {{ s.discount | currency }}</td></tr>
            <tr class="sum big"><td colspan="3">Total</td><td class="num">{{ s.summary.total | currency }}</td></tr>
          </table>
        </div>
        <div class="panel">
          <h2>Financeiro</h2>
          <p>Cliente:
            @if (s.summary.customerId) { <a [routerLink]="['/clientes', s.summary.customerId]">{{ s.summary.customerName }}</a> }
            @else { <span class="muted">não identificado</span> }
          </p>
          <div class="kv"><span>Total</span><strong>{{ s.summary.total | currency }}</strong></div>
          <div class="kv"><span>Pago</span><strong class="ok-text">{{ s.summary.paid | currency }}</strong></div>
          <div class="kv"><span>Em aberto</span><strong class="danger-text">{{ s.summary.remaining | currency }}</strong></div>
          @if (s.installments.length) {
            <h3>Parcelas</h3>
            <table class="mini">
              <tr><th>Parcela</th><th>Vencimento</th><th class="num">Valor</th><th class="num">Em aberto</th><th></th></tr>
              @for (i of s.installments; track i.installmentId) {
                <tr><td>{{ i.number === 0 ? 'Entrada' : i.number }}</td><td>{{ i.dueDate | date: 'dd/MM/yyyy' }}</td>
                  <td class="num">{{ i.amount | currency }}</td><td class="num">{{ i.remaining | currency }}</td>
                  <td>@if (i.remaining === 0) { <app-status value="PAGA" /> } @else if (i.overdue) { <app-status value="VENCIDA" /> }</td></tr>
              }
            </table>
          }
          <h3>Pagamentos</h3>
          @for (p of payments(); track p.id) {
            <div class="pay" [class.reversed]="p.status === 'REVERSED'">
              <span>{{ p.paidAt | date: 'dd/MM/yyyy HH:mm' }} · {{ labels[p.method] }} · {{ p.userName }}</span>
              <span class="spacer"></span>
              <strong>{{ amountFor(p) | currency }}</strong>
              <app-status [value]="p.status" />
              @if (auth.isAdmin() && p.status === 'CONFIRMED') {
                <button mat-button class="no-print" (click)="reverse(p)">Estornar</button>
              }
            </div>
            @if (p.reversalReason) { <div class="muted small">Estorno: {{ p.reversalReason }}</div> }
          } @empty { <p class="muted">Nenhum pagamento.</p> }
        </div>
      </div>
    } @else { <mat-progress-bar mode="indeterminate" /> }
  `,
  styles: `
    .back { text-decoration: none; font-size: 13px; }
    .small { font-size: 12px; }
    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
    @media (max-width: 959px) { .grid { grid-template-columns: 1fr; } }
    table.mini { width: 100%; border-collapse: collapse; font-size: 14px; }
    table.mini th { text-align: left; color: var(--muted); font-weight: 500; padding: 6px; }
    table.mini td { padding: 6px; border-top: 1px solid var(--border); }
    .sum td { font-weight: 500; }
    .big td { font-size: 18px; font-weight: 600; }
    .kv { display: flex; justify-content: space-between; padding: 4px 0; }
    h3 { font-size: 14px; font-weight: 500; margin: 16px 0 6px; }
    .pay { display: flex; align-items: center; gap: 8px; padding: 6px 0; border-top: 1px solid var(--border); flex-wrap: wrap; }
    .pay.reversed strong { text-decoration: line-through; color: var(--muted); }
    .cancelled { background: var(--danger-bg); border-color: #f5c6d0; }
  `,
})
export class SaleDetailPage {
  id = input.required<string>();
  auth = inject(Auth);
  private api = inject(Api);
  private dialog = inject(MatDialog);
  private notify = inject(Notify);
  labels = PAYMENT_METHOD_LABELS;
  sale = signal<SaleDetail | null>(null);
  payments = signal<Payment[]>([]);

  constructor() {
    effect(() => this.load(Number(this.id())));
  }

  load(id: number): void {
    this.api.sale(id).subscribe((s) => this.sale.set(s));
    this.api.payments({ saleId: id, size: 100 }).subscribe((p) => this.payments.set(p.content));
  }

  /** Parte do pagamento aplicada a esta venda (um pagamento pode cobrir varias vendas). */
  amountFor(p: Payment): number {
    const sid = Number(this.id());
    const part = p.allocations.filter((a) => a.saleId === sid).reduce((acc, a) => acc + Math.round(a.amount * 100), 0);
    return part > 0 ? part / 100 : p.amount;
  }

  pay(s: SaleDetail): void {
    this.dialog.open(PaymentDialog, {
      width: '480px', maxWidth: '95vw',
      data: { customerId: s.summary.customerId!, customerName: s.summary.customerName ?? '', saleId: s.summary.id,
              saleNumber: s.summary.number, outstanding: s.summary.remaining },
    }).afterClosed().subscribe((r) => r && this.load(s.summary.id));
  }

  cancel(s: SaleDetail): void {
    const hasPayments = this.payments().some((p) => p.status === 'CONFIRMED');
    confirmAction(this.dialog, {
      title: `Cancelar venda nº ${s.summary.number}`,
      message: hasPayments
        ? 'Esta venda possui pagamentos válidos. Estorne-os primeiro (informando, por exemplo, que o valor foi devolvido ao cliente); depois cancele a venda.'
        : 'O estoque dos itens será devolvido e a venda deixará de compor o saldo do cliente e o faturamento. A operação fica registrada na auditoria.',
      reasonLabel: hasPayments ? undefined : 'Motivo do cancelamento',
      confirmLabel: hasPayments ? 'Entendi' : 'Cancelar venda',
      danger: !hasPayments,
    }).subscribe((reason) => {
      if (typeof reason === 'string') {
        this.api.cancelSale(s.summary.id, reason).subscribe((d) => {
          this.sale.set(d);
          this.notify.success('Venda cancelada.');
        });
      }
    });
  }

  reverse(p: Payment): void {
    confirmAction(this.dialog, {
      title: 'Estornar pagamento',
      message: 'O pagamento continua no histórico como estornado e o valor volta para o saldo devedor.',
      reasonLabel: 'Motivo do estorno', confirmLabel: 'Estornar', danger: true,
    }).subscribe((reason) => typeof reason === 'string' && this.api.reversePayment(p.id, reason).subscribe(() => {
      this.notify.success('Pagamento estornado.');
      this.load(Number(this.id()));
    }));
  }

  print(): void {
    window.print();
  }
}
