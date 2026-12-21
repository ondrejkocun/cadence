import { expect, test, type Browser, type Page } from '@playwright/test';

const den = (n: number) => new Date(Date.now() + n * 86_400_000).toISOString().slice(0, 10);

/** Nový účet v samostatnom okne prehliadača (vlastné prihlásenie). */
async function ucet(browser: Browser, meno: string): Promise<{ page: Page; api: (metoda: string, cesta: string, telo?: unknown) => Promise<any> }> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/');
  const r = await page.request.post('/api/auth/registracia', {
    data: { meno, priezvisko: 'Testová', email: `e2e-${meno}-${Date.now()}@example.test`.toLowerCase(), heslo: 'e2e-Heslo-123' },
  });
  expect(r.ok(), await r.text()).toBeTruthy();
  const { token } = await r.json();
  await page.evaluate(([tk, m]) => { localStorage.setItem('cadence.token', tk); localStorage.setItem('cadence.meno', m); }, [token, meno]);
  await page.reload();
  return {
    page,
    api: async (metoda, cesta, telo) => {
      const o = await page.request.fetch('/api' + cesta, { method: metoda, data: telo, headers: { Authorization: 'Bearer ' + token } });
      expect(o.ok(), `${metoda} ${cesta}: ${o.status()} ${await o.text()}`).toBeTruthy();
      return o.status() === 204 ? undefined : o.json();
    },
  };
}

test('tréner: pozvánka kódom, úprava plánu zverenca a odobratie prístupu', async ({ browser }) => {
  const cyklista = await ucet(browser, 'Zuzana');
  await cyklista.api('PUT', '/profil/vykonnost', { ftpW: 240, maxTep: 188, pokojovyTep: 50 });
  await cyklista.api('PUT', '/profil/dostupnost', [1, 2, 3, 4, 5, 6, 7].map((d) => ({ den: d, minuty: 90 })));
  const sezona = await cyklista.api('POST', '/sezony', { nazov: 'Sezóna Zuzany', zaciatok: den(-14), koniec: den(240) });
  await cyklista.api('POST', `/sezony/${sezona.id}/preteky`, { nazov: 'Maratón', datum: den(150), disciplina: 'XCM', narocnost: 4, priorita: 'A', dlzkaKm: 80 });
  const plan = await cyklista.api('POST', '/plan/navrh', { sezonaId: sezona.id });
  await cyklista.api('POST', `/plan/${plan.id}/potvrd`);

  // cyklista vytvorí kód
  await cyklista.page.goto('/#/profil');
  await cyklista.page.getByRole('button', { name: 'Vytvoriť kód pre trénera' }).click();
  const kod = (await cyklista.page.locator('.kod-trenera').textContent())!;

  // tréner ho zadá a otvorí plán zverenca
  const trener = await ucet(browser, 'Tomas');
  await trener.page.goto('/#/profil');
  await trener.page.getByLabel('Kód od cyklistu').fill(kod);
  await trener.page.getByRole('button', { name: 'Pridať zverenca' }).click();
  await trener.page.getByRole('button', { name: 'Otvoriť plán' }).click();
  await expect(trener.page.getByText('Pozeráte plán cyklistu')).toBeVisible();
  await expect(trener.page.getByRole('link', { name: 'Profil a ciele' })).toHaveCount(0);
  await trener.page.getByRole('link', { name: 'Kalendár' }).click();
  await expect(trener.page.getByText('Sezóna Zuzany').first()).toBeVisible();
  await expect(trener.page.getByRole('button', { name: '+ Tréning' })).toBeVisible();
  await expect(trener.page.getByRole('button', { name: '+ Pridať preteky' })).toHaveCount(0);
  for (const stranka of ['Prehľad', 'Tréningový plán', 'Tréningy', 'Štatistiky']) {
    await trener.page.getByRole('link', { name: stranka }).click();
    await expect(trener.page.locator('.hlasenie.chyba')).toHaveCount(0);
  }
  await trener.page.getByRole('button', { name: 'Späť do môjho účtu' }).click();
  await expect(trener.page.getByRole('heading', { name: 'Profil a ciele' })).toBeVisible();

  // cyklista prístup odoberie
  cyklista.page.on('dialog', (d) => d.accept());
  await cyklista.page.reload();
  await cyklista.page.getByRole('button', { name: 'Odobrať prístup' }).click();
  await expect(cyklista.page.getByRole('button', { name: 'Odobrať prístup' })).toHaveCount(0);
  await trener.page.reload();
  await expect(trener.page.getByText('Zatiaľ nemáte zverencov.')).toBeVisible();

  for (const u of [cyklista, trener]) await u.api('POST', '/ucet/zmazanie', { heslo: 'e2e-Heslo-123' });
});

test('neplatný odkaz na overenie e-mailu ukáže chybu a token nezostane v adrese', async ({ page }) => {
  await page.goto('/#/overenie-emailu?token=neplatny-token-neplatny-token-neplatny');
  await expect(page.getByRole('alert')).toBeVisible();
  expect(page.url()).not.toContain('token');
});
