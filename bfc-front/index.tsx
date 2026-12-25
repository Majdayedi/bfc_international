import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from './App';
import { LanguageProvider } from './src/i18n';
import { API_URL } from './utils/constants';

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

// Global fetch wrapper: send cookies and CSRF token automatically
const originalFetch = window.fetch;

const readXsrfCookie = (): string | null => {
  const match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : null;
};

// CSRF token cache. The cookie is the source of truth; if it is missing, ask
// the API for a token (the response also sets the cookie for the API host).
let cachedXsrf: string | null = null;
let xsrfRequest: Promise<string | null> | null = null;

const fetchXsrfToken = (fresh = false): Promise<string | null> => {
  if (!fresh) {
    const fromCookie = readXsrfCookie();
    if (fromCookie) return Promise.resolve(fromCookie);
    if (cachedXsrf) return Promise.resolve(cachedXsrf);
  }
  if (!xsrfRequest) {
    xsrfRequest = originalFetch(`${API_URL}/api/auth/csrf`, { credentials: 'include' })
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        const token = (data && typeof data.token === 'string' && data.token) || readXsrfCookie();
        if (token) cachedXsrf = token;
        return token ? String(token) : null;
      })
      .catch(() => null)
      .finally(() => { xsrfRequest = null; });
  }
  return xsrfRequest;
};

window.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
  const opts: RequestInit = { ...(init || {}) };
  opts.credentials = 'include';
  const method = (opts.method || 'GET').toUpperCase();
  const isMutation = method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS';
  if (isMutation) {
    const headers = new Headers(opts.headers || {});
    if (!headers.has('X-XSRF-TOKEN')) {
      const token = await fetchXsrfToken();
      if (token) headers.set('X-XSRF-TOKEN', token);
    }
    opts.headers = headers;
  }
  let res = await originalFetch(input, opts);
  // A save can fail with 403 when the CSRF token is missing or stale.
  // Get a fresh token and retry once; a real auth failure still returns 403/401.
  if (isMutation && res.status === 403) {
    const token = await fetchXsrfToken(true);
    if (token) {
      const headers = new Headers(opts.headers || {});
      headers.set('X-XSRF-TOKEN', token);
      res = await originalFetch(input, { ...opts, headers });
    }
  }
  return res;
};

const root = ReactDOM.createRoot(rootElement);

// Prime the CSRF token cookie so mutating requests carry X-XSRF-TOKEN.
fetchXsrfToken().catch(() => {});

root.render(
  <React.StrictMode>
    <BrowserRouter>
    <LanguageProvider>
      <App />
    </LanguageProvider>
    </BrowserRouter>
  </React.StrictMode>
);