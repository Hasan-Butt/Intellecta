# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Intellecta is an intelligent study companion app with gamification, analytics, and study management. It is a monorepo with two separate projects:

- `intellecta-frontend/` — React SPA (Create React App)
- `intellecta-backend/` — Spring Boot REST API

## Commands

### Frontend (`cd intellecta-frontend`)

```bash
npm start        # Dev server on http://localhost:3000
npm run build    # Production build
npm test         # Run tests (interactive watch mode)
npm run test:ci  # Run all tests once, as CI does
```

### Backend (`cd intellecta-backend`)

```bash
./mvnw spring-boot:run   # Dev server on http://localhost:8080
./mvnw test              # Run all tests (in-memory database, no setup needed)
./mvnw clean package     # Build JAR
```

The backend requires a SQL Server instance. Dev DB config is in `src/main/resources/application-dev.properties` (connection string, username, password). The active profile is always `dev`.

## Architecture

### Frontend

**Entry points and routing:**
- `src/App.jsx` — thin BrowserRouter wrapper only; add global providers here
- `src/AppRoutes.jsx` — all route definitions; two protected groups: `STUDENT` and `ADMIN`
- `src/components/ProtectedRoute.jsx` — role-based auth guard; calls `GET /api/auth/me` on every mount to verify the session cookie

**API and auth:**
- `src/services/api.js` — central Axios instance targeting `http://localhost:8080/api` with `withCredentials: true` (required for the HttpOnly JWT cookie). Auto-redirects to `/login` on 401/403 for non-auth requests.
- `src/utils/auth.js` — in-memory auth state (userId, role). Populated after `ProtectedRoute` resolves. Use `getUserId()` / `getRole()` / `logout()` from here throughout the app.
- Auth state is **not** persisted to localStorage; it lives only in memory and is re-fetched on each protected page load.

**Pages:** One folder per feature under `src/pages/`; admin pages live in `src/pages/Admin/`.

**UI conventions:**
- Shadcn/ui-style component primitives live in `src/components/ui/` (Button, Input, Label, etc.)
- Two sidebar components: `components/dashboard/Sidebar.jsx` (admin), `components/dashboard/StudentSidebar.jsx` (student)
- Tailwind CSS v3 for styling; global styles in `src/styles/global.css`
- `lucide-react` for icons, `framer-motion` for animations, `recharts` for charts, `sweetalert2` for modals/toasts

**Service layer:** Each feature has a service file under `src/services/` (e.g. `quizService.js`, `notesService.js`) that wraps the central `api` instance.

**Themes** (`light`, `dark`, `playful`): `ThemeContext` puts the theme on `<html>` and `<body>` and saves it to the user's account; `public/theme.js` applies it before React loads. When adding or changing a page:
- Never write a purple as a hex value. Use a `brand-*` class (`bg-brand-570`, `text-brand-570`), `rgb(var(--brand-570))` in inline styles, or a semantic token from `src/styles/global.css` such as `var(--primary-accent-text)`. Every shade is in `brand-colors.js`; `src/styles/theme.test.js` fails on new hardcoded purples.
- Text on a solid accent fill is `text-white` or `var(--on-brand)`. Playful turns both navy, because white on bright orange is hard to read.
- Playful's own look (thick edges, press effect, font) is all in `src/styles/playful.css`.

### Backend

**Package:** `com.intellecta.intellecta_backend`

**Layer structure:**
- `controller/` — REST controllers mapping to `/api/**`
- `service/` — Service interfaces + implementations (pattern: `XService.java` interface + `XServiceImpl.java`)
- `repository/` — Spring Data JPA repositories
- `model/` — JPA entities (mapped to SQL Server via Hibernate `ddl-auto=update`)
- `dto/request/` and `dto/response/` — separate DTOs for inbound and outbound data
- `config/` — `SecurityConfig` (including CORS), `GlobalExceptionHandler`, startup seeders and backfills
- `filter/JwtAuthFilter.java` — JWT extraction and validation per request
- `enums/` — `UserRoles`, `BadgeType`, `TopicStatus`, etc.
- `util/` — `JwtUtil`, `LevelUtils`, `ResourceLinkConverter`

**Security:**
- `intellecta-frontend/vercel.json` sets the site's security headers. Its Content-Security-Policy blocks everything it does not list: when a page needs a new outside script, frame, font, stylesheet or API, or the backend's address changes, add the host there. Scripts must be files, never inline in `public/*.html`.
- JWT is stored in an HttpOnly cookie (not Authorization header), so `withCredentials: true` is mandatory on the frontend.
- Sessions are stateless (`SessionCreationPolicy.STATELESS`).
- Public endpoints: see `SecurityConfig`.
- Admin-only: `/api/admin/**`, POST/PUT/DELETE on `/api/content/**`, POST `/api/quizzes`.
- CORS allows `CORS_ALLOWED_ORIGIN` (default `http://localhost:3000`); see `SecurityConfig`.

**File uploads:** The browser uploads to the UploadThing CDN using a presigned URL from `POST /api/uploadthing/presign` (see `src/utils/uploadthing.js`). The backend no longer serves files from `uploads/`.

**AI:** Everything goes through `AiService` in the backend `ai` package, which checks the key and the per-user daily limit. A provider implements `AiProvider`; `AI_PROVIDER`, `AI_API_KEY`, `AI_MODEL` and `AI_DAILY_LIMIT` configure it. AI output is always a draft the student reviews before anything is saved.

**Reminders:** `ReminderJob` in the backend `reminder` package sends each device one push message a day; `public/service-worker.js` shows it. The service worker never caches the app. Setup: `docs/reminders-setup.md`.

**Key dependencies:** Spring Boot 4.0.3, Java 21, JJWT 0.11.5, google-api-client 2.2.0 (for Google OAuth token verification), Lombok, Microsoft SQL Server JDBC.
