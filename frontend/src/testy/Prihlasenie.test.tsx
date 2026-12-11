import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import Prihlasenie from '../stranky/Prihlasenie';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

let koren: Root;
let kontajner: HTMLDivElement;

function vykresli() {
  act(() => koren.render(<Prihlasenie onPrihlaseny={() => undefined} />));
}
const tlacidlo = (text: string) => [...kontajner.querySelectorAll('button')].find((b) => b.textContent === text)!;
function vypln(nazov: string, hodnota: string) {
  const vstup = [...kontajner.querySelectorAll('label')].find((l) => l.textContent?.startsWith(nazov))!.querySelector('input')!;
  const nastav = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!;
  act(() => {
    nastav.call(vstup, hodnota);
    vstup.dispatchEvent(new Event('input', { bubbles: true }));
  });
}

beforeEach(() => {
  kontajner = document.createElement('div');
  document.body.appendChild(kontajner);
  koren = createRoot(kontajner);
  window.location.hash = '';
});
afterEach(() => {
  act(() => koren.unmount());
  kontajner.remove();
  vi.unstubAllGlobals();
});

describe('obrazovka prihlásenia', () => {
  it('registrácia pridá meno a priezvisko', () => {
    vykresli();
    expect(kontajner.textContent).not.toContain('Priezvisko');
    act(() => tlacidlo('Registrácia').click());
    expect(kontajner.textContent).toContain('Priezvisko');
    expect(tlacidlo('Vytvoriť účet')).toBeTruthy();
  });

  it('zabudnuté heslo pošle žiadosť a zobrazí rovnakú správu pre každý e-mail', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 202 }));
    vi.stubGlobal('fetch', fetchMock);
    vykresli();
    act(() => tlacidlo('Zabudli ste heslo?').click());
    vypln('E-mail', 'jana@example.test');
    await act(async () => kontajner.querySelector('form')!.requestSubmit());
    expect(fetchMock).toHaveBeenCalledWith('/api/auth/zabudnute-heslo', expect.objectContaining({ method: 'POST', body: '{"email":"jana@example.test"}' }));
    expect(kontajner.textContent).toContain('Ak je e-mail zaregistrovaný');
  });

  it('odkaz z e-mailu otvorí nastavenie nového hesla a skontroluje zhodu hesiel', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    window.location.hash = '#/obnova-hesla?token=abc123';
    vykresli();
    expect(kontajner.textContent).toContain('Nové heslo znova');
    vypln('Nové heslo znova', 'ineHeslo123');
    vypln('Nové heslo', 'noveHeslo123');
    await act(async () => kontajner.querySelector('form')!.requestSubmit());
    expect(kontajner.textContent).toContain('Heslá sa nezhodujú.');
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
