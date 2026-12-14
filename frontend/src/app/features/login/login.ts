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
      <aside class="hero" aria-hidden="true">
        <img src="logo.png" alt="" class="logo" width="320" height="238" />
        <p class="tagline">Moda, perfumaria e cosméticos<br />com a gestão na palma da mão.</p>
        <ul class="perks">
          <li><mat-icon>bolt</mat-icon> Vendas rápidas, à vista ou fiado</li>
          <li><mat-icon>account_balance_wallet</mat-icon> Saldo de cada cliente na hora</li>
          <li><mat-icon>inventory_2</mat-icon> Estoque sempre em dia</li>
        </ul>
      </aside>
      <main class="side">
        <form class="card" [formGroup]="form" (ngSubmit)="submit()">
          @if (loading()) { <mat-progress-bar mode="indeterminate" class="bar" /> }
          <img src="logo.png" alt="Rosa Linda Store" class="logo-sm" width="140" height="104" />
          <h1>Boas-vindas</h1>
          <p class="sub">Entre com seu e-mail e senha para acessar a loja.</p>
          <mat-form-field>
            <mat-label>E-mail</mat-label>
            <mat-icon matPrefix>mail_outline</mat-icon>
            <input matInput type="email" formControlName="email" autocomplete="username" />
            @if (form.controls.email.touched && form.controls.email.invalid) {
              <mat-error>Informe um e-mail válido.</mat-error>
            }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Senha</mat-label>
            <mat-icon matPrefix>lock_outline</mat-icon>
            <input matInput [type]="show() ? 'text' : 'password'" formControlName="password"
                   autocomplete="current-password" />
            <button mat-icon-button matSuffix type="button" (click)="show.set(!show())"
                    [attr.aria-label]="show() ? 'Ocultar senha' : 'Mostrar senha'">
              <mat-icon>{{ show() ? 'visibility_off' : 'visibility' }}</mat-icon>
            </button>
            @if (form.controls.password.touched && form.controls.password.invalid) {
              <mat-error>Informe a senha.</mat-error>
            }
          </mat-form-field>
          @if (error()) { <div class="error" role="alert"><mat-icon>error_outline</mat-icon>{{ error() }}</div> }
          <button mat-flat-button type="submit" class="submit" [disabled]="loading()">
            {{ loading() ? 'Entrando…' : 'Entrar' }}
          </button>
          <p class="hint">Esqueceu a senha? Peça ao administrador para redefini-la.</p>
        </form>
      </main>
    </div>
  `,
  styles: `
    .page { min-height: 100vh; display: grid; grid-template-columns: 1.1fr 1fr; background: var(--bg); }
    .hero { position: relative; overflow: hidden; display: flex; flex-direction: column; align-items: center; justify-content: center;
            gap: 20px; padding: 48px; color: var(--brand-dark);
            background: radial-gradient(circle at 20% 15%, #fbe3ec 0, transparent 45%),
                        radial-gradient(circle at 85% 90%, var(--pink) 0, transparent 40%),
                        linear-gradient(160deg, #f6c9d8 0%, #e9a9bf 100%); }
    .hero::after { content: ''; position: absolute; inset: 24px; border: 1px solid rgba(255,255,255,.55); border-radius: 28px; pointer-events: none; }
    .logo { width: min(340px, 70%); height: auto; filter: drop-shadow(0 8px 24px rgba(115,61,38,.12)); animation: rise .5s ease-out both; }
    .tagline { margin: 0; font-family: var(--font-display); font-size: 26px; font-weight: 500; text-align: center; line-height: 1.25; color: var(--brand); }
    .perks { list-style: none; padding: 0; margin: 8px 0 0; display: grid; gap: 10px; }
    .perks li { display: flex; align-items: center; gap: 10px; font-weight: 500; color: var(--brand-dark);
                background: rgba(255,255,255,.55); padding: 8px 16px 8px 10px; border-radius: 999px; }
    .perks mat-icon { color: var(--brand); font-size: 20px; width: 20px; height: 20px; }

    .side { display: grid; place-items: center; padding: 24px; }
    .card { position: relative; background: var(--surface); padding: 36px 32px 24px; border-radius: 24px; width: 100%; max-width: 400px;
            display: flex; flex-direction: column; gap: 6px; box-shadow: var(--shadow-hover); border: 1px solid var(--border);
            overflow: hidden; animation: rise .4s ease-out both; }
    .bar { position: absolute; top: 0; left: 0; right: 0; }
    .logo-sm { display: none; align-self: center; width: 140px; height: auto; margin-bottom: 4px; }
    h1 { margin: 0; font-family: var(--font-display); font-size: 36px; font-weight: 600; }
    .sub { color: var(--muted); margin: 2px 0 18px; }
    mat-icon[matPrefix] { margin: 0 6px 0 10px; color: var(--beaver); }
    .submit { height: 48px; margin-top: 6px; font-size: 15px; font-weight: 600; }
    .error { display: flex; align-items: center; gap: 8px; color: var(--danger); background: var(--danger-bg);
             padding: 10px 12px; border-radius: 12px; font-weight: 500; }
    .hint { font-size: 12px; color: var(--muted); text-align: center; margin: 14px 0 0; }

    @media (max-width: 899px) {
      .page { grid-template-columns: 1fr; background: linear-gradient(180deg, #fbe3ec 0%, var(--bg) 60%); }
      .hero { display: none; }
      .logo-sm { display: block; }
      .card { padding: 24px 20px 20px; box-shadow: var(--shadow); }
      h1 { text-align: center; font-size: 30px; } .sub { text-align: center; }
    }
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
