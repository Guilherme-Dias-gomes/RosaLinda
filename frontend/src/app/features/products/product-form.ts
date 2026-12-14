import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { Api } from '../../core/api';
import { Category, Product } from '../../core/models';
import { Notify } from '../../shared/notify';
import { parseMoney } from '../../shared/util';

/** Cadastro de produto. Estoque inicial so na criacao; depois, apenas por entradas/ajustes. */
@Component({
  selector: 'app-product-form',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatSlideToggleModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>{{ data.product ? 'Editar produto' : 'Novo produto' }}</h2>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-dialog-content>
        <div class="form-grid">
          <mat-form-field class="span-2"><mat-label>Nome</mat-label><input matInput formControlName="name" maxlength="160" /></mat-form-field>
          <mat-form-field><mat-label>SKU / código interno</mat-label><input matInput formControlName="sku" maxlength="60" /></mat-form-field>
          <mat-form-field><mat-label>Código de barras</mat-label><input matInput formControlName="barcode" maxlength="60" /></mat-form-field>
          <mat-form-field><mat-label>Categoria</mat-label>
            <mat-select formControlName="categoryId">
              @for (c of data.categories; track c.id) { <mat-option [value]="c.id" [disabled]="!c.active">{{ c.name }}</mat-option> }
            </mat-select></mat-form-field>
          <mat-form-field><mat-label>Marca</mat-label><input matInput formControlName="brand" maxlength="80" /></mat-form-field>
          <mat-form-field><mat-label>Preço de custo (R$)</mat-label><input matInput formControlName="costPrice" inputmode="decimal" /></mat-form-field>
          <mat-form-field><mat-label>Preço de venda (R$)</mat-label><input matInput formControlName="salePrice" inputmode="decimal" /></mat-form-field>
          <mat-form-field><mat-label>Estoque mínimo</mat-label><input matInput type="number" min="0" formControlName="minStock" /></mat-form-field>
          @if (!data.product) {
            <mat-form-field><mat-label>Estoque inicial</mat-label><input matInput type="number" min="0" formControlName="initialStock" /></mat-form-field>
          }
          <mat-form-field><mat-label>Grupo de variação</mat-label><input matInput formControlName="variationGroup" maxlength="60" placeholder="Ex.: CAMISETA-BASICA" /></mat-form-field>
          <mat-form-field><mat-label>Tamanho</mat-label><input matInput formControlName="size" maxlength="20" /></mat-form-field>
          <mat-form-field><mat-label>Cor</mat-label><input matInput formControlName="color" maxlength="40" /></mat-form-field>
          <mat-form-field class="span-2"><mat-label>Descrição</mat-label><textarea matInput formControlName="description" rows="2" maxlength="1000"></textarea></mat-form-field>
          @if (data.product) { <mat-slide-toggle formControlName="active">Produto ativo</mat-slide-toggle> }
        </div>
        <p class="muted small">Roupas com tamanhos e cores: cadastre um SKU para cada combinação vendável, usando o mesmo grupo de variação.</p>
        @if (error()) { <p class="danger-text">{{ error() }}</p> }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="saving()">Salvar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `.small { font-size: 12px; }`,
})
export class ProductFormDialog {
  data = inject<{ product: Product | null; categories: Category[] }>(MAT_DIALOG_DATA);
  private api = inject(Api);
  private notify = inject(Notify);
  private ref = inject(MatDialogRef<ProductFormDialog>);
  saving = signal(false);
  error = signal<string | null>(null);
  private p = this.data.product;
  form = inject(FormBuilder).nonNullable.group({
    name: [this.p?.name ?? '', Validators.required],
    sku: [this.p?.sku ?? '', Validators.required],
    barcode: [this.p?.barcode ?? ''],
    categoryId: [this.p?.categoryId ?? (null as unknown as number), Validators.required],
    brand: [this.p?.brand ?? ''],
    costPrice: [this.p?.costPrice != null ? String(this.p.costPrice).replace('.', ',') : '', Validators.required],
    salePrice: [this.p ? String(this.p.salePrice).replace('.', ',') : '', Validators.required],
    minStock: [this.p?.minStock ?? 1, [Validators.required, Validators.min(0)]],
    initialStock: [0, Validators.min(0)],
    variationGroup: [this.p?.variationGroup ?? ''],
    size: [this.p?.size ?? ''],
    color: [this.p?.color ?? ''],
    description: [this.p?.description ?? ''],
    active: [this.p?.active ?? true],
  });

  save(): void {
    const v = this.form.getRawValue();
    const cost = parseMoney(v.costPrice);
    const price = parseMoney(v.salePrice);
    if (this.form.invalid || cost === null || price === null || cost < 0 || price < 0) {
      this.form.markAllAsTouched();
      this.error.set('Preencha os campos obrigatórios com valores válidos.');
      return;
    }
    this.error.set(null);
    this.saving.set(true);
    const body = { ...v, costPrice: cost, salePrice: price };
    const req = this.p ? this.api.updateProduct(this.p.id, body) : this.api.createProduct(body);
    req.subscribe({
      next: (r) => { this.notify.success('Produto salvo.'); this.ref.close(r); },
      error: () => this.saving.set(false),
    });
  }
}
