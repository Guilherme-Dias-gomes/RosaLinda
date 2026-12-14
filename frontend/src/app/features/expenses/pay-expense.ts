import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';

import { Api } from '../../core/api';
import { EXPENSE_METHOD_LABELS, Expense, ExpenseMethod } from '../../core/models';
import { Notify } from '../../shared/notify';
import { isoDate } from '../../shared/util';

@Component({
  selector: 'app-pay-expense',
  imports: [CurrencyPipe, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>Registrar pagamento da despesa</h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content class="form-col">
        <p><strong>{{ e.description }}</strong> — {{ e.amount | currency }}</p>
        <mat-form-field><mat-label>Data do pagamento</mat-label>
          <input matInput type="date" formControlName="paidDate" [max]="today" /></mat-form-field>
        <mat-form-field><mat-label>Forma de pagamento</mat-label>
          <mat-select formControlName="method">
            @for (m of methods; track m) { <mat-option [value]="m">{{ labels[m] }}</mat-option> }
          </mat-select></mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving()">Confirmar</button>
      </mat-dialog-actions>
    </form>
  `,
})
export class PayExpenseDialog {
  e = inject<Expense>(MAT_DIALOG_DATA);
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<PayExpenseDialog>);
  labels = EXPENSE_METHOD_LABELS;
  methods = Object.keys(EXPENSE_METHOD_LABELS) as ExpenseMethod[];
  today = isoDate();
  saving = signal(false);
  form = inject(FormBuilder).nonNullable.group({
    paidDate: [isoDate(), Validators.required],
    method: ['PIX' as ExpenseMethod, Validators.required],
  });

  save(): void {
    if (this.form.invalid) {
      return;
    }
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.api.payExpense(this.e.id, v.paidDate, v.method).subscribe({
      next: () => { this.notify.success('Pagamento da despesa registrado.'); this.ref.close(true); },
      error: () => this.saving.set(false),
    });
  }
}
