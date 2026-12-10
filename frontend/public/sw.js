// Service worker Cadence: aplikácia a posledný načítaný kalendár sú dostupné aj bez pripojenia (NFR-02).
const CACHE = 'cadence-v1';

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(['/', '/index.html', '/icon.svg', '/manifest.webmanifest'])));
  self.skipWaiting();
});

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then((k) => Promise.all(k.filter((x) => x !== CACHE).map((x) => caches.delete(x)))));
  self.clients.claim();
});

self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin) return;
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
