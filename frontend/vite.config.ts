import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Zostavený klient sa ukladá do statických zdrojov aplikačného servera (jeden artefakt na nasadenie).
export default defineConfig({
  plugins: [react()],
  build: {
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true,
  },
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080' },
  },
});
