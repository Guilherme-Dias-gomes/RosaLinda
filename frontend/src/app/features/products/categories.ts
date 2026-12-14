import { Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { Api } from '../../core/api';
import { Category } from '../../core/models';
import { Notify } from '../../shared/notify';

@Component({
  selector: 'app-categories',
  imports: [ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatSlideToggleModule],
  template: `
    <div class="page-header"><h1>Categorias de produtos</h1></div>
    <div class="panel">
      <form class="filters" (ngSubmit)="add()">
        <mat-form-field class="grow"><mat-label>Nova categoria</mat-label><input matInput [formControl]="name" maxlength="80" /></mat-form-field>
        <button mat-flat-button type="submit"><mat-icon>add</mat-icon> Adicionar</button>
      </form>
      @for (c of categories(); track c.id) {
        <div class="row">
          @if (editing() === c.id) {
            <input class="inline" [value]="c.name" #n (keydown.enter)="rename(c, n.value)" />
            <button mat-button (click)="rename(c, n.value)">Salvar</button>
          } @else {
            <span [class.muted]="!c.active">{{ c.name }}</span>
            <button mat-icon-button (click)="editing.set(c.id)" aria-label="Renomear"><mat-icon>edit</mat-icon></button>
          }
          <span class="spacer"></span>
          <mat-slide-toggle [checked]="c.active" (change)="toggle(c, $event.checked)">Ativa</mat-slide-toggle>
        </div>
      }
    </div>
  `,
  styles: `.row { display: flex; align-items: center; gap: 8px; padding: 6px 0; border-top: 1px solid var(--border); }
           .inline { font: inherit; padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; }`,
})
export class CategoriesPage {
  private api = inject(Api);
  private notify = inject(Notify);
  categories = signal<Category[]>([]);
  editing = signal<number | null>(null);
  name = new FormControl('', { nonNullable: true, validators: Validators.required });

  constructor() {
    this.load();
  }

  load(): void {
    this.api.categories().subscribe((c) => this.categories.set(c));
  }

  add(): void {
    if (!this.name.value.trim()) {
      return;
    }
    this.api.createCategory(this.name.value.trim()).subscribe(() => {
      this.name.setValue('');
      this.notify.success('Categoria criada.');
      this.load();
    });
  }

  rename(c: Category, name: string): void {
    this.api.updateCategory(c.id, name, c.active).subscribe(() => { this.editing.set(null); this.load(); });
  }

  toggle(c: Category, active: boolean): void {
    this.api.updateCategory(c.id, c.name, active).subscribe(() => this.load());
  }
}
