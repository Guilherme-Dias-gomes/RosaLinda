import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';

import { StatusChip } from './status-chip';

describe('StatusChip', () => {
  it('traduz o status financeiro para portugues', async () => {
    const fixture = TestBed.createComponent(StatusChip);
    fixture.componentRef.setInput('value', 'PARCIAL');
    await fixture.whenStable();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent?.trim()).toBe('Parcialmente paga');
    expect(el.querySelector('.chip-warn')).not.toBeNull();
  });
});
