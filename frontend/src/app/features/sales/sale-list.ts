import { CurrencyPipe, DatePipe } from '@angular/common';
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
import { Router, RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Page, SaleSummary } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { StatusChip } from '../../shared/status-chip';

@Component({
  selector: 'app-sale-list',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RouterLink, MatTableModule, MatPaginatorModule,
    MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule, MatProgressBarModule,
    EmptyState, StatusChip],
  template: `
    <div class="page-header">
      <h1>Vendas</h1>
      <div class="actions"><a mat-flat-button routerLink="/vendas/nova"><mat-icon>point_of_sale</mat-icon> Nova venda</a></div>
    </div>
    <form class="filters" [formGroup]="filters" (ngSubmit)="search()">
      <mat-form-field><mat-label>Nº da venda</mat-label><input matInput type="number" formControlName="number" /></mat-form-field>
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
      <mat-form-field><mat-label>Status</mat-label>
        <mat-select formControlName="status">
          <mat-option [value]="null">Todas</mat-option>
          <mat-option value="CONFIRMED">Confirmadas</mat-option>
          <mat-option value="CANCELLED">Canceladas</mat-option>
        </mat-select>
      </mat-form-field>
      <button mat-stroked-button type="submit"><mat-icon>search</mat-icon> Filtrar</button>
    </form>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    <div class="table-wrap">
      <table mat-table [dataSource]="page()?.content ?? []">
        <ng-container matColumnDef="number"><th mat-header-cell *matHeaderCellDef>Nº</th>
          <td mat-cell *matCellDef="let s">{{ s.number }}</td></ng-container>
        <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Data</th>
          <td mat-cell *matCellDef="let s">{{ s.date | date: 'dd/MM/yyyy HH:mm' }}</td></ng-container>
        <ng-container matColumnDef="customer"><th mat-header-cell *matHeaderCellDef>Cliente</th>
          <td mat-cell *matCellDef="let s">{{ s.customerName ?? 'Consumidor não identificado' }}</td></ng-container>
        <ng-container matColumnDef="user"><th mat-header-cell *matHeaderCellDef>Vendedor</th>
          <td mat-cell *matCellDef="let s">{{ s.userName }}</td></ng-container>
        <ng-container matColumnDef="total"><th mat-header-cell *matHeaderCellDef class="num">Total</th>
          <td mat-cell *matCellDef="let s" class="num">{{ s.total | currency }}</td></ng-container>
        <ng-container matColumnDef="remaining"><th mat-header-cell *matHeaderCellDef class="num">Em aberto</th>
          <td mat-cell *matCellDef="let s" class="num">{{ s.remaining | currency }}</td></ng-container>
        <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Situação</th>
          <td mat-cell *matCellDef="let s"><app-status [value]="s.financialStatus" /></td></ng-container>
        <tr mat-header-row *matHeaderRowDef="cols"></tr>
        <tr mat-row *matRowDef="let r; columns: cols" class="clickable" (click)="router.navigate(['/vendas', r.id])"></tr>
      </table>
      @if (!loading() && page()?.content?.length === 0) {
        <app-empty icon="receipt_long" title="Nenhuma venda encontrada" hint="Ajuste os filtros ou registre uma nova venda." />
      }
      <mat-paginator [length]="page()?.totalElements ?? 0" [pageSize]="20" [pageIndex]="pageIndex" (page)="onPage($event)" />
    </div>
  `,
})
export class SaleListPage {
  router = inject(Router);
  private api = inject(Api);
  cols = ['number', 'date', 'customer', 'user', 'total', 'remaining', 'status'];
  filters = inject(FormBuilder).group({ number: [null as number | null], from: [''], to: [''], status: [null as string | null] });
  page = signal<Page<SaleSummary> | null>(null);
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
    const f = this.filters.getRawValue();
    this.api.sales({ ...f, page: this.pageIndex, size: 20 }).subscribe({
      next: (p) => { this.page.set(p); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }
}
