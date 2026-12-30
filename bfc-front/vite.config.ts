import path from 'path';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig(({ mode }) => {
    const env = loadEnv(mode, '.', '');
    return {
      server: {
        port: 3001,
        host: '0.0.0.0',
        proxy: {
          '/api': {
            target: 'http://localhost:8085',
            changeOrigin: true,
            configure: (proxy) => {
              // The browser sends Origin: http://localhost:3001 even on same-origin
              // POSTs. The backend CORS check rejects that origin, so strip it
              // for proxied dev requests. CSRF (X-XSRF-TOKEN) is still enforced.
              proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'));
            },
          },
          '/uploads': {
            target: 'http://localhost:8085',
            changeOrigin: true,
            configure: (proxy) => {
              proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'));
            },
          },
          // Page routes (login, admin, articles, services, ...) are NOT proxied
          // in dev. The backend returns the built dist/index.html for them, and
          // the dev server does not serve built /assets files (404).
          '/sitemap.xml': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/robots.txt': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
        },
      },
      plugins: [react()],
      define: {
        'process.env.API_KEY': JSON.stringify(env.GEMINI_API_KEY),
        'process.env.GEMINI_API_KEY': JSON.stringify(env.GEMINI_API_KEY),
        // In dev, keep API calls relative so they go through the Vite proxy
        // (same origin, no CORS). In production, VITE_API_URL is set at build time.
        'process.env.VITE_API_URL': JSON.stringify(env.VITE_API_URL ?? '')
      },
      resolve: {
        alias: {
          '@': path.resolve(__dirname, '.'),
        },
        // Prevent duplicate React copies that can trigger invalid hook calls.
        dedupe: ['react', 'react-dom']
      }
    };
});
