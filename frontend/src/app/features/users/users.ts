import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';

import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { Page, Role, User } from '../../core/models';
import { confirmAction } from '../../shared/confirm-dialog';
import { Notify } from '../../shared/notify';
import { StatusChip } from '../../shared/status-chip';

@Component({
  selector: 'app-users',
  imports: [DatePipe, ReactiveFormsModule, MatTableModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatButtonModule, MatIconModule, StatusChip],
  template: `
    <div class="page-header"><h1>Usuários e permissões</h1></div>
    <div class="panel">
      <h2>Novo funcionário</h2>
      <form class="filters" [formGroup]="form" (ngSubmit)="create()">
        <mat-form-field><mat-label>Nome</mat-label><input matInput formControlName="name" /></mat-form-field>
        <mat-form-field class="grow"><mat-label>E-mail</mat-label><input matInput type="email" formControlName="email" /></mat-form-field>
        <mat-form-field><mat-label>Senha inicial (mín. 8)</mat-label>
          <input matInput type="password" formControlName="password" autocomplete="new-password" /></mat-form-field>
        <mat-form-field><mat-label>Perfil</mat-label>
          <mat-select formControlName="role"><mat-option value="VENDEDOR">Vendedor</mat-option>
            <mat-option value="ADMIN">Administrador</mat-option></mat-select>
        </mat-form-field>
        <button mat-flat-button type="submit"><mat-icon>person_add</mat-icon> Cadastrar</button>
      </form>
      <p class="muted small">Vendedor: vendas, clientes, recebimentos e consulta de produtos. Administrador: tudo,
        incluindo cancelamentos, estornos, estoque, despesas, relatórios e usuários.</p>
    </div>
    <div class="table-wrap">
      <table mat-table [dataSource]="page()?.content ?? []">
        <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>Nome</th>
          <td mat-cell *matCellDef="let u">{{ u.name }}<div class="muted small">{{ u.email }}</div></td></ng-container>
        <ng-container matColumnDef="role"><th mat-header-cell *matHeaderCellDef>Perfil</th>
          <td mat-cell *matCellDef="let u">
            <mat-select [value]="u.role" (selectionChange)="update(u, $event.value, u.active)"
                        [disabled]="u.id === auth.user()?.id" class="role-select" aria-label="Perfil">
              <mat-option value="VENDEDOR">Vendedor</mat-option><mat-option value="ADMIN">Administrador</mat-option>
            </mat-select></td></ng-container>
        <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Situação</th>
          <td mat-cell *matCellDef="let u"><app-status [value]="u.active ? 'ATIVO' : 'INATIVO'" /></td></ng-container>
        <ng-container matColumnDef="created"><th mat-header-cell *matHeaderCellDef>Desde</th>
          <td mat-cell *matCellDef="let u">{{ u.createdAt | date: 'dd/MM/yyyy' }}</td></ng-container>
        <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
          <td mat-cell *matCellDef="let u" class="num">
            <button mat-button (click)="reset(u)">Redefinir senha</button>
            @if (u.id !== auth.user()?.id) {
              <button mat-button (click)="update(u, u.role, !u.active)">{{ u.active ? 'Desativar' : 'Reativar' }}</button>
            }
          </td></ng-container>
        <tr mat-header-row *matHeaderRowDef="cols"></tr>
        <tr mat-row *matRowDef="let r; columns: cols"></tr>
      </table>
    </div>
  `,
  styles: `.small { font-size: 12px; } .role-select { width: 140px; }`,
})
export class UsersPage {
  auth = inject(Auth);
  private api = inject(Api);
  private notify = inject(Notify);
  private dialog = inject(MatDialog);
  cols = ['name', 'role', 'status', 'created', 'actions'];
  page = signal<Page<User> | null>(null);
  form = inject(FormBuilder).nonNullable.group({
    name: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
    role: ['VENDEDOR' as Role],
  });

  constructor() {
    this.load();
  }

  load(): void {
    this.api.users({ size: 100 }).subscribe((p) => this.page.set(p));
  }

  create(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.api.createUser(this.form.getRawValue()).subscribe(() => {
      this.notify.success('Usuário cadastrado. Informe a senha inicial ao funcionário pessoalmente.');
      this.form.reset({ name: '', email: '', password: '', role: 'VENDEDOR' });
      this.load();
    });
  }

  update(u: User, role: Role, active: boolean): void {
    this.api.updateUser(u.id, { name: u.name, email: u.email, role, active }).subscribe({
      next: () => { this.notify.success('Usuário atualizado. As sessões antigas dele foram encerradas.'); this.load(); },
      error: () => this.load(),
    });
  }

  reset(u: User): void {
    confirmAction(this.dialog, {
      title: `Redefinir senha de ${u.name}`,
      message: 'Digite a nova senha (mínimo 8 caracteres). As sessões abertas desse usuário serão encerradas.',
      reasonLabel: 'Nova senha', confirmLabel: 'Redefinir',
    }).subscribe((pw) => {
      if (typeof pw !== 'string') {
        return;
      }
      if (pw.length < 8) {
        this.notify.error('A senha deve ter pelo menos 8 caracteres.');
        return;
      }
      this.api.resetPassword(u.id, pw).subscribe(() => this.notify.success('Senha redefinida.'));
    });
  }
}
