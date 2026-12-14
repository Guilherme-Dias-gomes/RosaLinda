import { HttpClient, HttpContext, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  Category, Customer, CustomerBalance, CustomerListItem, Dashboard, DebtStatement, Debtor, Expense, Installment, Me, Page, Payment,
  PaymentMethod, Product, ReportInfo, ReportTable, SaleDetail, SaleRequest, SaleSummary, StockMovement, User,
} from './models';
import { SILENT_ERRORS } from './http-context';

type Params = Record<string, string | number | boolean | null | undefined>;

/** Base relativa: em producao a Vercel encaminha /api para o backend (mesma origem). */
export const API = '/api/v1';

function toParams(p?: Params): HttpParams {
  let params = new HttpParams();
  for (const [k, v] of Object.entries(p ?? {})) {
    if (v !== null && v !== undefined && v !== '') {
      params = params.set(k, String(v));
    }
  }
  return params;
}

function idem(key: string) {
  return { headers: { 'Idempotency-Key': key } };
}

@Injectable({ providedIn: 'root' })
export class Api {
  private http = inject(HttpClient);

  // Autenticacao
  csrf() { return this.http.get<void>(`${API}/auth/csrf`); }
  me() { return this.http.get<Me>(`${API}/auth/me`, { context: new HttpContext().set(SILENT_ERRORS, true) }); }
  login(email: string, password: string) {
    return this.http.post<Me>(`${API}/auth/login`, { email, password },
      { context: new HttpContext().set(SILENT_ERRORS, true) });
  }
  logout() { return this.http.post<void>(`${API}/auth/logout`, {}); }
  changePassword(currentPassword: string, newPassword: string) {
    return this.http.post<void>(`${API}/auth/change-password`, { currentPassword, newPassword });
  }

  // Usuarios
  users(p: Params) { return this.http.get<Page<User>>(`${API}/users`, { params: toParams(p) }); }
  createUser(body: unknown) { return this.http.post<User>(`${API}/users`, body); }
  updateUser(id: number, body: unknown) { return this.http.put<User>(`${API}/users/${id}`, body); }
  resetPassword(id: number, newPassword: string) {
    return this.http.post<void>(`${API}/users/${id}/reset-password`, { newPassword });
  }

  // Clientes
  customers(p: Params) { return this.http.get<Page<CustomerListItem>>(`${API}/customers`, { params: toParams(p) }); }
  customer(id: number) { return this.http.get<Customer>(`${API}/customers/${id}`); }
  createCustomer(body: unknown) { return this.http.post<Customer>(`${API}/customers`, body); }
  updateCustomer(id: number, body: unknown) { return this.http.put<Customer>(`${API}/customers/${id}`, body); }
  setCustomerActive(id: number, active: boolean) {
    return this.http.post<Customer>(`${API}/customers/${id}/${active ? 'activate' : 'deactivate'}`, {});
  }
  balance(id: number) { return this.http.get<CustomerBalance>(`${API}/customers/${id}/balance`); }
  statement(id: number) { return this.http.get<DebtStatement>(`${API}/customers/${id}/statement`); }

  // Catalogo e estoque
  categories() { return this.http.get<Category[]>(`${API}/categories`); }
  createCategory(name: string) { return this.http.post<Category>(`${API}/categories`, { name }); }
  updateCategory(id: number, name: string, active: boolean) {
    return this.http.put<Category>(`${API}/categories/${id}`, { name, active });
  }
  products(p: Params) { return this.http.get<Page<Product>>(`${API}/products`, { params: toParams(p) }); }
  product(id: number) { return this.http.get<Product>(`${API}/products/${id}`); }
  createProduct(body: unknown) { return this.http.post<Product>(`${API}/products`, body); }
  updateProduct(id: number, body: unknown) { return this.http.put<Product>(`${API}/products/${id}`, body); }
  stockEntry(productId: number, quantity: number, reason: string | null) {
    return this.http.post<{ balanceAfter: number }>(`${API}/stock/entries`, { productId, quantity, reason });
  }
  stockAdjust(productId: number, delta: number, reason: string) {
    return this.http.post<{ balanceAfter: number }>(`${API}/stock/adjustments`, { productId, delta, reason });
  }
  movements(p: Params) { return this.http.get<Page<StockMovement>>(`${API}/stock/movements`, { params: toParams(p) }); }

  // Vendas
  sales(p: Params) { return this.http.get<Page<SaleSummary>>(`${API}/sales`, { params: toParams(p) }); }
  sale(id: number) { return this.http.get<SaleDetail>(`${API}/sales/${id}`); }
  createSale(body: SaleRequest, key: string) { return this.http.post<SaleDetail>(`${API}/sales`, body, idem(key)); }
  cancelSale(id: number, reason: string) { return this.http.post<SaleDetail>(`${API}/sales/${id}/cancel`, { reason }); }

  // Financeiro
  receivables(p: Params) { return this.http.get<Page<Installment>>(`${API}/receivables`, { params: toParams(p) }); }
  debtors(p: Params) { return this.http.get<Page<Debtor>>(`${API}/receivables/debtors`, { params: toParams(p) }); }
  payments(p: Params) { return this.http.get<Page<Payment>>(`${API}/payments`, { params: toParams(p) }); }
  registerPayment(body: { customerId: number; saleId: number | null; amount: number; method: PaymentMethod;
                          notes: string | null }, key: string): Observable<Payment> {
    return this.http.post<Payment>(`${API}/payments`, body, idem(key));
  }
  reversePayment(id: number, reason: string) { return this.http.post<Payment>(`${API}/payments/${id}/reverse`, { reason }); }

  // Despesas
  expenseCategories() { return this.http.get<Category[]>(`${API}/expenses/categories`); }
  expenses(p: Params) { return this.http.get<Page<Expense>>(`${API}/expenses`, { params: toParams(p) }); }
  createExpense(body: unknown, key: string) { return this.http.post<Expense>(`${API}/expenses`, body, idem(key)); }
  updateExpense(id: number, body: unknown) { return this.http.put<Expense>(`${API}/expenses/${id}`, body); }
  payExpense(id: number, paidDate: string, paymentMethod: string) {
    return this.http.post<Expense>(`${API}/expenses/${id}/pay`, { paidDate, paymentMethod });
  }
  cancelExpense(id: number, reason: string) { return this.http.post<Expense>(`${API}/expenses/${id}/cancel`, { reason }); }

  // Dashboard e relatorios
  dashboard(from: string, to: string) { return this.http.get<Dashboard>(`${API}/dashboard`, { params: toParams({ from, to }) }); }
  reports() { return this.http.get<ReportInfo[]>(`${API}/reports`); }
  report(type: string, from: string, to: string) {
    return this.http.get<ReportTable>(`${API}/reports/${type}`, { params: toParams({ from, to }) });
  }
  reportCsv(type: string, from: string, to: string) {
    return this.http.get(`${API}/reports/${type}/csv`, { params: toParams({ from, to }), responseType: 'blob' });
  }
}
