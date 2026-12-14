import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';

import { Api } from '../../core/api';
import { Category, EXPENSE_METHOD_LABELS, Expense, Page } from '../../core/models';
import { confirmAction } from '../../shared/confirm-dialog';
import { EmptyState } from '../../shared/empty-state';
import { Notify } from '../../shared/notify';
import { StatusChip } from '../../shared/status-chip';
import { ExpenseFormDialog } from './expense-form';
import { PayExpenseDialog } from './pay-expense';

@Component({
  selector: 'app-expenses',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, MatTableModule, MatPaginatorModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, MatButtonModule, MatIconModule, MatMenuModule, MatProgressBarModule,
    EmptyState, StatusChip],
  template: `
    <div class="page-header">
      <h1>Contas a pagar</h1>
      <div class="actions"><button mat-flat-button (click)="edit(null)"><mat-icon>add</mat-icon> Nova despesa</button></div>
    </div>
    <form class="filters" [formGroup]="filters" (ngSubmit)="search()">
      <mat-form-field class="grow"><mat-label>Descrição</mat-label><input matInput formControlName="q" /></mat-form-field>
      <mat-form-field><mat-label>Situação</mat-label>
        <mat-select formControlName="status">
          <mat-option [value]="null">Todas</mat-option><mat-option value="PENDENTE">Pendentes</mat-option>
          <mat-option value="PAGA">Pagas</mat-option><mat-option value="CANCELADA">Canceladas</mat-option>
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>Categoria</mat-label>
        <mat-select formControlName="categoryId"><mat-option [value]="null">Todas</mat-option>
          @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>Filtrar data por</mat-label>
        <mat-select formControlName="dateField">
          <mat-option value="DUE">Vencimento</mat-option><mat-option value="COMPETENCE">Competência</mat-option>
          <mat-option value="PAID">Pagamento</mat-option>
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>De</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
      <mat-form-field><mat-label>Até</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
      <button mat-stroked-button type="submit"><mat-icon>search</mat-icon> Filtrar</button>
    </form>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    <div class="table-wrap">
      <table mat-table [dataSource]="page()?.content ?? []">
        <ng-container matColumnDef="description"><th mat-header-cell *matHeaderCellDef>Descrição</th>
          <td mat-cell *matCellDef="let e">{{ e.description }}<div class="muted small">{{ e.categoryName }}</div></td></ng-container>
        <ng-container matColumnDef="competence"><th mat-header-cell *matHeaderCellDef>Competência</th>
          <td mat-cell *matCellDef="let e">{{ e.competenceDate | date: 'dd/MM/yyyy' }}</td></ng-container>
        <ng-container matColumnDef="due"><th mat-header-cell *matHeaderCellDef>Vencimento</th>
          <td mat-cell *matCellDef="let e" [class.danger-text]="e.overdue">{{ e.dueDate | date: 'dd/MM/yyyy' }}</td></ng-container>
        <ng-container matColumnDef="paid"><th mat-header-cell *matHeaderCellDef>Pagamento</th>
          <td mat-cell *matCellDef="let e">{{ (e.paidDate | date: 'dd/MM/yyyy') ?? '—' }}
            @if (e.paymentMethod) { <div class="muted small">{{ labels[e.paymentMethod] }}</div> }</td></ng-container>
        <ng-container matColumnDef="amount"><th mat-header-cell *matHeaderCellDef class="num">Valor</th>
          <td mat-cell *matCellDef="let e" class="num">{{ e.amount | currency }}</td></ng-container>
        <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Situação</th>
          <td mat-cell *matCellDef="let e">
            @if (e.overdue) { <app-status value="VENCIDA" /> } @else { <app-status [value]="e.status" /> }</td></ng-container>
        <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
          <td mat-cell *matCellDef="let e" class="num">
            @if (e.status === 'PENDENTE') {
              <button mat-icon-button [matMenuTriggerFor]="menu" aria-label="Ações"><mat-icon>more_vert</mat-icon></button>
              <mat-menu #menu="matMenu">
                <button mat-menu-item (click)="pay(e)"><mat-icon>check</mat-icon>Registrar pagamento</button>
                <button mat-menu-item (click)="edit(e)"><mat-icon>edit</mat-icon>Editar</button>
                <button mat-menu-item (click)="cancel(e)"><mat-icon>block</mat-icon>Cancelar</button>
              </mat-menu>
            } @else if (e.status === 'PAGA') {
              <button mat-button (click)="cancel(e)">Cancelar</button>
            }
          </td></ng-container>
        <tr mat-header-row *matHeaderRowDef="cols"></tr>
        <tr mat-row *matRowDef="let r; columns: cols"></tr>
      </table>
      @if (!loading() && page()?.content?.length === 0) { <app-empty icon="payments" title="Nenhuma despesa encontrada" /> }
      <mat-paginator [length]="page()?.totalElements ?? 0" [pageSize]="20" [pageIndex]="pageIndex" (page)="onPage($event)" />
    </div>
  `,
  styles: `.small { font-size: 12px; }`,
})
export class ExpensesPage {
  private api = inject(Api);
  private dialog = inject(MatDialog);
  private notify = inject(Notify);
  labels: Record<string, string> = EXPENSE_METHOD_LABELS;
  cols = ['description', 'competence', 'due', 'paid', 'amount', 'status', 'actions'];
  categories = signal<Category[]>([]);
  page = signal<Page<Expense> | null>(null);
  loading = signal(false);
  pageIndex = 0;
  filters = inject(FormBuilder).group({
    q: [''], status: ['PENDENTE' as string | null], categoryId: [null as number | null],
    dateField: ['DUE'], from: [''], to: [''],
  });

  constructor() {
    this.api.expenseCategories().subscribe((c) => this.categories.set(c));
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
    this.api.expenses({ ...this.filters.getRawValue(), page: this.pageIndex, size: 20 }).subscribe({
      next: (p) => { this.page.set(p); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  edit(e: Expense | null): void {
    this.dialog.open(ExpenseFormDialog, { data: { expense: e, categories: this.categories() }, width: '640px', maxWidth: '95vw' })
      .afterClosed().subscribe((r) => r && this.load());
  }

  pay(e: Expense): void {
    this.dialog.open(PayExpenseDialog, { data: e, width: '420px', maxWidth: '95vw' }).afterClosed()
      .subscribe((r) => r && this.load());
  }

  cancel(e: Expense): void {
    confirmAction(this.dialog, {
      title: 'Cancelar despesa', message: 'A despesa permanece registrada como cancelada, para auditoria.',
      reasonLabel: 'Motivo', confirmLabel: 'Cancelar despesa', danger: true,
    }).subscribe((reason) => typeof reason === 'string' && this.api.cancelExpense(e.id, reason).subscribe(() => {
      this.notify.success('Despesa cancelada.');
      this.load();
    }));
  }
}
