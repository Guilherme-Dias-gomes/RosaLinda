import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Debtor, Installment, Page } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { StatusChip } from '../../shared/status-chip';
import { PaymentDialog } from './payment-dialog';

@Component({
  selector: 'app-receivables',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RouterLink, MatTableModule, MatPaginatorModule,
    MatFormFieldModule, MatInputModule, MatButtonModule, MatButtonToggleModule, MatIconModule, MatProgressBarModule,
    MatSlideToggleModule, EmptyState, StatusChip],
  template: `
    <div class="page-header">
      <h1>Contas a receber</h1>
      <mat-button-toggle-group [value]="view()" (change)="setView($event.value)">
        <mat-button-toggle value="devedores">Clientes devedores</mat-button-toggle>
        <mat-button-toggle value="parcelas">Parcelas em aberto</mat-button-toggle>
      </mat-button-toggle-group>
    </div>

    @if (view() === 'devedores') {
      @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
      <div class="table-wrap">
        <table mat-table [dataSource]="debtors()?.content ?? []">
          <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>Cliente</th>
            <td mat-cell *matCellDef="let d"><a [routerLink]="['/clientes', d.customerId]">{{ d.customerName }}</a>
              <div class="muted small">{{ d.phone }}</div></td></ng-container>
          <ng-container matColumnDef="oldest"><th mat-header-cell *matHeaderCellDef>Vencimento mais antigo</th>
            <td mat-cell *matCellDef="let d">{{ d.oldestDueDate | date: 'dd/MM/yyyy' }}</td></ng-container>
          <ng-container matColumnDef="overdue"><th mat-header-cell *matHeaderCellDef class="num">Vencido</th>
            <td mat-cell *matCellDef="let d" class="num" [class.danger-text]="d.overdueAmount > 0">{{ d.overdueAmount | currency }}</td></ng-container>
          <ng-container matColumnDef="balance"><th mat-header-cell *matHeaderCellDef class="num">Saldo devedor</th>
            <td mat-cell *matCellDef="let d" class="num"><strong>{{ d.balance | currency }}</strong></td></ng-container>
          <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let d" class="num"><button mat-stroked-button (click)="payDebtor(d)">Receber</button></td></ng-container>
          <tr mat-header-row *matHeaderRowDef="debtorCols"></tr>
          <tr mat-row *matRowDef="let r; columns: debtorCols"></tr>
        </table>
        @if (!loading() && debtors()?.content?.length === 0) {
          <app-empty icon="task_alt" title="Nenhum cliente com saldo devedor" />
        }
        <mat-paginator [length]="debtors()?.totalElements ?? 0" [pageSize]="20" (page)="loadDebtors($event)" />
      </div>
    } @else {
      <form class="filters" [formGroup]="filters" (ngSubmit)="loadInstallments()">
        <mat-slide-toggle formControlName="overdueOnly">Somente vencidas</mat-slide-toggle>
        <mat-form-field><mat-label>Vencimento de</mat-label><input matInput type="date" formControlName="dueFrom" /></mat-form-field>
        <mat-form-field><mat-label>até</mat-label><input matInput type="date" formControlName="dueTo" /></mat-form-field>
        <button mat-stroked-button type="submit"><mat-icon>search</mat-icon> Filtrar</button>
      </form>
      @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
      <div class="table-wrap">
        <table mat-table [dataSource]="installments()?.content ?? []">
          <ng-container matColumnDef="due"><th mat-header-cell *matHeaderCellDef>Vencimento</th>
            <td mat-cell *matCellDef="let i">{{ i.dueDate | date: 'dd/MM/yyyy' }}</td></ng-container>
          <ng-container matColumnDef="customer"><th mat-header-cell *matHeaderCellDef>Cliente</th>
            <td mat-cell *matCellDef="let i"><a [routerLink]="['/clientes', i.customerId]">{{ i.customerName }}</a></td></ng-container>
          <ng-container matColumnDef="sale"><th mat-header-cell *matHeaderCellDef>Venda / parcela</th>
            <td mat-cell *matCellDef="let i"><a [routerLink]="['/vendas', i.saleId]">nº {{ i.saleNumber }}</a> · {{ i.number === 0 ? 'entrada' : i.number }}</td></ng-container>
          <ng-container matColumnDef="amount"><th mat-header-cell *matHeaderCellDef class="num">Valor</th>
            <td mat-cell *matCellDef="let i" class="num">{{ i.amount | currency }}</td></ng-container>
          <ng-container matColumnDef="remaining"><th mat-header-cell *matHeaderCellDef class="num">Em aberto</th>
            <td mat-cell *matCellDef="let i" class="num"><strong>{{ i.remaining | currency }}</strong></td></ng-container>
          <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Situação</th>
            <td mat-cell *matCellDef="let i">
              @if (i.overdue) { <span class="chip chip-danger">Vencida há {{ i.daysOverdue }} dia(s)</span> }
              @else { <app-status value="A_VENCER" /> }</td></ng-container>
          <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let i" class="num"><button mat-stroked-button (click)="payInstallment(i)">Receber</button></td></ng-container>
          <tr mat-header-row *matHeaderRowDef="instCols"></tr>
          <tr mat-row *matRowDef="let r; columns: instCols"></tr>
        </table>
        @if (!loading() && installments()?.content?.length === 0) { <app-empty icon="event_available" title="Nenhuma parcela em aberto" /> }
        <mat-paginator [length]="installments()?.totalElements ?? 0" [pageSize]="20" (page)="loadInstallments($event)" />
      </div>
    }
  `,
  styles: `.small { font-size: 12px; }`,
})
export class ReceivablesPage {
  private api = inject(Api);
  private dialog = inject(MatDialog);
  view = signal<'devedores' | 'parcelas'>('devedores');
  loading = signal(false);
  debtors = signal<Page<Debtor> | null>(null);
  installments = signal<Page<Installment> | null>(null);
  debtorCols = ['name', 'oldest', 'overdue', 'balance', 'actions'];
  instCols = ['due', 'customer', 'sale', 'amount', 'remaining', 'status', 'actions'];
  filters = inject(FormBuilder).nonNullable.group({ overdueOnly: [false], dueFrom: [''], dueTo: [''] });

  constructor() {
    this.loadDebtors();
  }

  setView(v: 'devedores' | 'parcelas'): void {
    this.view.set(v);
    if (v === 'devedores') {
      this.loadDebtors();
    } else {
      this.loadInstallments();
    }
  }

  loadDebtors(e?: PageEvent): void {
    this.loading.set(true);
    this.api.debtors({ page: e?.pageIndex ?? 0, size: 20 }).subscribe({
      next: (p) => { this.debtors.set(p); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  loadInstallments(e?: PageEvent): void {
    this.loading.set(true);
    this.api.receivables({ ...this.filters.getRawValue(), page: e?.pageIndex ?? 0, size: 20 }).subscribe({
      next: (p) => { this.installments.set(p); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  payDebtor(d: Debtor): void {
    this.dialog.open(PaymentDialog, {
      width: '480px', maxWidth: '95vw',
      data: { customerId: d.customerId, customerName: d.customerName, saleId: null, saleNumber: null, outstanding: d.balance },
    }).afterClosed().subscribe((r) => r && this.loadDebtors());
  }

  /** Pagamento aplicado a venda da parcela; o backend aloca nas parcelas mais antigas dessa venda. */
  payInstallment(i: Installment): void {
    this.api.sale(i.saleId).subscribe((s) => this.dialog.open(PaymentDialog, {
      width: '480px', maxWidth: '95vw',
      data: { customerId: i.customerId!, customerName: i.customerName ?? '', saleId: i.saleId, saleNumber: i.saleNumber,
              outstanding: s.summary.remaining },
    }).afterClosed().subscribe((r) => r && this.loadInstallments()));
  }
}
