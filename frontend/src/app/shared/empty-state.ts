import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-empty',
  imports: [MatIconModule],
  template: `
    <div class="empty">
      <span class="bubble" aria-hidden="true"><mat-icon>{{ icon() }}</mat-icon></span>
      <p class="title">{{ title() }}</p>
      @if (hint()) { <p class="hint">{{ hint() }}</p> }
      <ng-content />
    </div>
  `,
  styles: `
    .empty { display: flex; flex-direction: column; align-items: center; text-align: center; padding: 40px 16px; color: var(--muted); }
    .bubble { display: grid; place-items: center; width: 72px; height: 72px; border-radius: 50%;
              background: radial-gradient(circle at 30% 30%, #fdeef3, var(--blush)); color: var(--brand); }
    .bubble mat-icon { font-size: 34px; width: 34px; height: 34px; }
    .title { font-family: var(--font-display); font-size: 21px; font-weight: 600; color: var(--brand); margin: 14px 0 4px; }
    .hint { margin: 0 0 14px; max-width: 360px; }
  `,
})
export class EmptyState {
  icon = input('inbox');
  title = input.required<string>();
  hint = input<string>();
}
