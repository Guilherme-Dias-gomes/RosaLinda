import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

import { Api } from '../../core/api';
import { Product } from '../../core/models';
import { Notify } from '../../shared/notify';

/** Entrada de mercadoria ou ajuste de inventario (com justificativa obrigatoria). */
@Component({
  selector: 'app-stock-dialog',
  imports: [MatDialogModule, MatButtonModule, MatButtonToggleModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>Movimentar estoque</h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content class="form-col">
        <p><strong>{{ p.name }}</strong><br /><span class="muted">SKU {{ p.sku }} · estoque atual {{ p.stockQuantity }}</span></p>
        <mat-button-toggle-group formControlName="kind">
          <mat-button-toggle value="entrada">Entrada de mercadoria</mat-button-toggle>
          <mat-button-toggle value="ajuste">Ajuste de inventário</mat-button-toggle>
        </mat-button-toggle-group>
        <mat-form-field>
          <mat-label>{{ form.value.kind === 'entrada' ? 'Quantidade recebida' : 'Ajuste (+ ou −)' }}</mat-label>
          <input matInput type="number" formControlName="quantity" />
          @if (form.value.kind === 'ajuste') { <mat-hint>Ex.: −2 para avaria/perda; 3 para sobra encontrada</mat-hint> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ form.value.kind === 'entrada' ? 'Referência (NF, fornecedor)' : 'Justificativa (obrigatória)' }}</mat-label>
          <input matInput formControlName="reason" maxlength="500" />
        </mat-form-field>
        @if (error()) { <div class="danger-text">{{ error() }}</div> }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving()">Registrar</button>
      </mat-dialog-actions>
    </form>
  `,
})
export class StockDialog {
  p = inject<Product>(MAT_DIALOG_DATA);
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<StockDialog>);
  saving = signal(false);
  error = signal<string | null>(null);
  form = inject(FormBuilder).nonNullable.group({
    kind: ['entrada' as 'entrada' | 'ajuste'],
    quantity: [null as unknown as number, Validators.required],
    reason: [''],
  });

  save(): void {
    const v = this.form.getRawValue();
    const q = Math.trunc(Number(v.quantity));
    if (!q || (v.kind === 'entrada' && q <= 0)) {
      this.error.set('Informe uma quantidade válida.');
      return;
    }
    if (v.kind === 'ajuste' && !v.reason.trim()) {
      this.error.set('Informe a justificativa do ajuste.');
      return;
    }
    this.saving.set(true);
    const req = v.kind === 'entrada' ? this.api.stockEntry(this.p.id, q, v.reason || null)
      : this.api.stockAdjust(this.p.id, q, v.reason.trim());
    req.subscribe({
      next: (r) => { this.notify.success(`Estoque atualizado: ${r.balanceAfter} un.`); this.ref.close(true); },
      error: () => this.saving.set(false),
    });
  }
}
