import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, input, signal } from '@angular/core';

export interface DailyPoint { date: string; revenue: number; received: number }

/**
 * Barras agrupadas por dia: faturamento x recebimentos (mesma unidade, um unico eixo).
 * Paleta da marca validada (terracota #A0522D / rosa #D9709A): contraste >= 3:1, daltonismo e croma OK;
 * alem disso ha legenda, tooltip por barra e visao em tabela.
 */
@Component({
  selector: 'app-daily-chart',
  imports: [CurrencyPipe, DatePipe],
  template: `
    <div class="head">
      <div class="legend">
        <span><i class="sw rev"></i>Faturamento</span>
        <span><i class="sw rec"></i>Recebimentos</span>
      </div>
      <button type="button" class="link" (click)="table.set(!table())">{{ table() ? 'Ver gráfico' : 'Ver tabela' }}</button>
    </div>
    @if (!table()) {
      <div class="chart" (mouseleave)="hover.set(null)">
        <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" preserveAspectRatio="none" role="img"
             aria-label="Faturamento e recebimentos por dia">
          @for (t of ticks(); track t.y) {
            <line [attr.x1]="0" [attr.x2]="W" [attr.y1]="t.y" [attr.y2]="t.y" class="grid" />
          }
          @for (b of bars(); track b.i) {
            <rect [attr.x]="b.x" [attr.y]="0" [attr.width]="b.slot" [attr.height]="H" fill="transparent"
                  (mouseenter)="hover.set(b.i)" />
            <path [attr.d]="bar(b.x + b.pad, b.w, b.revH)" class="rev-bar" (mouseenter)="hover.set(b.i)" />
            <path [attr.d]="bar(b.x + b.pad + b.w + 2, b.w, b.recH)" class="rec-bar" (mouseenter)="hover.set(b.i)" />
          }
        </svg>
        <div class="ticks">
          @for (t of ticks(); track t.y) { <span [style.top.px]="t.y">{{ t.v | currency: 'BRL' : 'symbol' : '1.0-0' }}</span> }
        </div>
        @if (hover() !== null) {
          @let p = data()[hover()!];
          <div class="tip" [style.left.%]="((hover()! + 0.5) / data().length) * 100">
            <strong>{{ p.date | date: 'dd/MM' }}</strong>
            <div><i class="sw rev"></i>Faturamento {{ p.revenue | currency }}</div>
            <div><i class="sw rec"></i>Recebido {{ p.received | currency }}</div>
          </div>
        }
        <div class="xlabels">
          <span>{{ data()[0]?.date | date: 'dd/MM' }}</span>
          <span>{{ data()[data().length - 1]?.date | date: 'dd/MM' }}</span>
        </div>
      </div>
    } @else {
      <div class="tbl">
        <table>
          <tr><th>Dia</th><th class="num">Faturamento</th><th class="num">Recebimentos</th></tr>
          @for (p of data(); track p.date) {
            <tr><td>{{ p.date | date: 'dd/MM/yyyy' }}</td><td class="num">{{ p.revenue | currency }}</td>
              <td class="num">{{ p.received | currency }}</td></tr>
          }
        </table>
      </div>
    }
  `,
  styles: `
    .head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
    .legend { display: flex; gap: 16px; font-size: 13px; color: var(--text); }
    .sw { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin-right: 6px; }
    .sw.rev { background: #a0522d; } .sw.rec { background: #d9709a; }
    .link { background: none; border: none; color: var(--rose-deep); font-weight: 600; cursor: pointer; font: inherit; font-size: 13px; }
    .chart { position: relative; height: 220px; padding-left: 64px; }
    svg { width: 100%; height: 200px; display: block; overflow: visible; }
    .grid { stroke: #f3e4ea; stroke-width: 1; vector-effect: non-scaling-stroke; }
    .rev-bar { fill: #a0522d; } .rec-bar { fill: #d9709a; }
    .ticks span { position: absolute; left: 0; width: 58px; text-align: right; font-size: 11px; color: var(--muted); transform: translateY(-50%); }
    .xlabels { display: flex; justify-content: space-between; font-size: 11px; color: var(--muted); }
    .tip { position: absolute; top: 8px; transform: translateX(-50%); background: #fff; border: 1px solid var(--border);
           border-radius: 8px; padding: 6px 10px; font-size: 12px; pointer-events: none; white-space: nowrap;
           box-shadow: 0 4px 12px rgba(115,61,38,.14); margin-left: 32px; }
    .tbl { max-height: 240px; overflow: auto; }
    .tbl table { width: 100%; border-collapse: collapse; font-size: 13px; }
    .tbl th { text-align: left; color: var(--muted); font-weight: 500; } .tbl td, .tbl th { padding: 4px 6px; border-bottom: 1px solid var(--border); }
  `,
})
export class DailyChart {
  data = input.required<DailyPoint[]>();
  W = 600;
  H = 200;
  table = signal(false);
  hover = signal<number | null>(null);

  private max = computed(() => {
    const m = Math.max(1, ...this.data().flatMap((d) => [d.revenue, d.received]));
    const pow = Math.pow(10, Math.floor(Math.log10(m)));
    return Math.ceil(m / pow) * pow;
  });

  ticks = computed(() => [0, 0.5, 1].map((f) => ({ v: this.max() * f, y: this.H - this.H * f })));

  bars = computed(() => {
    const n = this.data().length || 1;
    const slot = this.W / n;
    const pad = Math.min(slot * 0.15, 8);
    const w = Math.max((slot - pad * 2 - 2) / 2, 1);
    return this.data().map((d, i) => ({
      i, x: i * slot, slot, pad, w,
      revH: (d.revenue / this.max()) * this.H,
      recH: (d.received / this.max()) * this.H,
    }));
  });

  /** Barra ancorada na base, com cantos superiores arredondados (ate 4px). */
  bar(x: number, w: number, h: number): string {
    if (h <= 0) {
      return '';
    }
    const r = Math.min(4, w / 2, h);
    const y = this.H - h;
    return `M${x},${this.H} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${this.H} Z`;
  }
}
