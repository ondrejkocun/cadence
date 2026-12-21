// Service worker Cadence: aplikácia a posledný načítaný kalendár sú dostupné aj bez pripojenia (NFR-02).
const CACHE = 'cadence-v3';

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(['/', '/index.html', '/tema-start.js', '/icon.svg', '/manifest.webmanifest'])));
  self.skipWaiting();
});

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then((k) => Promise.all(k.filter((x) => x !== CACHE).map((x) => caches.delete(x)))));
  self.clients.claim();
});

self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin) return;
  if (e.request.headers.get('X-Cyklista')) return; // údaje zverenca sa neukladajú – prepísali by vlastný kalendár trénera
  const offlineApi = url.pathname.startsWith('/api/plan/jednotky') || url.pathname.startsWith('/api/sezony') || url.pathname === '/api/prehlad';
  if (url.pathname.startsWith('/api/') && !offlineApi) return;
  // sieť má prednosť, pri výpadku sa použije uložená kópia
  e.respondWith(
    fetch(e.request)
      .then((r) => {
        if (r.ok) {
          const kopia = r.clone();
          caches.open(CACHE).then((c) => c.put(e.request, kopia));
        }
        return r;
      })
      .catch(() => caches.match(e.request).then((r) => r || caches.match('/index.html')))
  );
});

// pripomienka zo servera (Web Push) – príde aj pri zavretej aplikácii
self.addEventListener('push', (e) => {
  let d = {};
  try { d = e.data ? e.data.json() : {}; } catch { /* poškodená správa – zobrazí sa všeobecné oznámenie */ }
  e.waitUntil(self.registration.showNotification(d.nadpis || 'Cadence', {
    body: d.text || '', icon: '/icon-512.png', tag: d.znacka || 'cadence', data: { url: d.url || '/' },
  }));
});

// kliknutie na pripomienku tréningu otvorí kalendár (v otvorenom okne aplikácie, ak nejaké je)
self.addEventListener('notificationclick', (e) => {
  e.notification.close();
  const url = (e.notification.data && e.notification.data.url) || '/';
  e.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((okna) => {
    const okno = okna.find((o) => new URL(o.url).origin === location.origin);
    if (okno) return okno.navigate(url).then((o) => (o || okno).focus());
    return self.clients.openWindow(url);
  }));
});
