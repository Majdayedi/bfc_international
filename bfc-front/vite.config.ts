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
          },
          '/uploads': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/articles': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/services': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/course': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/who-we-are': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/representatives': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/enroll': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/standard-training': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/bfc-academy': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/login': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/admin': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/compliance-composer': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/article-builder': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
          '/project-builder': {
            target: 'http://localhost:8085',
            changeOrigin: true,
          },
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
        'process.env.VITE_API_URL': JSON.stringify(env.VITE_API_URL ?? 'http://localhost:8085')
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
