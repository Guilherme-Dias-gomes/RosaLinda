import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';

import { Auth } from '../core/auth';
import { ChangePasswordDialog } from './change-password';

interface NavItem { path: string; label: string; icon: string; admin?: boolean }

const NAV: NavItem[] = [
  { path: '/dashboard', label: 'Dashboard', icon: 'space_dashboard', admin: true },
  { path: '/vendas/nova', label: 'Nova venda', icon: 'point_of_sale' },
  { path: '/clientes', label: 'Clientes', icon: 'groups' },
  { path: '/contas-receber', label: 'Contas a receber', icon: 'request_quote' },
  { path: '/vendas', label: 'Vendas', icon: 'receipt_long' },
  { path: '/produtos', label: 'Produtos', icon: 'inventory_2' },
  { path: '/estoque', label: 'Estoque', icon: 'warehouse' },
  { path: '/categorias', label: 'Categorias', icon: 'category', admin: true },
  { path: '/contas-pagar', label: 'Contas a pagar', icon: 'payments', admin: true },
  { path: '/relatorios', label: 'Relatórios', icon: 'analytics', admin: true },
  { path: '/usuarios', label: 'Usuários', icon: 'manage_accounts', admin: true },
];

@Component({
  selector: 'app-shell',
  imports: [MatSidenavModule, MatToolbarModule, MatListModule, MatIconModule, MatButtonModule, MatMenuModule,
    RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <mat-sidenav-container class="container">
      <mat-sidenav #nav [mode]="mobile() ? 'over' : 'side'" [opened]="!mobile()" class="sidenav">
        <div class="brand"><mat-icon>storefront</mat-icon><span>ERP Loja</span></div>
        <mat-nav-list>
          @for (item of items(); track item.path) {
            <a mat-list-item [routerLink]="item.path" routerLinkActive="active"
               [routerLinkActiveOptions]="{ exact: item.path === '/vendas' }"
               (click)="mobile() && nav.close()">
              <mat-icon matListItemIcon>{{ item.icon }}</mat-icon>
              <span matListItemTitle>{{ item.label }}</span>
            </a>
          }
        </mat-nav-list>
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="topbar">
          @if (mobile()) {
            <button mat-icon-button (click)="nav.toggle()" aria-label="Abrir menu"><mat-icon>menu</mat-icon></button>
          }
          <span class="spacer"></span>
          <button mat-button [matMenuTriggerFor]="userMenu" class="user-btn">
            <mat-icon>account_circle</mat-icon>
            <span class="user-name">{{ auth.user()?.name }}</span>
            <span class="role">{{ auth.isAdmin() ? 'Administrador' : 'Vendedor' }}</span>
          </button>
          <mat-menu #userMenu="matMenu">
            <button mat-menu-item (click)="changePassword()"><mat-icon>key</mat-icon>Alterar senha</button>
            <button mat-menu-item (click)="auth.logout()"><mat-icon>logout</mat-icon>Sair</button>
          </mat-menu>
        </mat-toolbar>
        <main class="content"><router-outlet /></main>
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    .container { height: 100vh; }
    .sidenav { width: 236px; background: var(--nav-bg); color: #fff; border-right: none;
      --mat-sidenav-container-shape: 0; --mat-sidenav-container-background-color: var(--nav-bg);
      --mat-list-list-item-label-text-color: rgba(255,255,255,.85);
      --mat-list-list-item-hover-label-text-color: #fff;
      --mat-list-list-item-focus-label-text-color: #fff;
      --mat-list-list-item-leading-icon-color: rgba(255,255,255,.7);
      --mat-list-list-item-hover-leading-icon-color: #fff; }
    .brand { display: flex; align-items: center; gap: 10px; padding: 20px 18px; font-size: 18px; font-weight: 600; }
    .sidenav a { border-radius: 8px; margin: 2px 8px; width: auto; }
    .sidenav a.active { background: rgba(255,255,255,.14); --mat-list-list-item-label-text-color: #fff;
      --mat-list-list-item-leading-icon-color: #fff; }
    .topbar { background: var(--surface); border-bottom: 1px solid var(--border); position: sticky; top: 0; z-index: 2; }
    .spacer { flex: 1; }
    .user-btn mat-icon { margin-right: 6px; }
    .role { margin-left: 8px; font-size: 12px; color: var(--muted); }
    .content { padding: 20px; max-width: 1400px; margin: 0 auto; }
    @media (max-width: 600px) { .content { padding: 12px; } .user-name, .role { display: none; } }
  `,
})
export class Shell {
  auth = inject(Auth);
  private dialog = inject(MatDialog);
  mobile = toSignal(inject(BreakpointObserver).observe('(max-width: 959px)').pipe(map((r) => r.matches)),
    { initialValue: false });
  items = computed(() => NAV.filter((i) => !i.admin || this.auth.isAdmin()));

  changePassword(): void {
    this.dialog.open(ChangePasswordDialog, { width: '420px', maxWidth: '95vw' });
  }
}
