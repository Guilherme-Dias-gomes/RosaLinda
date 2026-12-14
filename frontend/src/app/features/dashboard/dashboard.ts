import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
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
      <div>
        <h1>{{ greeting() }}, {{ firstName() }}</h1>
        <p class="subtitle">{{ today | date: "EEEE, d 'de' MMMM" }} · veja como a loja está indo</p>
      </div>
      <div class="actions">
        <a mat-flat-button routerLink="/vendas/nova"><mat-icon>add_shopping_cart</mat-icon> Nova venda</a>
        <a mat-stroked-button routerLink="/contas-receber"><mat-icon>payments</mat-icon> Receber pagamento</a>
        <a mat-stroked-button routerLink="/clientes"><mat-icon>groups</mat-icon> Clientes</a>
      </div>
    </div>

    <div class="period">
      <mat-button-toggle-group [value]="period()" (change)="setPeriod($event.value)" aria-label="Período">
        <mat-button-toggle value="hoje">Hoje</mat-button-toggle>
        <mat-button-toggle value="7dias">7 dias</mat-button-toggle>
        <mat-button-toggle value="mes">Mês atual</mat-button-toggle>
        <mat-button-toggle value="personalizado">Período</mat-button-toggle>
      </mat-button-toggle-group>
      @if (period() === 'personalizado') {
        <form class="custom" [formGroup]="custom" (ngSubmit)="load()">
          <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
          <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
          <button mat-stroked-button type="submit">Aplicar</button>
        </form>
      }
    </div>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    @if (data(); as d) {
      <div class="section-label">Resultados de {{ d.from | date: 'dd/MM' }} a {{ d.to | date: 'dd/MM/yyyy' }}</div>
      <div class="kpis">
        <div class="kpi hero-kpi" matTooltip="Soma das vendas confirmadas no período, pagas ou não. Não é lucro.">
          <div class="ico"><mat-icon>shopping_bag</mat-icon></div>
          <div class="body"><div class="label">Faturamento (vendas)</div>
            <div class="value">{{ d.revenue | currency }}</div>
            <div class="note">{{ d.salesCount }} venda(s) · ticket médio {{ d.averageTicket | currency }}</div></div>
        </div>
        <div class="kpi ok" matTooltip="Dinheiro efetivamente recebido no período (pagamentos não estornados).">
          <div class="ico"><mat-icon>savings</mat-icon></div>
          <div class="body"><div class="label">Recebido</div>
            <div class="value">{{ d.received | currency }}</div>
            <div class="note">Entradas efetivas de caixa</div></div>
        </div>
      </div>
      <div class="section-label">Situação de hoje</div>
      <div class="kpis">
        <a class="kpi" routerLink="/contas-receber" matTooltip="Tudo o que os clientes ainda devem, hoje.">
          <div class="ico"><mat-icon>request_quote</mat-icon></div>
          <div class="body"><div class="label">Total a receber</div>
            <div class="value">{{ d.totalReceivable | currency }}</div>
            <div class="note">{{ d.debtorsCount }} cliente(s) devendo</div></div>
        </a>
        <a class="kpi" [class.danger]="d.overdueInstallments > 0" [class.ok]="d.overdueInstallments === 0" routerLink="/contas-receber">
          <div class="ico"><mat-icon>{{ d.overdueInstallments > 0 ? 'event_busy' : 'event_available' }}</mat-icon></div>
          <div class="body"><div class="label">Parcelas vencidas</div>
            <div class="value">{{ d.overdueInstallments }}</div>
            <div class="note">{{ d.overdueAmount | currency }} em atraso</div></div>
        </a>
        <a class="kpi" [class.warn]="d.lowStockProducts > 0" routerLink="/produtos">
          <div class="ico"><mat-icon>trending_down</mat-icon></div>
          <div class="body"><div class="label">Estoque baixo</div>
            <div class="value">{{ d.lowStockProducts }}</div>
            <div class="note">produto(s) no mínimo ou abaixo</div></div>
        </a>
        <a class="kpi" [class.danger]="d.outOfStockProducts > 0" routerLink="/produtos">
          <div class="ico"><mat-icon>remove_shopping_cart</mat-icon></div>
          <div class="body"><div class="label">Sem estoque</div>
            <div class="value">{{ d.outOfStockProducts }}</div>
            <div class="note">produto(s) ativos zerados</div></div>
        </a>
      </div>

      <div class="grid">
        @if (d.daily.length > 1) {
          <div class="panel">
            <h2>Vendas x recebimentos por dia</h2>
            <app-daily-chart [data]="d.daily" />
          </div>
        }
        <div class="panel">
          <div class="panel-head"><h2>Últimas vendas</h2><a routerLink="/vendas" class="see-all">Ver todas</a></div>
          @for (s of d.latestSales; track s.id) {
            <a class="sale" [routerLink]="['/vendas', s.id]">
              <span class="sale-ico" aria-hidden="true"><mat-icon>receipt_long</mat-icon></span>
              <div class="sale-main"><strong>{{ s.customerName ?? 'Consumidor final' }}</strong>
                <div class="muted small">nº {{ s.number }} · {{ s.date | date: 'dd/MM HH:mm' }} · {{ s.userName }}</div></div>
              <div class="right"><div class="amount">{{ s.total | currency }}</div><app-status [value]="s.financialStatus" /></div>
            </a>
          } @empty {
            <app-empty icon="receipt_long" title="Nenhuma venda registrada ainda" hint="Que tal começar pela primeira?">
              <a mat-flat-button routerLink="/vendas/nova"><mat-icon>add_shopping_cart</mat-icon> Nova venda</a>
            </app-empty>
          }
        </div>
      </div>
    }
  `,
  styles: `
    .period { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin-bottom: 18px; }
    .custom { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
    .custom mat-form-field { width: 170px; }
    mat-button-toggle-group { max-width: 100%; overflow-x: auto; border-radius: 999px; border-color: var(--border); background: var(--surface);
      --mat-button-toggle-selected-state-background-color: var(--blush);
      --mat-button-toggle-selected-state-text-color: var(--brand-dark); }
    @media (max-width: 600px) { mat-button-toggle-group { --mat-button-toggle-label-text-size: 13px; }
      ::ng-deep .period .mat-button-toggle-label-content { padding: 0 10px !important; } }
    .section-label { font-size: 11.5px; font-weight: 600; letter-spacing: 1.2px; text-transform: uppercase; color: var(--beaver); margin: 4px 0 10px; }
    .hero-kpi { background: linear-gradient(135deg, var(--brand) 0%, #8e4f34 100%); border-color: transparent; }
    .hero-kpi .ico { background: rgba(255,255,255,.16); color: #fff; }
    .hero-kpi .label, .hero-kpi .note { color: rgba(255,255,255,.82); }
    .hero-kpi .value { color: #fff; font-size: 28px; }
    .grid { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; align-items: start; }
    @media (max-width: 1099px) { .grid { grid-template-columns: 1fr; } }
    .panel-head { display: flex; align-items: baseline; justify-content: space-between; }
    .see-all { color: var(--rose-deep); font-weight: 600; font-size: 13px; text-decoration: none; }
    .see-all:hover { text-decoration: underline; }
    .sale { display: flex; align-items: center; gap: 12px; padding: 10px 8px; margin: 0 -8px; border-radius: 12px;
            color: inherit; text-decoration: none; transition: background .15s; }
    .sale + .sale { border-top: 1px solid var(--border); }
    .sale:hover { background: var(--tint); }
    .sale-ico { flex: none; display: grid; place-items: center; width: 38px; height: 38px; border-radius: 12px; background: var(--blush); color: var(--brand); }
    .sale-ico mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .sale-main { flex: 1; min-width: 0; }
    .sale-main strong { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .right { text-align: right; display: flex; flex-direction: column; align-items: flex-end; gap: 4px; }
    .amount { font-weight: 600; }
    .small { font-size: 12px; }
  `,
})
export class DashboardPage {
  private auth = inject(Auth);
  today = new Date();
  firstName = computed(() => (this.auth.user()?.name ?? '').split(' ')[0]);
  greeting = computed(() => {
    const h = this.today.getHours();
    return h < 12 ? 'Bom dia' : h < 18 ? 'Boa tarde' : 'Boa noite';
  });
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
