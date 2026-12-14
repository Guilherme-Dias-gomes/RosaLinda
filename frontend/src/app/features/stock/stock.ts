import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { MOVEMENT_LABELS, MovementType, Page, StockMovement } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';

@Component({
  selector: 'app-stock',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, MatTableModule, MatPaginatorModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, MatButtonModule, MatIconModule, MatProgressBarModule, EmptyState],
  template: `
    <div class="page-header">
      <h1>Estoque — movimentações</h1>
      <div class="actions">
        <a mat-stroked-button routerLink="/produtos"><mat-icon>inventory_2</mat-icon> Consultar estoque atual</a>
      </div>
    </div>
    <p class="muted">Toda alteração de estoque gera uma movimentação: entradas, vendas, cancelamentos e ajustes
      (com justificativa). Para registrar entrada ou ajuste, use o botão “Estoque” na lista de produtos.</p>
    <form class="filters" [formGroup]="filters" (ngSubmit)="search()">
      <mat-form-field><mat-label>Tipo</mat-label>
        <mat-select formControlName="type">
          <mat-option [value]="null">Todos</mat-option>
          @for (t of types; track t) { <mat-option [value]="t">{{ labels[t] }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
      <button mat-stroked-button type="submit"><mat-icon>search</mat-icon> Filtrar</button>
    </form>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    <div class="table-wrap">
      <table mat-table [dataSource]="page()?.content ?? []">
        <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Data</th>
          <td mat-cell *matCellDef="let m">{{ m.createdAt | date: 'dd/MM/yyyy HH:mm' }}</td></ng-container>
        <ng-container matColumnDef="product"><th mat-header-cell *matHeaderCellDef>Produto</th>
          <td mat-cell *matCellDef="let m">{{ m.productName }} <span class="muted small">{{ m.productSku }}</span></td></ng-container>
        <ng-container matColumnDef="type"><th mat-header-cell *matHeaderCellDef>Tipo</th>
          <td mat-cell *matCellDef="let m">{{ labels[m.type] }}
            @if (m.saleId) { <a [routerLink]="['/vendas', m.saleId]" class="small">ver venda</a> }</td></ng-container>
        <ng-container matColumnDef="qty"><th mat-header-cell *matHeaderCellDef class="num">Qtd.</th>
          <td mat-cell *matCellDef="let m" class="num" [class.ok-text]="m.quantity > 0" [class.danger-text]="m.quantity < 0">
            {{ m.quantity > 0 ? '+' : '' }}{{ m.quantity }}</td></ng-container>
        <ng-container matColumnDef="balance"><th mat-header-cell *matHeaderCellDef class="num">Saldo após</th>
          <td mat-cell *matCellDef="let m" class="num">{{ m.balanceAfter }}</td></ng-container>
        <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Motivo</th>
          <td mat-cell *matCellDef="let m">{{ m.reason ?? '—' }}</td></ng-container>
        <ng-container matColumnDef="user"><th mat-header-cell *matHeaderCellDef>Usuário</th>
          <td mat-cell *matCellDef="let m">{{ m.userName }}</td></ng-container>
        <tr mat-header-row *matHeaderRowDef="cols"></tr>
        <tr mat-row *matRowDef="let r; columns: cols"></tr>
      </table>
      @if (!loading() && page()?.content?.length === 0) { <app-empty icon="swap_vert" title="Nenhuma movimentação no período" /> }
      <mat-paginator [length]="page()?.totalElements ?? 0" [pageSize]="20" [pageIndex]="pageIndex" (page)="onPage($event)" />
    </div>
  `,
  styles: `.small { font-size: 12px; }`,
})
export class StockPage {
  private api = inject(Api);
  labels: Record<string, string> = MOVEMENT_LABELS;
  types = Object.keys(MOVEMENT_LABELS) as MovementType[];
  cols = ['date', 'product', 'type', 'qty', 'balance', 'reason', 'user'];
  filters = inject(FormBuilder).group({ type: [null as string | null], from: [''], to: [''] });
  page = signal<Page<StockMovement> | null>(null);
  loading = signal(false);
  pageIndex = 0;

  constructor() {
    this.load();
  }

  search(): void {
    this.pageIndex = 0;
    this.load();
  }

  onPage(e: PageEvent): void {
    this.pageIndex = e.pageIndex;
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.movements({ ...this.filters.getRawValue(), page: this.pageIndex, size: 20 }).subscribe({
      next: (p) => { this.page.set(p); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }
}
