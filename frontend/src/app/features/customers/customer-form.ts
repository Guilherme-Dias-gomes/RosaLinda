import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

import { Api } from '../../core/api';
import { Customer } from '../../core/models';
import { Notify } from '../../shared/notify';

/** Cadastro/edicao de cliente. CPF e demais dados pessoais sao opcionais. */
@Component({
  selector: 'app-customer-form',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>{{ data ? 'Editar cliente' : 'Novo cliente' }}</h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content>
        <div class="form-grid">
          <mat-form-field class="span-2"><mat-label>Nome completo</mat-label>
            <input matInput formControlName="name" maxlength="160" cdkFocusInitial />
            @if (form.controls.name.invalid && form.controls.name.touched) { <mat-error>Obrigatório.</mat-error> }
          </mat-form-field>
          <mat-form-field><mat-label>Telefone</mat-label>
            <input matInput formControlName="phone" placeholder="(11) 99999-9999" maxlength="30" /></mat-form-field>
          <mat-form-field><mat-label>E-mail (opcional)</mat-label>
            <input matInput type="email" formControlName="email" maxlength="160" /></mat-form-field>
          <mat-form-field><mat-label>CPF (opcional)</mat-label>
            <input matInput formControlName="cpf" maxlength="14" placeholder="000.000.000-00" /></mat-form-field>
          <mat-form-field class="span-2"><mat-label>Endereço (opcional)</mat-label>
            <input matInput formControlName="address" maxlength="300" /></mat-form-field>
          <mat-form-field class="span-2"><mat-label>Observações</mat-label>
            <textarea matInput formControlName="notes" rows="2" maxlength="1000"></textarea></mat-form-field>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving()">Salvar</button>
      </mat-dialog-actions>
    </form>
  `,
})
export class CustomerFormDialog {
  data = inject<Customer | null>(MAT_DIALOG_DATA);
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<CustomerFormDialog>);
  saving = signal(false);
  form = inject(FormBuilder).nonNullable.group({
    name: [this.data?.name ?? '', [Validators.required, Validators.maxLength(160)]],
    phone: [this.data?.phone ?? ''],
    email: [this.data?.email ?? '', Validators.email],
    cpf: [this.data?.cpf ?? ''],
    address: [this.data?.address ?? ''],
    notes: [this.data?.notes ?? ''],
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const body = this.form.getRawValue();
    const req = this.data ? this.api.updateCustomer(this.data.id, body) : this.api.createCustomer(body);
    req.subscribe({
      next: (c) => { this.notify.success('Cliente salvo.'); this.ref.close(c); },
      error: () => this.saving.set(false),
    });
  }
}
