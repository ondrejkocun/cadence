/// <reference types="vitest/config" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import balik from './package.json' with { type: 'json' };

// Zostavený klient sa ukladá do statických zdrojov aplikačného servera (jeden artefakt na nasadenie).
export default defineConfig({
  plugins: [react()],
  define: { __VERZIA__: JSON.stringify(balik.version) },
  build: {
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true,
  },
  // testy (npm test): logika formátov, prekladov a obrazovky prihlásenia v simulovanom prehliadači
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.{ts,tsx}'],
  },
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080' },
  },
});
