import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { Api } from './api';
import { Me } from './models';

/**
 * Estado de autenticacao. O token fica em cookie HttpOnly (inacessivel ao JavaScript);
 * aqui guardamos apenas os dados publicos do usuario logado.
 */
@Injectable({ providedIn: 'root' })
export class Auth {
  private api = inject(Api);
  private router = inject(Router);

  readonly user = signal<Me | null>(null);
  readonly isAdmin = computed(() => this.user()?.role === 'ADMIN');
  readonly loggedIn = computed(() => this.user() !== null);

  /** Executado na inicializacao: garante o cookie CSRF e restaura a sessao, se houver. */
  async init(): Promise<void> {
    try {
      await firstValueFrom(this.api.csrf());
    } catch {
      // backend indisponivel (ex.: iniciando apos inatividade); a tela de login informa.
    }
    try {
      this.user.set(await firstValueFrom(this.api.me()));
    } catch {
      this.user.set(null);
    }
  }

  async login(email: string, password: string): Promise<void> {
    await firstValueFrom(this.api.csrf());
    this.user.set(await firstValueFrom(this.api.login(email, password)));
  }

  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.api.logout());
    } finally {
      this.clear();
    }
  }

  /** Sessao expirada ou revogada. */
  clear(): void {
    this.user.set(null);
    this.router.navigate(['/login']);
  }
}
