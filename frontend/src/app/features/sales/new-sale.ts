import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatAutocompleteModule, MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';

import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { CustomerListItem, PAYMENT_METHOD_LABELS, PaymentMethod, Product, SaleDetail } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { Notify } from '../../shared/notify';
import { StatusChip } from '../../shared/status-chip';
import { addDays, isoDate, newIdempotencyKey, parseMoney } from '../../shared/util';

interface CartItem { product: Product; quantity: number }
type PayMode = 'avista' | 'parcial' | 'fiado';

/**
 * Tela de venda. Os totais aqui sao apenas exibicao: o backend recalcula com os precos atuais
 * e recusa a venda se o total divergir do que o vendedor viu (expectedTotal).
 */
@Component({
  selector: 'app-new-sale',
  imports: [CurrencyPipe, ReactiveFormsModule, RouterLink, MatFormFieldModule, MatInputModule, MatAutocompleteModule,
    MatButtonModule, MatIconModule, MatButtonToggleModule, MatSelectModule, MatDatepickerModule, EmptyState, StatusChip],
  template: `
    <div class="page-header"><h1>Nova venda</h1></div>

    @if (done(); as d) {
      <div class="panel success">
        <mat-icon class="big">check_circle</mat-icon>
        <h2>Venda nº {{ d.summary.number }} registrada</h2>
        <p>Total {{ d.summary.total | currency }} · Pago {{ d.summary.paid | currency }} ·
          Em aberto <strong>{{ d.summary.remaining | currency }}</strong></p>
        <app-status [value]="d.summary.financialStatus" />
        <div class="actions-row">
          <button mat-flat-button (click)="reset()"><mat-icon>add</mat-icon> Nova venda</button>
          <a mat-stroked-button [routerLink]="['/vendas', d.summary.id]">Ver detalhes</a>
          @if (d.summary.customerId) {
            <a mat-stroked-button [routerLink]="['/clientes', d.summary.customerId]">Ver cliente</a>
          }
        </div>
      </div>
    } @else {
    <div class="layout">
      <div>
        <div class="panel">
          <h2>Cliente</h2>
          @if (customer(); as c) {
            <div class="selected">
              <mat-icon>person</mat-icon>
              <div><strong>{{ c.name }}</strong><div class="muted small">{{ c.phone ?? '' }}
                @if (c.balance > 0) { · <span class="danger-text">deve {{ c.balance | currency }}</span> }</div></div>
              <span class="spacer"></span>
              <button mat-button (click)="customer.set(null)">Trocar</button>
            </div>
          } @else {
            <mat-form-field class="full">
              <mat-label>Buscar cliente (opcional para venda à vista)</mat-label>
              <mat-icon matPrefix>person_search</mat-icon>
              <input matInput [formControl]="customerQ" [matAutocomplete]="custAuto" />
              <mat-autocomplete #custAuto="matAutocomplete" (optionSelected)="pickCustomer($event)">
                @for (c of customerOptions(); track c.id) {
                  <mat-option [value]="c">{{ c.name }} <span class="muted small">{{ c.phone }}</span></mat-option>
                }
              </mat-autocomplete>
            </mat-form-field>
          }
        </div>

        <div class="panel">
          <h2>Produtos</h2>
          <mat-form-field class="full">
            <mat-label>Nome, SKU ou código de barras (Enter adiciona)</mat-label>
            <mat-icon matPrefix>qr_code_scanner</mat-icon>
            <input matInput [formControl]="productQ" [matAutocomplete]="prodAuto" (keydown.enter)="addFirst($event)" />
            <mat-autocomplete #prodAuto="matAutocomplete" (optionSelected)="pickProduct($event)">
              @for (p of productOptions(); track p.id) {
                <mat-option [value]="p" [disabled]="p.stockQuantity === 0">
                  {{ p.name }} @if (p.size || p.color) { ({{ p.size }} {{ p.color }}) }
                  <span class="muted small">· {{ p.sku }} · {{ p.salePrice | currency }} · estoque {{ p.stockQuantity }}</span>
                </mat-option>
              }
            </mat-autocomplete>
          </mat-form-field>

          @if (cart().length) {
            <table class="cart">
              <tr><th>Produto</th><th class="num">Preço</th><th class="qty">Qtd.</th><th class="num">Subtotal</th><th></th></tr>
              @for (i of cart(); track i.product.id) {
                <tr>
                  <td>{{ i.product.name }}<div class="muted small">{{ i.product.sku }} · disponível {{ i.product.stockQuantity }}</div></td>
                  <td class="num">{{ i.product.salePrice | currency }}</td>
                  <td class="qty">
                    <button mat-icon-button (click)="setQty(i, i.quantity - 1)" aria-label="Diminuir"><mat-icon>remove</mat-icon></button>
                    <input type="number" min="1" [max]="i.product.stockQuantity" [value]="i.quantity"
                           (change)="setQty(i, +$any($event.target).value)" aria-label="Quantidade" />
                    <button mat-icon-button (click)="setQty(i, i.quantity + 1)" aria-label="Aumentar"><mat-icon>add</mat-icon></button>
                  </td>
                  <td class="num">{{ lineTotal(i) | currency }}</td>
                  <td><button mat-icon-button (click)="remove(i)" aria-label="Remover"><mat-icon>delete</mat-icon></button></td>
                </tr>
              }
            </table>
          } @else {
            <app-empty icon="shopping_cart" title="Nenhum produto adicionado" hint="Busque pelo nome, SKU ou leia o código de barras." />
          }
        </div>
      </div>

      <div class="panel summary">
        <h2>Pagamento</h2>
        <div class="line"><span>Subtotal</span><span>{{ subtotal() | currency }}</span></div>
        <mat-form-field class="full">
          <mat-label>Desconto (R$)</mat-label>
          <input matInput [formControl]="discount" inputmode="decimal" placeholder="0,00" />
          @if (!auth.isAdmin()) { <mat-hint>Limite do vendedor definido pela loja</mat-hint> }
        </mat-form-field>
        <div class="line total"><span>Total</span><span>{{ total() | currency }}</span></div>

        <mat-button-toggle-group [value]="mode()" (change)="setMode($event.value)" class="modes">
          <mat-button-toggle value="avista">À vista</mat-button-toggle>
          <mat-button-toggle value="parcial">Parcial</mat-button-toggle>
          <mat-button-toggle value="fiado">Fiado</mat-button-toggle>
        </mat-button-toggle-group>

        @if (mode() !== 'fiado') {
          <mat-form-field class="full">
            <mat-label>Forma de pagamento</mat-label>
            <mat-select [formControl]="method">
              @for (m of methods; track m) { <mat-option [value]="m">{{ labels[m] }}</mat-option> }
            </mat-select>
          </mat-form-field>
        }
        @if (mode() === 'parcial') {
          <mat-form-field class="full">
            <mat-label>Valor pago agora (R$)</mat-label>
            <input matInput [formControl]="paidNow" inputmode="decimal" />
          </mat-form-field>
        }
        @if (remaining() > 0) {
          <div class="line"><span>Restante a receber</span><strong class="danger-text">{{ remaining() | currency }}</strong></div>
          <div class="two">
            <mat-form-field>
              <mat-label>Parcelas</mat-label>
              <mat-select [formControl]="installments">
                @for (n of installmentOptions; track n) { <mat-option [value]="n">{{ n }}x</mat-option> }
              </mat-select>
            </mat-form-field>
            <mat-form-field>
              <mat-label>1º vencimento</mat-label>
              <input matInput [matDatepicker]="dp" [formControl]="firstDue" [min]="today" />
              <mat-datepicker-toggle matSuffix [for]="dp" />
              <mat-datepicker #dp />
            </mat-form-field>
          </div>
          @if (!customer()) { <div class="warn-box">Selecione o cliente para registrar saldo pendente.</div> }
        }
        @if (error()) { <div class="error-box" role="alert">{{ error() }}</div> }
        <button mat-flat-button class="confirm" (click)="confirm()" [disabled]="saving() || !cart().length">
          <mat-icon>check</mat-icon> Confirmar venda {{ total() | currency }}
        </button>
      </div>
    </div>
    }
  `,
  styles: `
    .layout { display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: 16px; align-items: start; }
    @media (max-width: 959px) { .layout { grid-template-columns: 1fr; } }
    .full { width: 100%; }
    .small { font-size: 12px; }
    .selected { display: flex; align-items: center; gap: 10px; }
    table.cart { width: 100%; border-collapse: collapse; }
    table.cart th { text-align: left; color: var(--muted); font-weight: 500; font-size: 13px; padding: 6px; }
    table.cart td { padding: 6px; border-top: 1px solid var(--border); vertical-align: middle; }
    .qty { white-space: nowrap; text-align: center; }
    .qty input { width: 52px; text-align: center; padding: 6px; border: 1px solid var(--border); border-radius: 6px; font: inherit; }
    .summary { position: sticky; top: 76px; }
    .line { display: flex; justify-content: space-between; margin: 6px 0 10px; }
    .line.total { font-size: 22px; font-weight: 600; border-top: 1px solid var(--border); padding-top: 10px; }
    .modes { width: 100%; margin-bottom: 12px; }
    .modes mat-button-toggle { flex: 1; }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
    .confirm { width: 100%; height: 48px; font-size: 16px; margin-top: 8px; }
    .warn-box { background: var(--warn-bg); color: var(--warn); padding: 8px 10px; border-radius: 8px; font-size: 13px; }
    .error-box { background: var(--danger-bg); color: var(--danger); padding: 8px 10px; border-radius: 8px; margin-top: 8px; }
    .success { text-align: center; padding: 32px; }
    .success .big { font-size: 48px; width: 48px; height: 48px; color: var(--ok); }
    .actions-row { display: flex; gap: 8px; justify-content: center; margin-top: 16px; flex-wrap: wrap; }
  `,
})
export class NewSalePage {
  auth = inject(Auth);
  private api = inject(Api);
  private notify = inject(Notify);
  private router = inject(Router);
  labels = PAYMENT_METHOD_LABELS;
  methods = Object.keys(PAYMENT_METHOD_LABELS) as PaymentMethod[];
  installmentOptions = Array.from({ length: 12 }, (_, i) => i + 1);
  today = new Date();

  customerQ = new FormControl<string | CustomerListItem>('', { nonNullable: true });
  productQ = new FormControl<string | Product>('', { nonNullable: true });
  discount = new FormControl('', { nonNullable: true });
  paidNow = new FormControl('', { nonNullable: true });
  method = new FormControl<PaymentMethod>('PIX', { nonNullable: true });
  installments = new FormControl(1, { nonNullable: true });
  firstDue = new FormControl<Date>(addDays(new Date(), 30), { nonNullable: true });

  customer = signal<CustomerListItem | null>(null);
  customerOptions = signal<CustomerListItem[]>([]);
  productOptions = signal<Product[]>([]);
  cart = signal<CartItem[]>([]);
  mode = signal<PayMode>('avista');
  saving = signal(false);
  error = signal<string | null>(null);
  done = signal<SaleDetail | null>(null);
  private discountValue = signal(0);
  private paidValue = signal(0);
  private key = newIdempotencyKey();

  // Exibicao em centavos (inteiros) para evitar erro de ponto flutuante.
  subtotal = computed(() => this.cart().reduce((acc, i) => acc + Math.round(i.product.salePrice * 100) * i.quantity, 0) / 100);
  total = computed(() => Math.max(0, Math.round((this.subtotal() - this.discountValue()) * 100) / 100));
  paid = computed(() => this.mode() === 'avista' ? this.total() : this.mode() === 'fiado' ? 0 : Math.min(this.paidValue(), this.total()));
  remaining = computed(() => Math.round((this.total() - this.paid()) * 100) / 100);

  constructor() {
    const route = inject(ActivatedRoute);
    const preset = Number(route.snapshot.queryParamMap.get('cliente'));
    if (preset) {
      this.api.customer(preset).subscribe((c) => this.api.balance(c.id).subscribe((b) =>
        this.customer.set({ id: c.id, name: c.name, phone: c.phone, email: c.email, active: c.active,
          balance: b.balance, overdueAmount: b.overdueAmount })));
    }
    this.customerQ.valueChanges.pipe(debounceTime(250), distinctUntilChanged(),
      switchMap((q) => typeof q === 'string' && q.trim().length >= 2
        ? this.api.customers({ q, active: true, size: 8 }) : of(null)), takeUntilDestroyed())
      .subscribe((p) => this.customerOptions.set(p?.content ?? []));
    this.productQ.valueChanges.pipe(debounceTime(200), distinctUntilChanged(),
      switchMap((q) => typeof q === 'string' && q.trim().length >= 2
        ? this.api.products({ q, active: true, size: 10 }) : of(null)), takeUntilDestroyed())
      .subscribe((p) => this.productOptions.set(p?.content ?? []));
    this.discount.valueChanges.pipe(takeUntilDestroyed()).subscribe((v) => this.discountValue.set(parseMoney(v) ?? 0));
    this.paidNow.valueChanges.pipe(takeUntilDestroyed()).subscribe((v) => this.paidValue.set(parseMoney(v) ?? 0));
  }

  pickCustomer(e: MatAutocompleteSelectedEvent): void {
    this.customer.set(e.option.value);
    this.customerQ.setValue('');
  }

  pickProduct(e: MatAutocompleteSelectedEvent): void {
    this.add(e.option.value);
  }

  /** Enter com leitor de codigo de barras: adiciona a primeira correspondencia exata (ou unica). */
  addFirst(e: Event): void {
    const q = this.productQ.value;
    if (typeof q !== 'string' || !q.trim()) {
      return;
    }
    e.preventDefault();
    this.api.products({ q: q.trim(), active: true, size: 5 }).subscribe((p) => {
      const exact = p.content.find((x) => x.barcode === q.trim() || x.sku.toLowerCase() === q.trim().toLowerCase());
      const pick = exact ?? (p.content.length === 1 ? p.content[0] : null);
      if (pick) {
        this.add(pick);
      } else {
        this.notify.error(p.content.length ? 'Mais de um produto encontrado: escolha na lista.' : 'Produto não encontrado.');
      }
    });
  }

  private add(p: Product): void {
    this.productQ.setValue('');
    this.productOptions.set([]);
    if (p.stockQuantity <= 0) {
      this.notify.error(`${p.name} está sem estoque.`);
      return;
    }
    const existing = this.cart().find((i) => i.product.id === p.id);
    if (existing) {
      this.setQty(existing, existing.quantity + 1);
    } else {
      this.cart.update((c) => [...c, { product: p, quantity: 1 }]);
    }
  }

  setQty(item: CartItem, q: number): void {
    if (!Number.isFinite(q) || q < 1) {
      return;
    }
    if (q > item.product.stockQuantity) {
      this.notify.error(`Estoque disponível de ${item.product.name}: ${item.product.stockQuantity}.`);
      q = item.product.stockQuantity;
    }
    this.cart.update((c) => c.map((i) => (i.product.id === item.product.id ? { ...i, quantity: Math.floor(q) } : i)));
  }

  remove(item: CartItem): void {
    this.cart.update((c) => c.filter((i) => i.product.id !== item.product.id));
  }

  lineTotal(i: CartItem): number {
    return (Math.round(i.product.salePrice * 100) * i.quantity) / 100;
  }

  setMode(m: PayMode): void {
    this.mode.set(m);
  }

  confirm(): void {
    this.error.set(null);
    if (this.discountValue() > this.subtotal()) {
      this.error.set('O desconto não pode ser maior que o subtotal.');
      return;
    }
    if (this.remaining() > 0 && !this.customer()) {
      this.error.set('Selecione o cliente para registrar uma venda com saldo pendente.');
      return;
    }
    if (this.mode() === 'parcial' && (this.paidValue() <= 0 || this.paidValue() >= this.total())) {
      this.error.set('No pagamento parcial, informe um valor maior que zero e menor que o total.');
      return;
    }
    this.saving.set(true);
    this.api.createSale({
      customerId: this.customer()?.id ?? null,
      items: this.cart().map((i) => ({ productId: i.product.id, quantity: i.quantity })),
      discount: this.discountValue(),
      paidNow: this.paid(),
      paymentMethod: this.paid() > 0 ? this.method.value : null,
      installments: this.installments.value,
      firstDueDate: this.remaining() > 0 ? isoDate(this.firstDue.value) : null,
      expectedTotal: this.total(),
      notes: null,
    }, this.key).subscribe({
      next: (sale) => {
        this.saving.set(false);
        this.done.set(sale);
        this.notify.success(`Venda nº ${sale.summary.number} registrada.`);
      },
      error: (e) => {
        this.saving.set(false);
        if (e?.error?.code === 'TOTAL_DIVERGENTE' || e?.error?.code === 'ESTOQUE_INSUFICIENTE') {
          this.refreshCart();
        }
      },
    });
  }

  /** Atualiza precos e estoques dos itens apos o backend recusar por divergencia. */
  private refreshCart(): void {
    for (const item of this.cart()) {
      this.api.product(item.product.id).subscribe((p) =>
        this.cart.update((c) => c.map((i) => (i.product.id === p.id ? { ...i, product: p } : i))));
    }
  }

  reset(): void {
    this.key = newIdempotencyKey();
    this.cart.set([]);
    this.customer.set(null);
    this.discount.setValue('');
    this.paidNow.setValue('');
    this.installments.setValue(1);
    this.firstDue.setValue(addDays(new Date(), 30));
    this.mode.set('avista');
    this.done.set(null);
    this.router.navigate(['/vendas/nova']);
  }
}
