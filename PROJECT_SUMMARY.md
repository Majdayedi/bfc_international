# BFC Website — Work Summary and Security Concepts

This document lists all work done on the BFC Consulting & Innovation website and explains the security and performance mechanisms. It covers the backend (Spring Boot, Java 17) and the frontend (React/Vite, served by nginx).

## 1. Project Overview

- Backend: Spring Boot, port 8085. Dev profile uses H2 file DB at `./data/bfc_db`. Prod uses MySQL.
- Frontend: React + Vite, served by nginx. API base URL: `http://localhost:8085` in dev.
- Git remote: https://github.com/Majdayedi/bfc_international.git
- Rule: local commits only unless the user asks to push.

## 2. Tech Stack

- Java 17, Maven 3.9.12
- Spring Security, JWT (HS256), BCrypt
- React, Vite, react-router-dom, GSAP, lucide-react
- nginx reverse proxy with security headers

## 3. Security Concepts

### 3.1 Authentication

- Passwords are hashed with BCrypt. See `SecurityConfig.passwordEncoder()`.
- Login issues a signed JWT (HS256). See `JwtService` and `AuthController.login()`.
- The JWT secret comes from `APP_JWT_SECRET`. See `application.properties`.
- The initial admin user is seeded only when the users table is empty. Its password comes from `APP_ADMIN_PASSWORD`. See `DataSeeder`.
- The JWT is sent as an HttpOnly cookie named `bfc_token`. See `AuthController.login()`.
- Cookie flags: HttpOnly, Secure in production, SameSite Strict/Lax. See `app.cookie.secure` and `app.cookie.same-site`.
- The token is not returned in the JSON body. See `loginResponse.setToken(null)`.
- Logout clears the cookie. See `AuthController.logout()`.
- `/api/auth/me` returns the current user.

### 3.2 Authorization and Access Control

- Spring Security protects the filter chain. See `SecurityConfig.securityFilterChain()`.
- Public GET endpoints and `/api/auth/**` are allowed without login.
- `/uploads/**` is public.
- All other requests require authentication (`anyRequest().authenticated()`).
- The JWT filter sets authentication in the security context. See `JwtAuthenticationFilter`.

### 3.3 CSRF Protection

- CSRF tokens use `CookieCsrfTokenRepository` with `httpOnly=false` so JavaScript can read the token.
- The login endpoint is ignored by CSRF. See `SecurityConfig`.
- The frontend fetch wrapper reads the `XSRF-TOKEN` cookie and sends `X-XSRF-TOKEN`. See `index.tsx`.

### 3.4 CORS

- Allowed origins come from `app.cors.allowed-origins`.
- Allowed methods: GET, POST, PUT, DELETE, PATCH, OPTIONS.
- Credentials are allowed.
- Dev allows several localhost origins. Prod allows only the site domain.

### 3.5 Rate Limiting

- `RateLimitFilter` runs first (`@Order(1)`).
- Limit: 4 requests per minute per `clientIp|method|uri`.
- Only these endpoints are limited:
  - POST `/api/auth/login`
  - POST `/api/contact/submit`
  - POST `/api/enrollments/submit`
- GET pages, `/uploads`, and public APIs are not limited.
- Over-limit requests return HTTP 429 with `Retry-After: 60`.
- The client IP is read from the `X-Real-IP` header set by the trusted reverse proxy. `X-Forwarded-For` is ignored so a client cannot fake it.
- Key files: `bfc-backend/bfc/src/main/java/bfc/bfc/config/RateLimitFilter.java`, `RateLimitFilterTest.java`.

### 3.6 Security Headers (nginx)

- Strict-Transport-Security: max-age 31536000, includeSubDomains.
- X-Content-Type-Options: nosniff.
- X-Frame-Options: DENY.
- Content-Security-Policy with default-src 'self', no unsafe-eval, frame-ancestors 'none'. Google Fonts allowed: `https://fonts.googleapis.com` in style-src, `https://fonts.gstatic.com` in font-src.
- The cloud metadata endpoint `/opc/v1/instance/` returns 403.
- See `bfc-front/security-headers.conf` and `bfc-front/nginx.conf`.

### 3.7 File Upload Security

- Maximum file size: 5 MB (10 MB Spring multipart limit).
- Allowed extensions: .png, .jpg, .jpeg, .webp, .gif, .pdf.
- Content type is checked against the extension.
- Magic bytes are checked to prevent spoofed file types.
- Files get a random UUID filename.
- Files are stored under `uploads/team`, `uploads/cv`, or `uploads/files`.
- See `FileUploadController`.

### 3.8 CV File Protection

- CV files under `/uploads/cv/` are blocked publicly in Spring Security (`.requestMatchers("/uploads/cv/**").authenticated()`) and in nginx (`location ^~ /uploads/cv/` returns 403).
- Admin-only download via `GET /api/cv/download?file=...` with path traversal protection.
- Key files: `CvController.java`, `SecurityConfig.java`, `nginx.conf`.
- Public AboutUsPage no longer shows CV download buttons.
- AdminDashboard uses the new endpoint with credentials.

### 3.9 Input Validation

- Bean Validation (`@Valid`) is used on request DTOs.
- Passwords must be at least 15 characters in profile updates.
- Email uniqueness is checked before update.
- See `UserService.updateProfile()`.

### 3.10 Injection Prevention

- Spring Data JPA uses prepared statements. No raw SQL is used.
- No command execution is performed.

### 3.11 XSS Mitigation

- The Content-Security-Policy header is set.
- React escapes output by default.
- The JWT is stored in an HttpOnly cookie, which reduces token theft through XSS.

### 3.12 Secrets Management

- The JWT secret and admin password are read from environment variables.
- `.env.example` documents the required values.
- Production docker-compose reads these values from the environment.
- `app.admin.password` uses `${APP_ADMIN_PASSWORD:}` (empty default) in production. Dev profile keeps a default.

### 3.13 Data Seeding

- Seeding can be disabled with `app.seed.enabled=false`.
- The admin password is required when the users table is empty.
- Tested both cases: seed disabled starts without password; seed enabled fails without password.

### 3.14 Error Handling

- Production: `server.error.include-message=never` and `show-sql=false`.
- Development: verbose SQL and error messages are enabled.

### 3.15 Concurrency

- Rate limit counters use `ConcurrentHashMap` for thread safety.

## 4. Work Done (Chronological)

### 4.1 Rate Limiter Scoping

- Changed counter key to `clientIp|method|uri` so each limited endpoint has its own bucket.
- `isLimited()` returns false for any non-POST request.
- Threshold lowered from 120 to 4 requests/minute for limited endpoints.
- Client IP read from trusted `X-Real-IP` header set by nginx; `X-Forwarded-For` ignored.
- Swagger UI and API docs disabled in production base config; dev keeps them enabled via `application-dev.properties`.
- Created `RateLimitFilterTest` with 5 tests (all passing).

### 4.2 CV File Protection

- Blocked public access to `/uploads/cv/` in Spring Security and nginx.
- Created `CvController.java` with `GET /api/cv/download` endpoint (auth required, path traversal safe).
- Admin dashboard updated to use new CV download endpoint with credentials.
- Removed CV download buttons from public AboutUsPage.
- Verified no public API returns CV filenames or applicant data.

### 4.3 Data Seeder Admin Password

- `DataSeeder` requires `APP_ADMIN_PASSWORD` only when `app.seed.enabled=true`.
- With seeding disabled, app starts without it.
- No default password in production.
- Tested both cases.

### 4.4 IP Geolocation Moved to Backend

- Moved from frontend (ipapi.co) to backend endpoint `GET /api/representatives/local` to avoid CORS.
- Updated Hero.tsx to call backend endpoint instead of ipapi.co directly.
- Removed ipapi.co from CSP connect-src.

### 4.5 Footer Responsiveness

- Fixed footer overflow: `min-width: 0`, `max-width: 100%`, `overflow-x: hidden`, `box-sizing: border-box`.
- Fixed CSP blocking Google Fonts stylesheet.
- Fixed footer representative cards width: `min-width: 0`, `overflow: hidden` so 5 fit per row.
- Made cards equal height: `align-items: stretch` on grid, `height: 100%` on card.
- Email and phone moved below flag level (full width, wrapping text).

### 4.6 Articles Loading

- `ArticleDetailPage` now fetches single article by slug via `/api/articles/slug/{slug}` instead of all articles.
- Rebuilt frontend to fix stale CSS preload artifact.

### 4.7 AdminDashboard Build Error

- Fixed JSX syntax error: two sibling `<button>` elements inside a conditional without a fragment wrapper. Added `<>...</>`.
- `npm run build` now succeeds.

### 4.8 CLS (Cumulative Layout Shift) Reduction

- Recorded CLS before/after on production build (mobile and desktop, slow network).
- Before: mobile 0.00114, desktop 0.00000. (Prod reported 1.77, not reproducible locally.)
- After: mobile 0.00114, desktop 0.00116. Target ≤0.1 met.
- Fixes:
  - `HorizontalScroll`: reserve space (skeleton + min-height) instead of returning null while articles load.
  - `Hero`: reserve space for local-rep block (min-height slot); add width/height to images.
  - `App.tsx`: Suspense fallback changed from null to min-height 60vh placeholder.
  - `Certifications`: add image dimensions and min-height on logo row.
  - `Marquee`: add height attribute to logo images.
  - `Footer`: add flag image dimensions and min-height on countries grid.

### 4.9 Enrollment Form

- Moved back button down slightly (added margin-top).

## 5. Key Files

- `bfc-backend/bfc/src/main/java/bfc/bfc/config/RateLimitFilter.java`
- `bfc-backend/bfc/src/test/java/bfc/bfc/config/RateLimitFilterTest.java`
- `bfc-backend/bfc/src/main/java/bfc/bfc/config/SecurityConfig.java`
- `bfc-backend/bfc/src/main/java/bfc/bfc/config/DataSeeder.java`
- `bfc-backend/bfc/src/main/java/bfc/bfc/controller/CvController.java`
- `bfc-backend/bfc/src/main/java/bfc/bfc/controllers/RepresentativeController.java`
- `bfc-backend/bfc/src/main/resources/application.properties`
- `bfc-backend/bfc/src/main/resources/application-dev.properties`
- `bfc-front/nginx.conf`
- `bfc-front/security-headers.conf`
- `bfc-front/components/Hero.tsx`, `Hero.css`
- `bfc-front/components/Footer.tsx`, `Footer.css`
- `bfc-front/components/HorizontalScroll.tsx`, `HorizontalScroll.css`
- `bfc-front/pages/AdminDashboard.tsx`
- `bfc-front/pages/AboutUsPage.tsx`
- `bfc-front/pages/EnrollmentForm.tsx`, `EnrollmentForm.css`
- `bfc-front/pages/ArticleDetailPage.tsx`
- `bfc-front/App.tsx`

## 6. Verification

- Rate limiter: 5 tests pass (150 GET no 429; 10 POST login → 429; separate limits; fake X-Forwarded-For ignored; form submissions don't use login attempts).
- Admin password: seed disabled starts without password; seed enabled fails without password.
- CV: logged out gets 401/403; admin can download; other images still load.
- Frontend: `npm run build` succeeds.
- CLS: mobile 0.00114, desktop 0.00116 (target ≤0.1).

## 7. Open Items Before Release

- Unknown paths return HTTP 200 because of the SPA fallback. Consider returning 404 for unknown routes.
- Many other CRUD endpoints are public. Review authorization rules.
- Rate limiting verified at unit level. End-to-end testing not fully run.
- Articles loading late: optimized to single-article fetch; CSS preload artifact fixed by rebuild.
- Low frame rate: possible continuous requestAnimationFrame loop in Hero.tsx; not yet addressed.
- Casino URLs returning 200; authorization gaps remain.
- Nginx caching and compression left for a separate step. When done: never cache `/uploads/cv/` publicly; keep all security headers.

## 8. Notes

- Do not deploy or push unless the user asks.
- Changes are committed locally.
- H2 dev DB files (`data/bfc_db.*`) are not committed.