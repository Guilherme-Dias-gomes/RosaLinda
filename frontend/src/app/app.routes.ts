import { Routes } from '@angular/router';

import { adminGuard, authGuard, guestGuard } from './core/guards';
import { Shell } from './layout/shell';

export const routes: Routes = [
  { path: 'login', canActivate: [guestGuard], loadComponent: () => import('./features/login/login').then((m) => m.LoginPage) },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'clientes' },
      { path: 'dashboard', canActivate: [adminGuard], title: 'Dashboard',
        loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.DashboardPage) },
      { path: 'clientes', title: 'Clientes',
        loadComponent: () => import('./features/customers/customer-list').then((m) => m.CustomerListPage) },
      { path: 'clientes/:id', title: 'Cliente',
        loadComponent: () => import('./features/customers/customer-detail').then((m) => m.CustomerDetailPage) },
      { path: 'produtos', title: 'Produtos',
        loadComponent: () => import('./features/products/product-list').then((m) => m.ProductListPage) },
      { path: 'categorias', title: 'Categorias', canActivate: [adminGuard],
        loadComponent: () => import('./features/products/categories').then((m) => m.CategoriesPage) },
      { path: 'estoque', title: 'Estoque',
        loadComponent: () => import('./features/stock/stock').then((m) => m.StockPage) },
      { path: 'vendas/nova', title: 'Nova venda',
        loadComponent: () => import('./features/sales/new-sale').then((m) => m.NewSalePage) },
      { path: 'vendas', title: 'Vendas',
        loadComponent: () => import('./features/sales/sale-list').then((m) => m.SaleListPage) },
      { path: 'vendas/:id', title: 'Venda',
        loadComponent: () => import('./features/sales/sale-detail').then((m) => m.SaleDetailPage) },
      { path: 'contas-receber', title: 'Contas a receber',
        loadComponent: () => import('./features/receivables/receivables').then((m) => m.ReceivablesPage) },
      { path: 'contas-pagar', title: 'Contas a pagar', canActivate: [adminGuard],
        loadComponent: () => import('./features/expenses/expenses').then((m) => m.ExpensesPage) },
      { path: 'relatorios', title: 'Relatórios', canActivate: [adminGuard],
        loadComponent: () => import('./features/reports/reports').then((m) => m.ReportsPage) },
      { path: 'usuarios', title: 'Usuários', canActivate: [adminGuard],
        loadComponent: () => import('./features/users/users').then((m) => m.UsersPage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
