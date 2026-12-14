import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { Api } from '../../core/api';
import { Category, EXPENSE_METHOD_LABELS, Expense, ExpenseMethod } from '../../core/models';
import { Notify } from '../../shared/notify';
import { isoDate, newIdempotencyKey, parseMoney } from '../../shared/util';

/** Cadastro de despesa. Diferencia competencia, vencimento e pagamento. */
@Component({
  selector: 'app-expense-form',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatSlideToggleModule,
    ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>{{ data.expense ? 'Editar despesa' : 'Nova despesa' }}</h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content>
        <div class="form-grid">
          <mat-form-field class="span-2"><mat-label>Descrição</mat-label><input matInput formControlName="description" maxlength="200" /></mat-form-field>
          <mat-form-field><mat-label>Categoria</mat-label>
            <mat-select formControlName="categoryId">
              @for (c of data.categories; track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
            </mat-select></mat-form-field>
          <mat-form-field><mat-label>Valor (R$)</mat-label><input matInput formControlName="amount" inputmode="decimal" /></mat-form-field>
          <mat-form-field><mat-label>Competência</mat-label><input matInput type="date" formControlName="competenceDate" />
            <mat-hint>Período a que a despesa se refere</mat-hint></mat-form-field>
          <mat-form-field><mat-label>Vencimento</mat-label><input matInput type="date" formControlName="dueDate" /></mat-form-field>
          @if (!data.expense) {
            <mat-slide-toggle formControlName="alreadyPaid" class="span-2">Já foi paga</mat-slide-toggle>
            @if (form.value.alreadyPaid) {
              <mat-form-field><mat-label>Data do pagamento</mat-label><input matInput type="date" formControlName="paidDate" /></mat-form-field>
              <mat-form-field><mat-label>Forma de pagamento</mat-label>
                <mat-select formControlName="paymentMethod">
                  @for (m of methods; track m) { <mat-option [value]="m">{{ labels[m] }}</mat-option> }
                </mat-select></mat-form-field>
            }
          }
          <mat-form-field class="span-2"><mat-label>Observações</mat-label><textarea matInput formControlName="notes" rows="2" maxlength="1000"></textarea></mat-form-field>
        </div>
        @if (error()) { <p class="danger-text">{{ error() }}</p> }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving()">Salvar</button>
      </mat-dialog-actions>
    </form>
  `,
})
export class ExpenseFormDialog {
  data = inject<{ expense: Expense | null; categories: Category[] }>(MAT_DIALOG_DATA);
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<ExpenseFormDialog>);
  private key = newIdempotencyKey();
  labels = EXPENSE_METHOD_LABELS;
  methods = Object.keys(EXPENSE_METHOD_LABELS) as ExpenseMethod[];
  saving = signal(false);
  error = signal<string | null>(null);
  private e = this.data.expense;
  form = inject(FormBuilder).nonNullable.group({
    description: [this.e?.description ?? '', Validators.required],
    categoryId: [this.e?.categoryId ?? (null as unknown as number), Validators.required],
    amount: [this.e ? String(this.e.amount).replace('.', ',') : '', Validators.required],
    competenceDate: [this.e?.competenceDate ?? isoDate(), Validators.required],
    dueDate: [this.e?.dueDate ?? isoDate(), Validators.required],
    alreadyPaid: [false],
    paidDate: [isoDate()],
    paymentMethod: ['PIX' as ExpenseMethod],
    notes: [this.e?.notes ?? ''],
  });

  save(): void {
    const v = this.form.getRawValue();
    const amount = parseMoney(v.amount);
    if (this.form.invalid || !amount || amount <= 0) {
      this.form.markAllAsTouched();
      this.error.set('Preencha os campos obrigatórios com valores válidos.');
      return;
    }
    this.saving.set(true);
    const body = {
      description: v.description, categoryId: v.categoryId, amount, competenceDate: v.competenceDate,
      dueDate: v.dueDate, notes: v.notes || null,
      paidDate: v.alreadyPaid ? v.paidDate : null, paymentMethod: v.alreadyPaid ? v.paymentMethod : null,
    };
    const req = this.e ? this.api.updateExpense(this.e.id, body) : this.api.createExpense(body, this.key);
    req.subscribe({
      next: (r) => { this.notify.success('Despesa salva.'); this.ref.close(r); },
      error: () => this.saving.set(false),
    });
  }
}
