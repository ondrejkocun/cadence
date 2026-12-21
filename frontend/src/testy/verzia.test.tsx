import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { afterEach, expect, test, vi } from 'vitest';
import balik from '../../package.json';
import { NovaVerzia, VERZIA } from '../komponenty/verzia';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
afterEach(() => vi.unstubAllGlobals());

async function zobraz(verziaServera: string) {
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ verzia: verziaServera }))));
  const prvok = document.createElement('div');
  const koren = createRoot(prvok);
  await act(async () => koren.render(<NovaVerzia />));
  const text = prvok.textContent;
  await act(async () => koren.unmount());
  return text;
}

test('klient pozná svoju verziu z package.json', () => expect(VERZIA).toBe(balik.version));

test('obnovenie sa ponúkne, len keď má server inú verziu', async () => {
  expect(await zobraz(VERZIA)).toBe('');
  expect(await zobraz('99.0.0')).toContain('99.0.0');
});
