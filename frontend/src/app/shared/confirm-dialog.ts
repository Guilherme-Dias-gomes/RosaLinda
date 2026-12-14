import { Component, inject } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';

export interface ConfirmData {
  title: string;
  message: string;
  confirmLabel?: string;
  danger?: boolean;
  /** Quando informado, exige um texto (ex.: motivo do cancelamento). */
  reasonLabel?: string;
}

/** Confirmacao para acoes destrutivas; opcionalmente exige justificativa. */
@Component({
  selector: 'app-confirm-dialog',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>
      <p class="message">{{ data.message }}</p>
      @if (data.reasonLabel) {
        <mat-form-field class="full">
          <mat-label>{{ data.reasonLabel }}</mat-label>
          <textarea matInput [formControl]="reason" rows="3" maxlength="500" cdkFocusInitial></textarea>
          @if (reason.touched && reason.invalid) { <mat-error>Informe o motivo.</mat-error> }
        </mat-form-field>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Voltar</button>
      <button mat-flat-button [class.danger]="data.danger" (click)="confirm()">
        {{ data.confirmLabel ?? 'Confirmar' }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `.message { white-space: pre-line; } .full { width: 100%; margin-top: 8px; }`,
})
export class ConfirmDialog {
  data = inject<ConfirmData>(MAT_DIALOG_DATA);
  private ref = inject(MatDialogRef<ConfirmDialog>);
  reason = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(500)] });

  confirm(): void {
    if (this.data.reasonLabel) {
      this.reason.markAsTouched();
      if (this.reason.invalid || !this.reason.value.trim()) {
        return;
      }
      this.ref.close(this.reason.value.trim());
    } else {
      this.ref.close(true);
    }
  }
}

/** Abre a confirmacao. Emite true (ou o motivo digitado) se confirmado; undefined se cancelado. */
export function confirmAction(dialog: MatDialog, data: ConfirmData): Observable<string | true | undefined> {
  return dialog.open(ConfirmDialog, { data, width: '460px', maxWidth: '95vw' }).afterClosed();
}
