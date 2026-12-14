import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { debounceTime, merge } from 'rxjs';

import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { Category, Page, Product } from '../../core/models';
import { EmptyState } from '../../shared/empty-state';
import { StockDialog } from '../stock/stock-dialog';
import { ProductFormDialog } from './product-form';

@Component({
  selector: 'app-product-list',
  imports: [CurrencyPipe, ReactiveFormsModule, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatInputModule,
    MatSelectModule, MatButtonModule, MatIconModule, MatProgressBarModule, EmptyState],
  template: `
    <div class="page-header">
      <h1>Produtos</h1>
      @if (auth.isAdmin()) {
        <div class="actions"><button mat-flat-button (click)="edit(null)"><mat-icon>add</mat-icon> Novo produto</button></div>
      }
    </div>
    <div class="filters">
      <mat-form-field class="grow"><mat-label>Buscar por nome, SKU, marca ou código de barras</mat-label>
        <mat-icon matPrefix>search</mat-icon><input matInput [formControl]="q" /></mat-form-field>
      <mat-form-field><mat-label>Categoria</mat-label>
        <mat-select [formControl]="categoryId">
          <mat-option [value]="null">Todas</mat-option>
          @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>Estoque</mat-label>
        <mat-select [formControl]="stock">
          <mat-option [value]="null">Todos</mat-option>
          <mat-option value="BAIXO">Abaixo do mínimo</mat-option>
          <mat-option value="SEM_ESTOQUE">Sem estoque</mat-option>
          <mat-option value="DISPONIVEL">Disponível</mat-option>
        </mat-select></mat-form-field>
      <mat-form-field><mat-label>Situação</mat-label>
        <mat-select [formControl]="active">
          <mat-option [value]="true">Ativos</mat-option><mat-option [value]="false">Inativos</mat-option>
          <mat-option [value]="null">Todos</mat-option>
        </mat-select></mat-form-field>
    </div>
    @if (loading()) { <mat-progress-bar mode="indeterminate" class="loading-bar" /> }
    <div class="table-wrap">
      <table mat-table [dataSource]="page()?.content ?? []">
        <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>Produto</th>
          <td mat-cell *matCellDef="let p">{{ p.name }} @if (p.size || p.color) { <span class="muted">({{ p.size }} {{ p.color }})</span> }
            <div class="muted small">{{ p.sku }} · {{ p.categoryName }} @if (!p.active) { · inativo }</div></td></ng-container>
        <ng-container matColumnDef="cost"><th mat-header-cell *matHeaderCellDef class="num">Custo</th>
          <td mat-cell *matCellDef="let p" class="num">{{ p.costPrice | currency }}</td></ng-container>
        <ng-container matColumnDef="price"><th mat-header-cell *matHeaderCellDef class="num">Preço</th>
          <td mat-cell *matCellDef="let p" class="num">{{ p.salePrice | currency }}</td></ng-container>
        <ng-container matColumnDef="stock"><th mat-header-cell *matHeaderCellDef class="num">Estoque</th>
          <td mat-cell *matCellDef="let p" class="num">
            @if (p.stockQuantity === 0) { <span class="chip chip-danger">Sem estoque</span> }
            @else if (p.lowStock) { <span class="chip chip-warn">{{ p.stockQuantity }} (mín. {{ p.minStock }})</span> }
            @else { {{ p.stockQuantity }} }
          </td></ng-container>
        <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
          <td mat-cell *matCellDef="let p" class="num">
            @if (auth.isAdmin()) {
              <button mat-button (click)="stockDialog(p)"><mat-icon>add_box</mat-icon> Estoque</button>
              <button mat-icon-button (click)="edit(p)" aria-label="Editar"><mat-icon>edit</mat-icon></button>
            }
          </td></ng-container>
        <tr mat-header-row *matHeaderRowDef="cols()"></tr>
        <tr mat-row *matRowDef="let r; columns: cols()"></tr>
      </table>
      @if (!loading() && page()?.content?.length === 0) { <app-empty icon="inventory_2" title="Nenhum produto encontrado" /> }
      <mat-paginator [length]="page()?.totalElements ?? 0" [pageSize]="20" [pageIndex]="pageIndex" (page)="onPage($event)" />
    </div>
  `,
  styles: `.small { font-size: 12px; }`,
})
export class ProductListPage {
  auth = inject(Auth);
  private api = inject(Api);
  private dialog = inject(MatDialog);
  q = new FormControl('', { nonNullable: true });
  categoryId = new FormControl<number | null>(null);
  stock = new FormControl<string | null>(null);
  active = new FormControl<boolean | null>(true);
  categories = signal<Category[]>([]);
  page = signal<Page<Product> | null>(null);
  loading = signal(false);
  pageIndex = 0;
  cols = signal(this.auth.isAdmin() ? ['name', 'cost', 'price', 'stock', 'actions'] : ['name', 'price', 'stock']);

  constructor() {
    this.api.categories().subscribe((c) => this.categories.set(c));
    merge(this.q.valueChanges.pipe(debounceTime(300)), this.categoryId.valueChanges, this.stock.valueChanges,
      this.active.valueChanges).pipe(takeUntilDestroyed()).subscribe(() => { this.pageIndex = 0; this.load(); });
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.products({ q: this.q.value, categoryId: this.categoryId.value, stock: this.stock.value,
      active: this.active.value, page: this.pageIndex, size: 20 })
      .subscribe({ next: (p) => { this.page.set(p); this.loading.set(false); }, error: () => this.loading.set(false) });
  }

  onPage(e: PageEvent): void {
    this.pageIndex = e.pageIndex;
    this.load();
  }

  edit(p: Product | null): void {
    this.dialog.open(ProductFormDialog, { data: { product: p, categories: this.categories() }, width: '760px', maxWidth: '95vw' })
      .afterClosed().subscribe((r) => r && this.load());
  }

  stockDialog(p: Product): void {
    this.dialog.open(StockDialog, { data: p, width: '440px', maxWidth: '95vw' }).afterClosed()
      .subscribe((r) => r && this.load());
  }
}
