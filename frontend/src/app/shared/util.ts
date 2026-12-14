/** Data local (fuso do navegador, que e o da loja) no formato ISO yyyy-MM-dd. */
export function isoDate(d: Date = new Date()): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function addDays(d: Date, days: number): Date {
  const r = new Date(d);
  r.setDate(r.getDate() + days);
  return r;
}

export type PeriodKey = 'hoje' | '7dias' | 'mes' | 'personalizado';

export function periodRange(key: PeriodKey): { from: string; to: string } {
  const today = new Date();
  switch (key) {
    case 'hoje':
      return { from: isoDate(today), to: isoDate(today) };
    case '7dias':
      return { from: isoDate(addDays(today, -6)), to: isoDate(today) };
    default:
      return { from: isoDate(new Date(today.getFullYear(), today.getMonth(), 1)), to: isoDate(today) };
  }
}

/** Chave de idempotencia: gerada uma vez por formulario para evitar lancamentos duplicados. */
export function newIdempotencyKey(): string {
  return crypto.randomUUID();
}

/** Converte "1.234,56" ou "1234.56" em numero com 2 casas, ou null. */
export function parseMoney(v: unknown): number | null {
  if (v === null || v === undefined || v === '') {
    return null;
  }
  if (typeof v === 'number') {
    return Math.round(v * 100) / 100;
  }
  const s = String(v).trim().replace(/\s|R\$/g, '');
  const normalized = s.includes(',') ? s.replace(/\./g, '').replace(',', '.') : s;
  const n = Number(normalized);
  return Number.isFinite(n) ? Math.round(n * 100) / 100 : null;
}

/** Soma em centavos para evitar erro de ponto flutuante na exibicao. */
export function sumMoney(values: number[]): number {
  return values.reduce((acc, v) => acc + Math.round(v * 100), 0) / 100;
}

export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
