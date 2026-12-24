import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from './App';
import { LanguageProvider } from './src/i18n';

const rootElement = document.getElementById('root');
if (!rootElement) {
  throw new Error("Could not find root element to mount to");
}

// Silhouette placeholder for people (team members, reps, managers, avatars)
const SILHOUETTE_IMG = 'data:image/svg+xml;base64,PHN2ZyB3aWR0aD0iMjAwIiBoZWlnaHQ9IjIwMCIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj48cmVjdCB3aWR0aD0iMjAwIiBoZWlnaHQ9IjIwMCIgZmlsbD0iI2U1ZTdlYiIvPjxjaXJjbGUgY3g9IjEwMCIgY3k9Ijc1IiByPSIzNSIgZmlsbD0iI2IwYjBjMCIvPjxlbGxpcHNlIGN4PSIxMDAiIGN5PSIxNjAiIHJ4PSI1NSIgcnk9IjQ1IiBmaWxsPSIjYjBiMGMwIi8+PC9zdmc+';

// 5 random placeholder photos for companies and articles
const RANDOM_PHOTOS = [
  'https://picsum.photos/seed/bfcphoto1/400/300',
  'https://picsum.photos/seed/bfcphoto2/400/300',
  'https://picsum.photos/seed/bfcphoto3/400/300',
  'https://picsum.photos/seed/bfcphoto4/400/300',
  'https://picsum.photos/seed/bfcphoto5/400/300',
];

const PERSON_KEYWORDS = ['avatar', 'team', 'manager', 'rep', 'member', 'employee', 'person', 'profile', 'staff', 'leader', 'photo-person', 'rd-photo', 'rd-manager'];

function isPersonImage(img: HTMLImageElement): boolean {
  // Check img className and alt
  const parts: string[] = [img.className || '', img.alt || ''];
  // Walk up to 3 parents to gather context
  let parent = img.parentElement;
  for (let i = 0; i < 3 && parent; i++) {
    parts.push(parent.className || '');
    parent = parent.parentElement;
  }
  const haystack = parts.join(' ').toLowerCase();
  return PERSON_KEYWORDS.some(kw => haystack.includes(kw));
}

function pickRandomPhoto(): string {
  return RANDOM_PHOTOS[Math.floor(Math.random() * RANDOM_PHOTOS.length)];
}

// Global fallback for broken images
document.addEventListener('error', (e) => {
  const target = e.target as HTMLImageElement;
  if (target && target.tagName === 'IMG') {
    // Prevent infinite loop
    if (target.dataset.fallbackApplied === 'true') return;
    target.dataset.fallbackApplied = 'true';
    target.onerror = null;
    if (isPersonImage(target)) {
      target.src = SILHOUETTE_IMG;
    } else {
      target.src = pickRandomPhoto();
    }
  }
}, true);

// Global fetch wrapper: send cookies and CSRF token automatically
const originalFetch = window.fetch;
window.fetch = (input: RequestInfo | URL, init?: RequestInit) => {
  const opts = init || {};
  opts.credentials = 'include';
  const method = (opts.method || 'GET').toUpperCase();
  if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS') {
    const match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/);
    if (match) {
      const headers = new Headers(opts.headers || {});
      if (!headers.has('X-XSRF-TOKEN')) {
        headers.set('X-XSRF-TOKEN', decodeURIComponent(match[1]));
      }
      opts.headers = headers;
    }
  }
  return originalFetch(input, opts);
};

const root = ReactDOM.createRoot(rootElement);
root.render(
  <React.StrictMode>
    <BrowserRouter>
    <LanguageProvider>
      <App />
    </LanguageProvider>
    </BrowserRouter>
  </React.StrictMode>
);