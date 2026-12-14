import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Dashboard } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { StatusChip } from '../../shared/status-chip';
import { PeriodKey, periodRange } from '../../shared/util';
import { DailyChart } from './daily-chart';

@Component({
  selector: 'app-dashboard',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RouterLink, MatButtonToggleModule, MatFormFieldModule,
    MatInputModule, MatButtonModule, MatIconModule, MatProgressBarModule, MatTooltipModule, StatusChip, EmptyState,
    DailyChart],
  template: `
    <div class="page-header">
      <h1>Dashboard</h1>
      <div class="actions">
        <mat-button-toggle-group [value]="period()" (change)="setPeriod($event.value)">
          <mat-button-toggle value="hoje">Hoje</mat-button-toggle>
          <mat-button-toggle value="7dias">7 dias</mat-button-toggle>
          <mat-button-toggle value="mes">Mês atual</mat-button-toggle>
          <mat-button-toggle value="personalizado">Período</mat-button-toggle>
        </mat-button-toggle-group>
      </div>
    </div>
    @if (period() === 'personalizado') {
      <form class="filters" [formGroup]="custom" (ngSubmit)="load()">
        <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
        <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
        <button mat-stroked-button type="submit">Aplicar</button>
      </form>
    }
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    @if (data(); as d) {
      <div class="section-label">No período ({{ d.from | date: 'dd/MM' }} a {{ d.to | date: 'dd/MM/yyyy' }})</div>
      <div class="kpis">
        <div class="kpi" matTooltip="Soma das vendas confirmadas no período, pagas ou não. Não é lucro.">
          <div class="label"><mat-icon>sell</mat-icon> Faturamento (vendas)</div>
          <div class="value">{{ d.revenue | currency }}</div>
          <div class="note">{{ d.salesCount }} venda(s) · ticket médio {{ d.averageTicket | currency }}</div>
        </div>
        <div class="kpi ok" matTooltip="Dinheiro efetivamente recebido no período (pagamentos não estornados).">
          <div class="label"><mat-icon>savings</mat-icon> Recebido</div>
          <div class="value">{{ d.received | currency }}</div>
          <div class="note">Entradas efetivas de caixa</div>
        </div>
      </div>
      <div class="section-label">Situação atual</div>
      <div class="kpis">
        <a class="kpi link" routerLink="/contas-receber" matTooltip="Tudo o que os clientes ainda devem, hoje.">
          <div class="label"><mat-icon>request_quote</mat-icon> Total a receber</div>
          <div class="value">{{ d.totalReceivable | currency }}</div>
          <div class="note">{{ d.debtorsCount }} cliente(s) com saldo devedor</div>
        </a>
        <a class="kpi link" [class.danger]="d.overdueInstallments > 0" routerLink="/contas-receber">
          <div class="label"><mat-icon>event_busy</mat-icon> Parcelas vencidas</div>
          <div class="value">{{ d.overdueInstallments }}</div>
          <div class="note">{{ d.overdueAmount | currency }} em atraso</div>
        </a>
        <a class="kpi link" [class.warn]="d.lowStockProducts > 0" routerLink="/produtos" [queryParams]="{}">
          <div class="label"><mat-icon>trending_down</mat-icon> Estoque baixo</div>
          <div class="value">{{ d.lowStockProducts }}</div>
          <div class="note">produto(s) no mínimo ou abaixo</div>
        </a>
        <a class="kpi link" [class.danger]="d.outOfStockProducts > 0" routerLink="/produtos">
          <div class="label"><mat-icon>remove_shopping_cart</mat-icon> Sem estoque</div>
          <div class="value">{{ d.outOfStockProducts }}</div>
          <div class="note">produto(s) ativos zerados</div>
        </a>
      </div>

      <div class="grid">
        @if (d.daily.length > 1) {
          <div class="panel">
            <h2>Faturamento x recebimentos por dia</h2>
            <app-daily-chart [data]="d.daily" />
          </div>
        }
        <div class="panel">
          <h2>Últimas vendas</h2>
          @for (s of d.latestSales; track s.id) {
            <div class="sale" (click)="router.navigate(['/vendas', s.id])">
              <div><strong>nº {{ s.number }}</strong> · {{ s.customerName ?? 'Consumidor' }}
                <div class="muted small">{{ s.date | date: 'dd/MM HH:mm' }} · {{ s.userName }}</div></div>
              <span class="spacer"></span>
              <div class="right"><div>{{ s.total | currency }}</div><app-status [value]="s.financialStatus" /></div>
            </div>
          } @empty { <app-empty icon="receipt_long" title="Nenhuma venda registrada ainda" /> }
        </div>
      </div>
    }
  `,
  styles: `
    .section-label { font-size: 13px; color: var(--muted); margin: 4px 0 8px; }
    .kpi mat-icon { font-size: 18px; width: 18px; height: 18px; }
    a.kpi.link { text-decoration: none; color: inherit; }
    a.kpi.link:hover { border-color: #b9c4d6; }
    .grid { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; }
    @media (max-width: 1099px) { .grid { grid-template-columns: 1fr; } }
    .sale { display: flex; align-items: center; padding: 8px 4px; border-top: 1px solid var(--border); cursor: pointer; }
    .sale:hover { background: #f7f9fc; }
    .right { text-align: right; }
    .small { font-size: 12px; }
  `,
})
export class DashboardPage {
  router = inject(Router);
  private api = inject(Api);
  period = signal<PeriodKey>('mes');
  data = signal<Dashboard | null>(null);
  loading = signal(false);
  custom = inject(FormBuilder).nonNullable.group({ from: periodRange('mes').from, to: periodRange('mes').to });

  constructor() {
    this.load();
  }

  setPeriod(p: PeriodKey): void {
    this.period.set(p);
    if (p !== 'personalizado') {
      this.load();
    }
  }

  load(): void {
    const r = this.period() === 'personalizado' ? this.custom.getRawValue() : periodRange(this.period());
    this.loading.set(true);
    this.api.dashboard(r.from, r.to).subscribe({
      next: (d) => { this.data.set(d); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }
}
