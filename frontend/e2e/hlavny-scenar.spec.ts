import { expect, test, type Page } from '@playwright/test';

/** Prehliadač nesmie nič zablokovať podľa Content-Security-Policy (napr. vložený skript). */
let porusenia: string[] = [];
test.beforeEach(({ page }) => {
  porusenia = [];
  page.on('console', (s) => { if (s.type() === 'error' && /Content Security Policy/i.test(s.text())) porusenia.push(s.text()); });
});
test.afterEach(() => expect(porusenia).toEqual([]));

test('server posiela Content-Security-Policy a stránka nemá vložené skripty', async ({ request }) => {
  const r = await request.get('/');
  expect(r.headers()['content-security-policy']).toContain("script-src 'self'");
  expect(await r.text()).not.toContain('<script>');
});

test('aplikácia sa otvorí offline už po prvej návšteve', async ({ page, context }) => {
  await page.goto('/');
  await page.evaluate(() => navigator.serviceWorker.ready);
  await page.waitForFunction(() => navigator.serviceWorker.controller !== null);
  await context.setOffline(true);
  await page.reload();
  await expect(page.getByRole('button', { name: 'Prihlásiť sa' })).toBeVisible();
});

/** ISO dátum o n dní od dnes. */
const den = (n: number) => new Date(Date.now() + n * 86_400_000).toISOString().slice(0, 10);

/** Volanie API s tokenom prihláseného používateľa (príprava údajov, ktoré nie sú predmetom testu). */
async function api(page: Page, metoda: 'POST' | 'PUT', cesta: string, telo: unknown) {
  const token = await page.evaluate(() => localStorage.getItem('cadence.token'));
  const r = await page.request.fetch('/api' + cesta, { method: metoda, data: telo, headers: { Authorization: 'Bearer ' + token } });
  expect(r.ok(), `${metoda} ${cesta}: ${r.status()} ${await r.text()}`).toBeTruthy();
  return r.json();
}

test('registrácia → plán sezóny → kalendár → angličtina → zmazanie účtu', async ({ page }) => {
  const email = `e2e-${Date.now()}@example.test`;
  const heslo = 'e2e-Heslo-123';

  // registrácia cez formulár
  await page.goto('/');
  await page.getByRole('button', { name: 'Registrácia' }).click();
  await page.getByLabel('Meno').fill('Eva');
  await page.getByLabel('Priezvisko').fill('Testová');
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('Heslo').fill(heslo);
  await page.getByRole('button', { name: 'Vytvoriť účet' }).click();
  await expect(page.getByRole('heading', { name: 'Profil a ciele' })).toBeVisible();
  await expect(page.getByText('Na vytvorenie tréningového plánu ešte chýba')).toBeVisible();

  // profil, sezóna a preteky
  await api(page, 'PUT', '/profil/vykonnost', { ftpW: 240, maxTep: 188, pokojovyTep: 50 });
  await api(page, 'PUT', '/profil/dostupnost', [1, 2, 3, 4, 5, 6, 7].map((d) => ({ den: d, minuty: d === 6 ? 180 : d % 2 ? 60 : 0 })));
  const sezona = await api(page, 'POST', '/sezony', { nazov: 'E2E sezóna', zaciatok: den(-14), koniec: den(240) });
  await api(page, 'POST', `/sezony/${sezona.id}/preteky`, {
    nazov: 'E2E maratón', datum: den(150), disciplina: 'XCM', narocnost: 4, priorita: 'A', dlzkaKm: 80,
  });

  // návrh a potvrdenie plánu cez rozhranie
  await page.getByRole('link', { name: 'Tréningový plán' }).click();
  await page.getByRole('button', { name: 'Navrhnúť plán' }).click();
  await expect(page.getByText('návrh – čaká na potvrdenie')).toBeVisible();
  await page.getByRole('button', { name: 'Potvrdiť plán' }).click();
  await expect(page.getByText(/^potvrdený /)).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Periodizácia sezóny' })).toBeVisible();

  // kalendár ukazuje naplánované tréningy a preteky sa dajú pridať
  await page.getByRole('link', { name: 'Kalendár' }).click();
  await expect(page.getByRole('button', { name: /^Vytrvalosť · / }).first()).toBeVisible();

  // prepnutie do angličtiny
  await page.getByRole('button', { name: 'EN', exact: true }).click();
  await expect(page.getByRole('link', { name: 'Training plan' })).toBeVisible();
  await expect(page.getByRole('button', { name: /^Endurance · / }).first()).toBeVisible();
  await page.getByRole('button', { name: 'SK', exact: true }).click();
  await expect(page.getByRole('link', { name: 'Tréningový plán' })).toBeVisible();

  // zmazanie účtu (GDPR) – potom sa už nedá prihlásiť
  await page.getByRole('link', { name: 'Profil a ciele' }).click();
  await page.getByRole('button', { name: 'Zmazať účet…' }).click();
  await page.getByLabel('Pre potvrdenie zadajte heslo').fill(heslo);
  await page.getByRole('button', { name: 'Natrvalo zmazať účet' }).click();
  await expect(page.getByRole('button', { name: 'Prihlásiť sa' })).toBeVisible();
  // údaje uložené na offline použitie po odhlásení v prehliadači neostanú
  await expect.poll(() => page.evaluate(async () => {
    const adresy = await Promise.all((await caches.keys()).map(async (k) => (await (await caches.open(k)).keys()).map((r) => r.url)));
    return adresy.flat().filter((u) => u.includes('/api/')).length;
  })).toBe(0);
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('Heslo').fill(heslo);
  await page.getByRole('button', { name: 'Prihlásiť sa' }).click();
  await expect(page.getByText('Nesprávny e-mail alebo heslo.')).toBeVisible();
});

test('zabudnuté heslo a zásady ochrany súkromia bez prihlásenia', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Zabudli ste heslo?' }).click();
  await page.getByLabel('E-mail').fill(`nikto-${Date.now()}@example.test`);
  await page.getByRole('button', { name: 'Poslať odkaz' }).click();
  await expect(page.getByText('Ak je e-mail zaregistrovaný')).toBeVisible();
  await page.getByRole('link', { name: 'Ochrana osobných údajov' }).click();
  await expect(page.getByRole('heading', { name: 'Ochrana osobných údajov' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Vaše práva' })).toBeVisible();
});
