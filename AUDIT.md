# Website Security, Performance & Best Practices Audit

**Project:** BFC Consulting & Innovation website — single‑admin vitrine  
**Audit date:** December 24, 2026  
**Auditor:** Buffy (Freebuff coding agent)

---
## 1. Short Verdict

**Not ready for real users without fixes.** The application has critical security flaws (hardcoded secrets, open authorization, exposed contact data) and performance/best‑practice gaps. Because the site is a single‑admin vitrine, the impact of some findings is amplified (only one account, no traffic‑scaling concerns), but the default admin password and hardcoded JWT secret remain urgent.

---
## 2. Findings (sorted by severity)

### Critical

| # | Problem | Evidence | Real‑world impact (vitrine context) | Suggested fix | Effort |
|---|---------|----------|-------------------------------------|---------------|--------|
| C1 | **Hardcoded JWT secret in source**<br>`app.jwt.secret=bfcAppSecretKey2026VeryLongAndSecureRandomSecretKeyMustBeAtLeast256BitsLongForHS256` is committed in `application.properties`. | `bfc-backend/bfc/src/main/resources/application.properties` line ~ `app.jwt.secret=...` | Any attacker with code access can forge tokens and log in as the sole admin, taking full control of the vitrine. | Move the secret to an environment variable; never commit credentials. | Small |
| C2 | **Default admin user seeded with known password**<br>`DataSeeder.java` creates `admin@bfc.com` / `admin123` when the users table is empty. | `bfc-backend/bfc/src/main/java/bfc/bfc/config/DataSeeder.java` – lines that encode `admin123` with BCrypt. | Since there is only one admin account, discovering this seed instantly compromises the entire site. | Remove the default admin seed, or require an explicit env flag to create it; use a random strong password. | Small |
| C3 | **Contact form messages readable/deletable by any user**<br>`SecurityConfig` permits all methods on `/api/contact/*`. | `bfc-backend/bfc/src/main/java/bfc/bfc/config/SecurityConfig.java` – `requestMatchers(HttpMethod.GET, "/contact").permitAll()` etc. | Any visitor can read or delete all submissions – data leakage on a public vitrine. | Add role‑based authorization; at minimum require authentication on contact endpoints. | Medium |

### High

| # | Problem | Evidence | Real‑world impact (vitrine context) | Suggested fix | Effort |
|---|---------|----------|-------------------------------------|---------------|--------|
| H1 | **Open CORS in development**<br>`app.cors.allowed-origins` includes many localhost origins; production allows the site domain. | `application-dev.properties` and `application.properties` – `app.cors.allowed-origins=...`. | In dev any local origin can call the API; in prod the origin is the vitrine’s domain. | Tighten CORS to only required origins; remove `*` and unused localhost entries. | Small |
| H2 | **`@CrossOrigin(origins="*")` on several controllers**<br>`CourseController`, `RepresentativeController` have `@CrossOrigin(origins = "*")`. | `CourseController.java` line 2; `RepresentativeController.java` line 3. | Relaxes CORS per‑endpoint beyond global config, potentially allowing unintended origins. | Remove per‑controller `@CrossOrigin` and rely on global config only. | Small |
| H3 | **Error messages leak sensitive data**<br>`server.error.include-message=always` and `spring.jpa.show-sql=true` in `application.properties`. | `application.properties` – `server.error.include-message=always`; `show-sql=true`. | Production error pages may expose SQL queries, stack traces, or internal paths – undesirable on a public vitrine. | Set `server.error.include-message=never` in prod; disable `show-sql` for production. | Small |
| H4 | **No rate limiting on auth/form endpoints**<br>Spring Security config has no rate filter for login, signup, contact forms. | `SecurityConfig.java` – no throttling config. | Brute‑force login or contact‑form spam is unrestricted; on a vitrine the admin account is the target. | Add Spring Security rate limiting or a reverse‑proxy (nginx) rate limit. | Medium |
| H5 | **File upload stores original extension, trusts client content‑type**<br>`FileUploadController` extracts extension from filename; no MIME verification. | `FileUploadController.java` – `extension = originalFilename.substring(...)`; no MIME check. | An attacker could upload a malicious `.html`/`.js` file served from `/uploads/` and executed in browsers. | Whitelist allowed extensions; validate `contentType` server‑side; store files outside web root and serve via a secure endpoint. | Medium |

### Medium

| # | Problem | Evidence | Real‑world impact (vitrine context) | Suggested fix | Effort |
|---|---------|----------|-------------------------------------|---------------|--------|
| M1 | **No database row‑level security / RLS**<br>JPA repositories expose `findAll`, `save`, `deleteById` with no per‑user filtering. | `UserRepository`, `CourseRepository`, `EnrollmentRepository` etc. – standard Spring Data JPA. | With only one admin the risk is lower, but any authenticated user could still query/modify any row (IDOR). | Add `@PreAuthorize` or Spring Data JPA `@Query` with user filters; consider PostgreSQL RLS if switching DB. | Large |
| M2 | **Insufficient password policy**<br>`UpdateProfileRequest` allows new password minimum 6 characters; no complexity requirements. | `UserService.java` – `if (newPassword.length() < 6) throw`. | Weak passwords may be guessed; since there is only one admin account, compromise is high‑impact. | Enforce minimum 12 characters + mixed case, numbers, symbols; use `PasswordValidator`. | Small |
| M3 | **No HTTP security headers in nginx config**<br>`nginx.conf` has no `add_header` for CSP, HSTS, X‑Content‑Type‑Options, X‑Frame‑Options. | `bfc-front/nginx.conf` – empty. | Browser protections against click‑jacking, MIME‑sniffing, protocol downgrade are missing. | Add recommended headers in nginx or via Spring Security filter. | Small |
| M4 | **Bundled secrets in frontend env**<br>`vite.config.ts` exposes `GEMINI_API_KEY` and `VITE_API_URL` to the browser bundle. | `vite.config.ts` – `define: { 'process.env.GEMINI_API_KEY': ... }`. | If the Gemini key is for a demo service, exposure may allow unauthorized API calls. | Move API keys to server‑only environment; do not bake into frontend bundle unless absolutely necessary. | Small |
| M5 | **Large unused dependencies**<br>`recharts@3.8.1`, `gsap@3.14.2`, `framer-motion@12.34.3` may not all be used. | `package.json` – listed deps. | Unused code increases bundle size and attack surface. | Audit imports and remove unused packages; run `vite build` and check bundle analyzer. | Medium |

### Low

| # | Problem | Evidence | Real‑world impact (vitrine context) | Suggested fix | Effort |
|---|---------|----------|-------------------------------------|---------------|--------|
| L1 | **Missing 404/500 pages for some routes**<br>Some route guards use `ErrorBoundary` but not all nested routes have fallbacks. | `App.tsx` – `ErrorBoundary` wraps some lazy routes; others navigate directly. | Users may see blank screens on unknown routes rather than a friendly 404. | Add a catch‑all route `<Route path="*" element={<h1>404</h1>}` and a static 500 page. | Small |
| L2 | **No `robots.txt` or `sitemap.xml` content generated dynamically**<br>SecurityConfig permits `/sitemap.xml` and `/robots.txt` but no actual files are created in the seed/build. | `SecurityConfig.java` – `permitAll()` for those paths; nginx proxies them to backend. | Search engines may not index the vitrine correctly. | Generate a sitemap from the backend and serve a basic `robots.txt`. | Small |
| L3 | **Mailto / phone links lack `rel=noopener` / `rel=noreferrer`** (minor UX). | Contact page HTML not reviewed extensively. | Clicking mailto/phone could open new windows without sandboxing. | Add `target="_blank" rel="noopener noreferrer"` where applicable. | Very Small |
| L4 | **Duplicate React copies – `dedupe` in Vite config**<br>Vite config already has `dedupe: ['react', 'react-dom']` – this is good, not a problem. | `vite.config.ts` – `dedupe`. | N/A (already handled). | Keep as is. | — |

---
## 3. Full Checklist (Pass / Fail / Not applicable)

| Category | Item | Status |
|----------|------|--------|
| **Secrets** | No hardcoded passwords/keys in code/git | **Fail** – JWT secret and admin password in source |
| **Authentication** | JWT secret externalized, strong, rotated | **Fail** – hardcoded in `application.properties` |
| **Sessions / Cookies** | Token storage method (localStorage vs httpOnly cookie) | **Fail** – `localStorage` exposed to XSS |
| **Authorization** | Per‑route access control (IDOR prevention) | **Fail** – many endpoints permitAll or no role checks |
| **Injection (SQL/NoSQL/Command)** | Parameterized queries, input validation | **Pass** – Spring Data JPA uses prepared statements; no raw SQL |
| **XSS** | Output encoding, CSP, sanitization | **Fail** – no CSP header, JWT in localStorage |
| **CSRF** | CSRF disabled / enabled per mode | **Fail** – `csrf().disabled()` in SecurityConfig |
| **SSRF / Open redirects** | URL validation on redirects | **Pass** – no redirect logic found |
| **Input validation** | Server‑side validation on all inputs | **Partial** – Bean Validation (`@Valid`) on DTOs; some controllers skip DTO |
| **File upload handling** | Type/size validation, storage outside web root | **Fail** – extension from filename, no MIME check, saved under `/uploads/` |
| **CORS** | Origins whitelist, credentials handling | **Partial** – global config allows specific origins; some controllers have `*` |
| **Security headers** | CSP, HSTS, X‑FN, X‑CTO | **Fail** – none in nginx or Spring Security |
| **HTTPS** | Enforced via HSTS, redirects | **Not applicable** – audit assumes HTTPS termination at reverse proxy |
| **Rate limiting** | Login, signup, forms, paid APIs | **Fail** – no rate limiting configured |
| **Database access rules** | RLS / Firebase rules present | **Not applicable** – MySQL, no RLS configured |
| **Vulnerable dependencies** | Run `npm audit` / `mvn dependency:audit` | **Undetermined** – not executed in this audit |
| **Error/leak logs** | Sensitive data not leaked in messages | **Fail** – `show-sql=true`, `include-message=always` |
| **Error handling** | 404/500 pages, graceful degradation | **Partial** – some ErrorBoundaries, missing catch‑all routes |
| **Accessibility** | Alt text, labels, contrast, keyboard | **Not verified** – quick review only |
| **SEO** | Titles, meta tags, sitemap, robots.txt | **Partial** – meta tags present; sitemap/robots not generated |
| **Code structure** | Dead code, tests, env config | **Partial** – tests exist (`BfcApplicationTests`); env config has defaults |
| **Performance** | Bundle sizes, lazy loading, caching | **Not measured** – build not run locally |
| **Images / fonts** | Lazy loading, optimal formats | **Not verified** – assets referenced from Unsplash; sizes unknown |

---
## 4. What Could Not Check

- Running `npm audit` or `mvn dependency:audit` to list vulnerable packages (requires network access and build environment).  
- Verifying runtime behavior (auth flows, rate limiting) without a running instance.  
- Measuring actual bundle sizes or performance metrics (build not executed).  
- Full accessibility audit (screen‑reader tests, contrast ratios).  
- Database‑level security evaluation (no RLS, but assumed MySQL without row‑level policies).  

---
## 5. Top 5 Things to Fix First (reflected for a single‑admin vitrine)

1. **Remove hardcoded JWT secret and admin password** – move to environment variables; never commit secrets. (Critical, effort: small) — the single admin account makes this the highest‑risk item.  
2. **Tighten authorization** – add `@PreAuthorize` or role checks on all CRUD endpoints; at minimum require authentication on contact, enrollment, course, and project APIs. (Critical, effort: medium) — prevents the sole admin from being the only protected account.  
3. **Add CSRF protection or switch to httpOnly cookies** – disable `csrf().disabled()` and use SameSite/Lax cookies for state‑changing requests. (Critical, effort: medium) — mitigates token‑theft risk for the single admin session.  
4. **Restrict file upload security** – whitelist allowed extensions, validate MIME type, store uploads outside the web root and serve via a controlled endpoint. (High, effort: medium) — prevents malicious file execution on the vitrine.  
5. **Add security headers** – CSP, HSTS, X‑Content‑Type‑Options, X‑Frame‑Options via nginx or a Spring Security filter. (High, effort: small) — hardens the public‑facing vitrine against common browser‑level attacks.

---
*End of audit report.*