import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-empty',
  imports: [MatIconModule],
  template: `
    <div class="empty">
      <mat-icon>{{ icon() }}</mat-icon>
      <p class="title">{{ title() }}</p>
      @if (hint()) { <p class="hint">{{ hint() }}</p> }
      <ng-content />
    </div>
  `,
  styles: `
    .empty { text-align: center; padding: 40px 16px; color: var(--muted); }
    .empty mat-icon { font-size: 40px; width: 40px; height: 40px; opacity: .6; }
    .title { font-weight: 500; color: var(--text); margin: 8px 0 4px; }
    .hint { margin: 0 0 12px; }
  `,
})
export class EmptyState {
  icon = input('inbox');
  title = input.required<string>();
  hint = input<string>();
}
