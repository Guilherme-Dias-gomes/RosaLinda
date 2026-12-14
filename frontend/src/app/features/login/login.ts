import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { Router } from '@angular/router';

import { Auth } from '../../core/auth';
import { errorMessage } from '../../core/error.interceptor';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule,
    MatProgressBarModule],
  template: `
    <div class="page">
      <form class="card" [formGroup]="form" (ngSubmit)="submit()">
        @if (loading()) { <mat-progress-bar mode="indeterminate" class="bar" /> }
        <div class="brand"><mat-icon>storefront</mat-icon> ERP Loja</div>
        <p class="sub">Acesso restrito aos funcionários da loja.</p>
        <mat-form-field>
          <mat-label>E-mail</mat-label>
          <input matInput type="email" formControlName="email" autocomplete="username" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>Senha</mat-label>
          <input matInput [type]="show() ? 'text' : 'password'" formControlName="password"
                 autocomplete="current-password" />
          <button mat-icon-button matSuffix type="button" (click)="show.set(!show())"
                  [attr.aria-label]="show() ? 'Ocultar senha' : 'Mostrar senha'">
            <mat-icon>{{ show() ? 'visibility_off' : 'visibility' }}</mat-icon>
          </button>
        </mat-form-field>
        @if (error()) { <div class="error" role="alert">{{ error() }}</div> }
        <button mat-flat-button type="submit" class="submit" [disabled]="loading()">Entrar</button>
        <p class="hint">Esqueceu a senha? Peça ao administrador para redefini-la.</p>
      </form>
    </div>
  `,
  styles: `
    .page { min-height: 100vh; display: grid; place-items: center; background: var(--nav-bg); padding: 16px; }
    .card { position: relative; background: var(--surface); padding: 32px 28px 20px; border-radius: 14px;
            width: 100%; max-width: 380px; display: flex; flex-direction: column; gap: 6px;
            box-shadow: 0 20px 50px rgba(0,0,0,.25); overflow: hidden; }
    .bar { position: absolute; top: 0; left: 0; right: 0; }
    .brand { display: flex; align-items: center; gap: 8px; font-size: 22px; font-weight: 600; }
    .sub { color: var(--muted); margin: 0 0 16px; }
    .submit { height: 44px; margin-top: 4px; }
    .error { color: var(--danger); background: var(--danger-bg); padding: 8px 12px; border-radius: 8px; }
    .hint { font-size: 12px; color: var(--muted); text-align: center; margin-top: 12px; }
  `,
})
export class LoginPage {
  private auth = inject(Auth);
  private router = inject(Router);
  loading = signal(false);
  error = signal<string | null>(null);
  show = signal(false);
  form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    try {
      const { email, password } = this.form.getRawValue();
      await this.auth.login(email, password);
      this.router.navigateByUrl(this.auth.isAdmin() ? '/dashboard' : '/clientes');
    } catch (e) {
      this.error.set(e instanceof HttpErrorResponse && e.status === 401
        ? 'E-mail ou senha inválidos.' : errorMessage(e));
    } finally {
      this.loading.set(false);
    }
  }
}
