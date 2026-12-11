import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import Pripomienky from '../komponenty/pripomienky';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

let koren: Root;
let kontajner: HTMLDivElement;

function oznamenia(povolenie: NotificationPermission, poZiadosti: NotificationPermission = povolenie) {
  vi.stubGlobal('Notification', { permission: povolenie, requestPermission: vi.fn().mockResolvedValue(poZiadosti) });
}
const checkbox = () => kontajner.querySelector<HTMLInputElement>('input[type="checkbox"]')!;

beforeEach(() => {
  kontajner = document.createElement('div');
  document.body.appendChild(kontajner);
  koren = createRoot(kontajner);
});
afterEach(() => {
  act(() => koren.unmount());
  kontajner.remove();
  vi.unstubAllGlobals();
  localStorage.clear();
});

describe('karta pripomienok', () => {
  it.each(['denied', 'default'] as NotificationPermission[])('zaškrtne sa aj bez povolenia oznámení (%s)', async (povolenie) => {
    oznamenia(povolenie);
    act(() => koren.render(<Pripomienky />));
    await act(async () => checkbox().click());
    expect(checkbox().checked).toBe(true);
    expect(localStorage.getItem('cadence.pripomienky')).toBe('07:00');
    expect(kontajner.textContent).toContain('v aplikácii');
  });

  it('s povolením oznámení ukáže informáciu o oznámení a dá sa vypnúť', async () => {
    oznamenia('default', 'granted');
    act(() => koren.render(<Pripomienky />));
    await act(async () => checkbox().click());
    expect(kontajner.textContent).toContain('Oznámenie príde');
    await act(async () => checkbox().click());
    expect(checkbox().checked).toBe(false);
    expect(localStorage.getItem('cadence.pripomienky')).toBeNull();
  });
});
