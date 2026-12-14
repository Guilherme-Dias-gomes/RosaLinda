import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

import { Api } from '../core/api';
import { Notify } from '../shared/notify';

@Component({
  selector: 'app-change-password',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>Alterar senha</h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content class="form-col">
        <mat-form-field><mat-label>Senha atual</mat-label>
          <input matInput type="password" formControlName="currentPassword" autocomplete="current-password" /></mat-form-field>
        <mat-form-field><mat-label>Nova senha (mín. 8 caracteres)</mat-label>
          <input matInput type="password" formControlName="newPassword" autocomplete="new-password" /></mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving()">Salvar</button>
      </mat-dialog-actions>
    </form>
  `,
})
export class ChangePasswordDialog {
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<ChangePasswordDialog>);
  saving = signal(false);
  form = inject(FormBuilder).nonNullable.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.api.changePassword(v.currentPassword, v.newPassword).subscribe({
      next: () => { this.notify.success('Senha alterada.'); this.ref.close(); },
      error: () => this.saving.set(false),
    });
  }
}
