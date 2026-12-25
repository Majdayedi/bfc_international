# Security Concepts Applied in the BFC Website

This file lists the security controls implemented in the BFC Consulting & Innovation website. It covers the backend (Spring Boot) and the frontend (React/Vite served by nginx).

## 1. Authentication

- Passwords are hashed with BCrypt before storage. See `SecurityConfig.passwordEncoder()`.
- Login issues a signed JWT (HS256). See `JwtService` and `AuthController.login()`.
- The JWT secret comes from the `APP_JWT_SECRET` environment variable. See `application.properties`.
- The initial admin user is seeded only when the users table is empty, and its password comes from `APP_ADMIN_PASSWORD`. See `DataSeeder`.
- The JWT is sent as an HttpOnly cookie named `bfc_token`. See `AuthController.login()`.
- The cookie flags are HttpOnly, Secure in production, and SameSite Strict/Lax. See `app.cookie.secure` and `app.cookie.same-site`.
- The token is not returned in the JSON body. See `loginResponse.setToken(null)`.
- Logout clears the cookie. See `AuthController.logout()`.
- The `/api/auth/me` endpoint returns the current user.

## 2. Authorization and Access Control

- Spring Security protects the filter chain. See `SecurityConfig.securityFilterChain()`.
- Public GET endpoints are allowed without login. See the `permitAll()` matchers.
- `/uploads/**` is public. See `SecurityConfig`.
- `/api/auth/**` is public. See `SecurityConfig`.
- All other requests require authentication. See `anyRequest().authenticated()`.
- The JWT filter sets the authentication in the security context. See `JwtAuthenticationFilter`.

## 3. CSRF Protection

- CSRF tokens use `CookieCsrfTokenRepository` with `httpOnly=false` so JavaScript can read the token.
- The login endpoint is ignored by CSRF. See `SecurityConfig`.
- The frontend fetch wrapper reads the `XSRF-TOKEN` cookie and sends `X-XSRF-TOKEN`. See `index.tsx`.

## 4. CORS

- Allowed origins come from `app.cors.allowed-origins`.
- Allowed methods: GET, POST, PUT, DELETE, PATCH, OPTIONS.
- Credentials are allowed.
- Development allows several localhost origins. Production allows only the site domain.

## 5. Rate Limiting

- `RateLimitFilter` runs first (`@Order(1)`).
- Limit: 4 requests per minute per `clientIp|method|uri`.
- Only these endpoints are limited: POST `/api/auth/login`, POST `/api/contact/submit`, POST `/api/enrollments/submit`.
- GET pages, `/uploads`, and public APIs are not limited.
- Over-limit requests return HTTP 429 with `Retry-After: 60`.
- The client IP is read from the `X-Real-IP` header set by the trusted reverse proxy. `X-Forwarded-For` is ignored so a client cannot fake it.

## 6. Security Headers (nginx)

- Strict-Transport-Security with max-age 31536000 and includeSubDomains.
- X-Content-Type-Options: nosniff.
- X-Frame-Options: DENY.
- Content-Security-Policy with default-src 'self', no unsafe-eval, and frame-ancestors 'none'.
- The cloud metadata endpoint `/opc/v1/instance/` returns 403.
- See `bfc-front/security-headers.conf` and `bfc-front/nginx.conf`.

## 7. File Upload Security

- Maximum file size: 5 MB.
- Allowed extensions: .png, .jpg, .jpeg, .webp, .gif, .pdf.
- Content type is checked against the extension.
- Magic bytes are checked to prevent spoofed file types.
- Files get a random UUID filename.
- Files are stored under `uploads/team`, `uploads/cv`, or `uploads/files`.
- See `FileUploadController`.

## 8. Input Validation

- Bean Validation (`@Valid`) is used on request DTOs.
- Passwords must be at least 15 characters in profile updates.
- Email uniqueness is checked before update.
- See `UserService.updateProfile()`.

## 9. Injection Prevention

- Spring Data JPA uses prepared statements. No raw SQL is used.
- No command execution is performed.

## 10. XSS Mitigation

- The Content-Security-Policy header is set.
- React escapes output by default.
- The JWT is stored in an HttpOnly cookie, which reduces token theft through XSS.

## 11. SSRF and Open Redirects

- No redirect logic was found in the application.

## 12. Secrets Management

- The JWT secret and admin password are read from environment variables.
- `.env.example` documents the required values.
- Production docker-compose reads these values from the environment.

## 13. Transport Security

- HTTPS is assumed at the reverse proxy.
- HSTS is set.
- The Secure cookie flag is enabled in production.

## 14. Error Handling and Information Leak Prevention

- Production: `server.error.include-message=never` and `show-sql=false`.
- Development: verbose SQL and error messages are enabled.

## 15. Data Seeding and Admin Account

- Seeding can be disabled with `app.seed.enabled=false`.
- The admin password is required when the users table is empty.

## 16. Frontend Security

- React copies are deduplicated in Vite.
- The fetch wrapper sends cookies and CSRF tokens.
- Drafts are stored in localStorage, not tokens.

## 17. Concurrency

- Rate limit counters use `ConcurrentHashMap` for thread safety.

## Verification of RateLimitFilter

1. **Client IP behind proxy.** nginx sets `X-Real-IP` to `$remote_addr` for `/api/` and `/uploads/`. `RateLimitFilter.getClientIp()` reads only `X-Real-IP`; it ignores `X-Forwarded-For`. A client cannot reset a limit by sending a fake `X-Forwarded-For`.
2. **Separate limits.** Tests use two different remote addresses; each gets its own counter.
3. **Per-endpoint counters.** The counter key is `clientIp|method|uri`, so login, contact, and enrollment each have their own bucket.
4. **Path matching.** The three limited paths match the real controllers:
   - `POST /api/auth/login` -> `AuthController.login()`
   - `POST /api/contact/submit` -> `ContactController.submitContact()`
   - `POST /api/enrollments/submit` -> `EnrollmentController.submitEnrollment()`

### CV access control

- `GET /api/cv/download?file=...` — requires authentication, path-traversal safe.
- Public `GET /api/team-members` returns `cvUrl` (path only); actual file requires auth.
- Contact and enrollment list endpoints return applicant data but require auth.

### Other public POST and upload endpoints

- `POST /api/auth/logout` (public, under `/api/auth/**`)
- `POST /api/contact/**` (public)
- `POST /api/enrollments/**` (public)
- `POST /api/upload` (requires authentication; used by admin)

## Verification

- Tests in `RateLimitFilterTest` verify:
  - 150 GET image requests return no 429.
  - 10 repeated POST login attempts return 429.
  - Two visitors have separate limits.
  - A fake `X-Forwarded-For` header does not reset a limit.
  - Form submissions do not use up login attempts.

## Open Items Before Release

- CV files are no longer served publicly under `/uploads/cv/`. Blocked in both Spring Security and nginx. Admin-only download via `GET /api/cv/download?file=...` with path traversal protection. (Fixed.)
- The `TABC.png` / `tabc.png` filename casing mismatch. (Fixed: asset renamed to `tabc.png` and import updated.)
- Public API docs (Swagger) are disabled in production base config; development keeps them enabled. (Fixed in config.)
- The default admin password no longer has a production default; it is required via `APP_ADMIN_PASSWORD`. Development keeps a default. (Fixed.)
- Contact and enrollment update/delete endpoints now require authentication; submit endpoints remain public. (Fixed.)
- The `year` column in `projects` is now quoted for H2 compatibility. (Fixed.)
- Unknown paths return HTTP 200 because of the SPA fallback. Consider returning 404 for unknown routes. (Not fixed.)
- Many other CRUD endpoints are public. Review authorization rules. (Partially fixed.)
- Rate limiting was verified at unit level. End-to-end testing is blocked by a pre-existing H2 DDL issue. (Unit tests pass; H2 fix applied.)
