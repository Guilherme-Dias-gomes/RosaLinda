import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';

import { Auth } from '../core/auth';
import { ChangePasswordDialog } from './change-password';

interface NavItem { path: string; label: string; icon: string; admin?: boolean; exact?: boolean }
interface NavGroup { title: string; items: NavItem[] }

const NAV: NavGroup[] = [
  { title: '', items: [{ path: '/dashboard', label: 'Painel', icon: 'space_dashboard', admin: true }] },
  { title: 'Vendas', items: [
    { path: '/vendas', label: 'Vendas', icon: 'receipt_long', exact: true },
    { path: '/clientes', label: 'Clientes', icon: 'groups' },
    { path: '/contas-receber', label: 'Contas a receber', icon: 'request_quote' },
  ] },
  { title: 'Catálogo', items: [
    { path: '/produtos', label: 'Produtos', icon: 'inventory_2' },
    { path: '/estoque', label: 'Estoque', icon: 'warehouse' },
    { path: '/categorias', label: 'Categorias', icon: 'sell', admin: true },
  ] },
  { title: 'Gestão', items: [
    { path: '/contas-pagar', label: 'Contas a pagar', icon: 'payments', admin: true },
    { path: '/relatorios', label: 'Relatórios', icon: 'insights', admin: true },
    { path: '/usuarios', label: 'Usuários', icon: 'manage_accounts', admin: true },
  ] },
];

@Component({
  selector: 'app-shell',
  imports: [MatSidenavModule, MatToolbarModule, MatIconModule, MatButtonModule, MatMenuModule,
    RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <mat-sidenav-container class="container">
      <mat-sidenav #nav [mode]="mobile() ? 'over' : 'side'" [opened]="!mobile()" class="sidenav">
        <nav aria-label="Menu principal" class="nav">
          <a routerLink="/" class="brand" (click)="mobile() && nav.close()">
            <img src="logo.png" alt="Rosa Linda Store" width="160" height="119" />
          </a>
          <a mat-flat-button routerLink="/vendas/nova" class="cta" (click)="mobile() && nav.close()">
            <mat-icon>add_shopping_cart</mat-icon> Nova venda
          </a>
          @for (g of groups(); track g.title) {
            @if (g.title) { <div class="group">{{ g.title }}</div> }
            @for (item of g.items; track item.path) {
              <a class="item" [routerLink]="item.path" routerLinkActive="active" #rla="routerLinkActive"
                 [routerLinkActiveOptions]="{ exact: !!item.exact }" [attr.aria-current]="rla.isActive ? 'page' : null"
                 (click)="mobile() && nav.close()">
                <mat-icon>{{ item.icon }}</mat-icon><span>{{ item.label }}</span>
              </a>
            }
          }
          <div class="nav-foot">Rosa Linda Store · gestão da loja</div>
        </nav>
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="topbar">
          @if (mobile()) {
            <button mat-icon-button (click)="nav.toggle()" aria-label="Abrir menu"><mat-icon>menu</mat-icon></button>
            <img src="logo.png" alt="Rosa Linda Store" class="mini-logo" height="40" />
          }
          <span class="spacer"></span>
          <button mat-button [matMenuTriggerFor]="userMenu" class="user-btn" aria-label="Menu do usuário">
            <span class="avatar" aria-hidden="true">{{ initials() }}</span>
            <span class="who">
              <span class="user-name">{{ auth.user()?.name }}</span>
              <span class="role">{{ auth.isAdmin() ? 'Administrador' : 'Vendedor' }}</span>
            </span>
            <mat-icon class="caret" iconPositionEnd>expand_more</mat-icon>
          </button>
          <mat-menu #userMenu="matMenu" xPosition="before">
            <button mat-menu-item (click)="changePassword()"><mat-icon>key</mat-icon>Alterar senha</button>
            <button mat-menu-item (click)="auth.logout()"><mat-icon>logout</mat-icon>Sair</button>
          </mat-menu>
        </mat-toolbar>
        <main class="content"><router-outlet /></main>
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    .container { height: 100vh; background: var(--bg); }
    .sidenav { width: 248px; border-right: 1px solid var(--border);
      --mat-sidenav-container-shape: 0;
      --mat-sidenav-container-background-color: transparent;
      background: linear-gradient(180deg, #fdeef3 0%, var(--blush) 100%); }
    .nav { display: flex; flex-direction: column; min-height: 100%; padding: 8px 12px 16px; box-sizing: border-box; }
    .brand { display: flex; justify-content: center; padding: 10px 0 6px; border-radius: 12px; }
    .brand img { width: 150px; height: auto; }
    .cta { margin: 6px 4px 14px; height: 44px; font-weight: 600; letter-spacing: .2px;
           box-shadow: 0 6px 16px rgba(115, 61, 38, .22); }
    .group { margin: 14px 12px 6px; font-size: 11px; font-weight: 600; letter-spacing: 1.4px; text-transform: uppercase; color: var(--beaver); }
    .item { display: flex; align-items: center; gap: 12px; min-height: 42px; padding: 0 14px; margin: 1px 0; border-radius: 999px;
            color: var(--text); text-decoration: none; font-weight: 500; transition: background .15s, color .15s; }
    .item mat-icon { color: var(--brand); opacity: .8; font-size: 21px; width: 21px; height: 21px; }
    .item:hover { background: rgba(255, 255, 255, .6); }
    .item.active { background: var(--brand); color: #fff; box-shadow: 0 4px 12px rgba(115, 61, 38, .25); }
    .item.active mat-icon { color: #fff; opacity: 1; }
    .nav-foot { margin-top: auto; padding: 18px 12px 0; font-size: 11px; color: var(--muted); }

    .topbar { background: rgba(252, 246, 248, .85); backdrop-filter: blur(8px); border-bottom: 1px solid var(--border);
              position: sticky; top: 0; z-index: 2; height: 64px; }
    .mini-logo { height: 40px; width: auto; margin-left: 4px; }
    .spacer { flex: 1; }
    .user-btn { height: 48px; padding: 0 8px 0 6px !important; }
    .avatar { display: inline-grid; place-items: center; width: 36px; height: 36px; border-radius: 50%;
              background: linear-gradient(135deg, var(--pink), var(--rose)); color: var(--brand-dark);
              font-weight: 700; font-size: 13px; margin-right: 10px; }
    .who { display: inline-flex; flex-direction: column; align-items: flex-start; line-height: 1.2; text-align: left; }
    .user-name { font-weight: 600; color: var(--text); }
    .role { font-size: 11.5px; color: var(--muted); }
    .user-btn .caret { margin: 0 0 0 4px; color: var(--muted); }

    .content { display: block; padding: 28px 32px 40px; max-width: 1400px; margin: 0 auto; }
    .content > :not(router-outlet) { display: block; animation: rise .3s ease-out both; }
    @media (max-width: 600px) { .content { padding: 16px 14px 32px; } .who, .user-btn .caret { display: none; } .avatar { margin: 0; } }
  `,
})
export class Shell {
  auth = inject(Auth);
  private dialog = inject(MatDialog);
  mobile = toSignal(inject(BreakpointObserver).observe('(max-width: 959px)').pipe(map((r) => r.matches)),
    { initialValue: false });
  groups = computed(() => NAV
    .map((g) => ({ ...g, items: g.items.filter((i) => !i.admin || this.auth.isAdmin()) }))
    .filter((g) => g.items.length > 0));
  initials = computed(() => {
    const parts = (this.auth.user()?.name ?? '').trim().split(/\s+/).filter(Boolean);
    return ((parts[0]?.[0] ?? '') + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase() || '?';
  });

  changePassword(): void {
    this.dialog.open(ChangePasswordDialog, { width: '420px', maxWidth: '95vw' });
  }
}
