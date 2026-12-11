// Téma ešte pred vykreslením, aby stránka neblikla svetlou (rovnaká logika ako src/tema.ts). Samostatný súbor,
// nie vložený skript, aby ho povolila hlavička Content-Security-Policy (script-src 'self').
try {
  var r = localStorage.getItem('cadence.tema');
  var t = r === 'tmava' || (r !== 'svetla' && matchMedia('(prefers-color-scheme: dark)').matches) ? 'tmava' : 'svetla';
  document.documentElement.dataset.tema = t;
  if (t === 'tmava') document.querySelector('meta[name="theme-color"]').setAttribute('content', '#0b1218');
} catch (e) {}
