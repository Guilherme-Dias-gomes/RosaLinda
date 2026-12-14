import { Component, computed, input } from '@angular/core';

const LABELS: Record<string, [string, string]> = {
  PAGA: ['Paga', 'ok'],
  PARCIAL: ['Parcialmente paga', 'warn'],
  PENDENTE: ['Pendente', 'warn'],
  CANCELADA: ['Cancelada', 'muted'],
  CONFIRMED: ['Confirmado', 'ok'],
  REVERSED: ['Estornado', 'muted'],
  CANCELLED: ['Cancelada', 'muted'],
  VENCIDA: ['Vencida', 'danger'],
  A_VENCER: ['A vencer', 'info'],
  ATIVO: ['Ativo', 'ok'],
  INATIVO: ['Inativo', 'muted'],
  ADMIN: ['Administrador', 'info'],
  VENDEDOR: ['Vendedor', 'muted'],
};

@Component({
  selector: 'app-status',
  template: `<span class="chip" [class]="'chip chip-' + tone()">{{ label() }}</span>`,
})
export class StatusChip {
  value = input.required<string>();
  label = computed(() => LABELS[this.value()]?.[0] ?? this.value());
  tone = computed(() => LABELS[this.value()]?.[1] ?? 'muted');
}
