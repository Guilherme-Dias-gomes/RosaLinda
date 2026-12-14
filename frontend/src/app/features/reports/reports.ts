import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';

import { Api } from '../../core/api';
import { ReportInfo, ReportTable } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { downloadBlob, periodRange } from '../../shared/util';

@Component({
  selector: 'app-reports',
  imports: [CurrencyPipe, DatePipe, DecimalPipe, ReactiveFormsModule, MatFormFieldModule, MatInputModule,
    MatSelectModule, MatButtonModule, MatIconModule, MatProgressBarModule, MatPaginatorModule, EmptyState],
  template: `
    <div class="page-header"><h1>Relatórios</h1></div>
    <div class="panel defs">
      <strong>Como ler:</strong>&nbsp;<b>Faturamento</b> = vendas confirmadas (pagas ou não) ·
      <b>Recebimentos</b> = dinheiro efetivamente recebido · <b>Contas a receber</b> = valores ainda devidos ·
      <b>Despesas</b> = obrigações da loja · <b>Fluxo de caixa</b> = entradas e saídas ocorridas.
      Faturamento não é lucro; o lucro bruto usa o custo registrado no momento da venda.
    </div>
    <form class="filters" [formGroup]="form" (ngSubmit)="run()">
      <mat-form-field class="grow"><mat-label>Relatório</mat-label>
        <mat-select formControlName="type">
          @for (r of reports(); track r.type) { <mat-option [value]="r.type">{{ r.title }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
      <button mat-flat-button type="submit"><mat-icon>play_arrow</mat-icon> Gerar</button>
      <button mat-stroked-button type="button" (click)="csv()" [disabled]="!form.value.type"><mat-icon>download</mat-icon> CSV</button>
    </form>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    @if (table(); as t) {
      <div class="panel">
        <h2>{{ t.title }}</h2>
        <p class="muted">{{ t.description }}</p>
        @if (t.truncated) { <p class="danger-text">Resultado limitado a 5.000 linhas. Reduza o período ou exporte em partes.</p> }
        @if (t.rows.length) {
          <div class="scroll">
            <table class="rep">
              <tr>@for (c of t.columns; track c.key) { <th [class.num]="c.kind === 'money' || c.kind === 'int'">{{ c.label }}</th> }</tr>
              @for (row of pageRows(); track $index) {
                <tr>@for (c of t.columns; track c.key; let i = $index) {
                  <td [class.num]="c.kind === 'money' || c.kind === 'int'">
                    @switch (c.kind) {
                      @case ('money') { {{ $any(row[i]) | currency }} }
                      @case ('int') { {{ $any(row[i]) | number }} }
                      @case ('date') { {{ $any(row[i]) | date: 'dd/MM/yyyy' }} }
                      @case ('datetime') { {{ $any(row[i]) | date: 'dd/MM/yyyy HH:mm' }} }
                      @default { {{ row[i] ?? '—' }} }
                    }
                  </td>
                }</tr>
              }
              @if (hasTotals()) {
                <tr class="total">@for (c of t.columns; track c.key; let first = $first) {
                  <td [class.num]="c.kind === 'money' || c.kind === 'int'">
                    @if (first) { Total }
                    @if (t.totals[c.key] !== undefined) {
                      @if (c.kind === 'money') { {{ t.totals[c.key] | currency }} } @else { {{ t.totals[c.key] | number }} }
                    }
                  </td>
                }</tr>
              }
            </table>
          </div>
          <mat-paginator [length]="t.rows.length" [pageSize]="pageSize" [pageIndex]="pageIndex()" [pageSizeOptions]="[50, 100, 500]"
                         (page)="onPage($event)" />
        } @else {
          <app-empty icon="query_stats" title="Sem dados para os filtros escolhidos" />
        }
      </div>
    }
  `,
  styles: `
    .defs { font-size: 13px; background: var(--info-bg); border-color: #efd3df; }
    .scroll { overflow-x: auto; }
    table.rep { width: 100%; border-collapse: collapse; font-size: 13px; }
    table.rep th { text-align: left; color: var(--muted); font-weight: 500; padding: 6px; border-bottom: 1px solid var(--border); white-space: nowrap; }
    table.rep td { padding: 6px; border-bottom: 1px solid var(--border); }
    tr.total td { font-weight: 600; border-top: 2px solid var(--border); }
  `,
})
export class ReportsPage {
  private api = inject(Api);
  reports = signal<ReportInfo[]>([]);
  table = signal<ReportTable | null>(null);
  loading = signal(false);
  pageIndex = signal(0);
  pageSize = 50;
  form = inject(FormBuilder).nonNullable.group({ type: 'vendas', from: periodRange('mes').from, to: periodRange('mes').to });
  pageRows = computed(() => (this.table()?.rows ?? []).slice(this.pageIndex() * this.pageSize, (this.pageIndex() + 1) * this.pageSize));
  hasTotals = computed(() => Object.keys(this.table()?.totals ?? {}).length > 0);

  constructor() {
    this.api.reports().subscribe((r) => this.reports.set(r));
  }

  run(): void {
    const v = this.form.getRawValue();
    this.loading.set(true);
    this.api.report(v.type, v.from, v.to).subscribe({
      next: (t) => { this.table.set(t); this.pageIndex.set(0); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  onPage(e: PageEvent): void {
    this.pageSize = e.pageSize;
    this.pageIndex.set(e.pageIndex);
  }

  csv(): void {
    const v = this.form.getRawValue();
    this.api.reportCsv(v.type, v.from, v.to).subscribe((blob) => downloadBlob(blob, `${v.type}-${v.from}-a-${v.to}.csv`));
  }
}
