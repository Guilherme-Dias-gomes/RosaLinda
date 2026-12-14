import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonToggleModule } from '@angular/material/button-toggle';

import { Api } from '../../core/api';
import { PAYMENT_METHOD_LABELS, Payment, PaymentMethod } from '../../core/models';
import { Notify } from '../../shared/notify';
import { newIdempotencyKey, parseMoney } from '../../shared/util';

export interface PaymentDialogData {
  customerId: number;
  customerName: string;
  saleId: number | null;
  saleNumber: number | null;
  /** Saldo em aberto exibido (o backend revalida). */
  outstanding: number;
}

/**
 * Registro de pagamento. A chave de idempotencia e criada ao abrir o dialogo: cliques
 * duplicados ou reenvio por falha de rede nao geram dois pagamentos.
 */
@Component({
  selector: 'app-payment-dialog',
  imports: [CurrencyPipe, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatButtonToggleModule,
    ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>Registrar pagamento</h2>
    @if (!result()) {
      <form [formGroup]="form" (ngSubmit)="save()">
        <mat-dialog-content class="form-col">
          <p><strong>{{ data.customerName }}</strong>
            @if (data.saleNumber) { — venda nº {{ data.saleNumber }} }<br />
            <span class="muted">Saldo em aberto: </span><strong class="danger-text">{{ data.outstanding | currency }}</strong>
          </p>
          <mat-form-field>
            <mat-label>Valor recebido (R$)</mat-label>
            <input matInput formControlName="amount" inputmode="decimal" placeholder="0,00" cdkFocusInitial />
            <button mat-button matSuffix type="button" (click)="payAll()">Quitar tudo</button>
          </mat-form-field>
          <div>
            <div class="muted label">Forma de pagamento</div>
            <mat-button-toggle-group formControlName="method" class="methods">
              @for (m of methods; track m) { <mat-button-toggle [value]="m">{{ labels[m] }}</mat-button-toggle> }
            </mat-button-toggle-group>
          </div>
          <mat-form-field><mat-label>Observação (opcional)</mat-label>
            <input matInput formControlName="notes" maxlength="500" /></mat-form-field>
          @if (error()) { <div class="danger-text">{{ error() }}</div> }
        </mat-dialog-content>
        <mat-dialog-actions align="end">
          <button mat-button type="button" mat-dialog-close>Cancelar</button>
          <button mat-flat-button type="submit" [disabled]="saving()">Confirmar recebimento</button>
        </mat-dialog-actions>
      </form>
    } @else {
      <mat-dialog-content>
        <p class="ok-text">Pagamento de {{ result()!.amount | currency }} registrado.</p>
        <p>Saldo devedor atualizado: <strong>{{ result()!.customerBalanceAfter | currency }}</strong></p>
      </mat-dialog-content>
      <mat-dialog-actions align="end"><button mat-flat-button [mat-dialog-close]="result()">Fechar</button></mat-dialog-actions>
    }
  `,
  styles: `.methods { flex-wrap: wrap; margin: 4px 0 12px; } .label { font-size: 12px; }`,
})
export class PaymentDialog {
  data = inject<PaymentDialogData>(MAT_DIALOG_DATA);
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<PaymentDialog>);
  private key = newIdempotencyKey();
  labels = PAYMENT_METHOD_LABELS;
  methods = Object.keys(PAYMENT_METHOD_LABELS) as PaymentMethod[];
  saving = signal(false);
  error = signal<string | null>(null);
  result = signal<Payment | null>(null);
  form = inject(FormBuilder).nonNullable.group({
    amount: ['', Validators.required],
    method: ['DINHEIRO' as PaymentMethod, Validators.required],
    notes: [''],
  });

  payAll(): void {
    this.form.controls.amount.setValue(this.data.outstanding.toFixed(2).replace('.', ','));
  }

  save(): void {
    const amount = parseMoney(this.form.value.amount);
    if (amount === null || amount <= 0) {
      this.error.set('Informe um valor maior que zero.');
      return;
    }
    if (amount > this.data.outstanding) {
      this.error.set('O valor não pode ser maior que o saldo em aberto.');
      return;
    }
    this.error.set(null);
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.api.registerPayment({ customerId: this.data.customerId, saleId: this.data.saleId, amount, method: v.method,
      notes: v.notes || null }, this.key).subscribe({
      next: (p) => { this.result.set(p); this.notify.success('Pagamento registrado.'); this.ref.disableClose = true; },
      error: () => this.saving.set(false),
    });
  }
}
