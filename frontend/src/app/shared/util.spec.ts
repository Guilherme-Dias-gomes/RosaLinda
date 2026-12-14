import { describe, expect, it } from 'vitest';

import { addDays, isoDate, parseMoney, periodRange, sumMoney } from './util';

describe('util monetario', () => {
  it('interpreta valores no formato brasileiro e internacional', () => {
    expect(parseMoney('1.234,56')).toBe(1234.56);
    expect(parseMoney('R$ 99,9')).toBe(99.9);
    expect(parseMoney('250')).toBe(250);
    expect(parseMoney('10.50')).toBe(10.5);
    expect(parseMoney('')).toBeNull();
    expect(parseMoney('abc')).toBeNull();
  });

  it('soma em centavos sem erro de ponto flutuante', () => {
    expect(0.1 + 0.2).not.toBe(0.3);
    expect(sumMoney([0.1, 0.2])).toBe(0.3);
    expect(sumMoney([33.33, 33.33, 33.34])).toBe(100);
  });
});

describe('util datas', () => {
  it('formata data local em ISO', () => {
    expect(isoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
    expect(isoDate(addDays(new Date(2026, 0, 31), 1))).toBe('2026-02-01');
  });

  it('calcula periodos do dashboard', () => {
    const today = isoDate();
    expect(periodRange('hoje')).toEqual({ from: today, to: today });
    expect(periodRange('mes').from.endsWith('-01')).toBe(true);
    expect(periodRange('7dias').to).toBe(today);
  });
});
