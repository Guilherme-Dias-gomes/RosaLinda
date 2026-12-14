import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router } from '@angular/router';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { Api } from '../../core/api';
import { CustomerListItem, Page } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { StatusChip } from '../../shared/status-chip';
import { CustomerFormDialog } from './customer-form';

@Component({
  selector: 'app-customer-list',
  imports: [CurrencyPipe, ReactiveFormsModule, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatInputModule,
    MatIconModule, MatButtonModule, MatSelectModule, MatProgressBarModule, MatTooltipModule, EmptyState, StatusChip],
  template: `
    <div class="page-header">
      <h1>Clientes</h1>
      <div class="actions"><button mat-flat-button (click)="create()"><mat-icon>person_add</mat-icon> Novo cliente</button></div>
    </div>
    <div class="filters">
      <mat-form-field class="grow">
        <mat-label>Buscar por nome, telefone, e-mail ou CPF</mat-label>
        <mat-icon matPrefix>search</mat-icon>
        <input matInput [formControl]="q" autocomplete="off" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Situação</mat-label>
        <mat-select [formControl]="active">
          <mat-option [value]="true">Ativos</mat-option>
          <mat-option [value]="false">Inativos</mat-option>
          <mat-option [value]="null">Todos</mat-option>
        </mat-select>
      </mat-form-field>
    </div>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    <div class="table-wrap">
      <table mat-table [dataSource]="page()?.content ?? []">
        <ng-container matColumnDef="name">
          <th mat-header-cell *matHeaderCellDef>Nome</th>
          <td mat-cell *matCellDef="let c">{{ c.name }} @if (!c.active) { <app-status value="INATIVO" /> }</td>
        </ng-container>
        <ng-container matColumnDef="phone">
          <th mat-header-cell *matHeaderCellDef>Telefone</th>
          <td mat-cell *matCellDef="let c">{{ c.phone ?? '—' }}</td>
        </ng-container>
        <ng-container matColumnDef="balance">
          <th mat-header-cell *matHeaderCellDef class="num">Saldo devedor</th>
          <td mat-cell *matCellDef="let c" class="num">
            @if (c.balance > 0) {
              <span class="danger-text">{{ c.balance | currency }}</span>
              @if (c.overdueAmount > 0) {
                <div class="muted small" matTooltip="Parte do saldo com vencimento já passado">vencido {{ c.overdueAmount | currency }}</div>
              }
            } @else { <span class="muted">Sem débitos</span> }
          </td>
        </ng-container>
        <ng-container matColumnDef="actions">
          <th mat-header-cell *matHeaderCellDef></th>
          <td mat-cell *matCellDef="let c" class="num">
            <button mat-stroked-button (click)="open(c); $event.stopPropagation()">
              <mat-icon>account_balance_wallet</mat-icon> Consultar saldo
            </button>
          </td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="cols"></tr>
        <tr mat-row *matRowDef="let row; columns: cols" class="clickable" (click)="open(row)"></tr>
      </table>
      @if (!loading() && page()?.content?.length === 0) {
        <app-empty icon="person_search" title="Nenhum cliente encontrado"
                   hint="Confira a busca ou cadastre um novo cliente.">
          <button mat-stroked-button (click)="create()">Cadastrar cliente</button>
        </app-empty>
      }
      <mat-paginator [length]="page()?.totalElements ?? 0" [pageSize]="size" [pageIndex]="pageIndex"
                     [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
    </div>
  `,
  styles: `.small { font-size: 12px; }
    @media (max-width: 600px) { .mat-column-actions, .mat-column-phone { display: none; } }`,
})
export class CustomerListPage {
  private api = inject(Api);
  private dialog = inject(MatDialog);
  private router = inject(Router);
  cols = ['name', 'phone', 'balance', 'actions'];
  q = new FormControl('', { nonNullable: true });
  active = new FormControl<boolean | null>(true);
  page = signal<Page<CustomerListItem> | null>(null);
  loading = signal(false);
  pageIndex = 0;
  size = 20;

  constructor() {
    this.q.valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => { this.pageIndex = 0; this.load(); });
    this.active.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => { this.pageIndex = 0; this.load(); });
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.customers({ q: this.q.value, active: this.active.value, page: this.pageIndex, size: this.size })
      .subscribe({ next: (p) => { this.page.set(p); this.loading.set(false); }, error: () => this.loading.set(false) });
  }

  onPage(e: PageEvent): void {
    this.pageIndex = e.pageIndex;
    this.size = e.pageSize;
    this.load();
  }

  open(c: CustomerListItem): void {
    this.router.navigate(['/clientes', c.id]);
  }

  create(): void {
    this.dialog.open(CustomerFormDialog, { data: null, width: '640px', maxWidth: '95vw' }).afterClosed()
      .subscribe((c) => c && this.router.navigate(['/clientes', c.id]));
  }
}
