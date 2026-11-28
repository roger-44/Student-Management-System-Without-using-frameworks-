# Student Management System

Full-stack CRUD web application built with vanilla Java (Jakarta Servlets on Tomcat 10.1), vanilla HTML/CSS/JavaScript, MySQL / TiDB Cloud, JWT authentication, and Google OAuth 2.0 (Sign In with Google) — with zero frameworks.

## Project Structure

- `src/main/java/com/student/`
  - `model/Student.java`, `model/User.java` — data models and grade calculation (`A+` to `F`)
  - `util/DBConnection.java` — environment-driven JDBC configuration (local MySQL & TiDB Cloud SSL)
  - `util/JwtUtil.java` — HS256 JWT creation and verification
  - `util/PasswordUtil.java` — PBKDF2WithHmacSHA256 password hashing
  - `util/GoogleAuthVerifier.java` — Google ID token RS256 verification via Google JWKS
  - `util/JsonUtil.java`, `util/HttpUtil.java` — pure-Java JSON parsing/serialization and HTTP helpers
  - `dao/UserDAO.java`, `dao/StudentDAO.java` — parameterized SQL queries + automatic schema setup
  - `filter/CorsFilter.java`, `filter/AuthFilter.java` — CORS headers + JWT route protection
  - `servlet/AuthServlet.java` — `/auth/register`, `/auth/login`, `/auth/google`, `/auth/me`, `/auth/config`
  - `servlet/StudentServlet.java` — `/students` REST JSON API scoped to the authenticated user
  - `servlet/HealthServlet.java` — `/health` readiness endpoint
  - `listener/AppStartupListener.java` — initializes `users` and `students` tables on startup
- `src/main/webapp/` — static frontend (`index.html`, `css/style.css`, `js/config.js`, `js/app.js`)
- `sql/schema.sql` — MySQL / TiDB schema
- `pom.xml`, `Dockerfile`, `render.yaml` — backend build & Render deployment
- `vercel.json` — Vercel static frontend deployment

---

## 1. Set Up TiDB Cloud (Serverless)

1. Create a free **TiDB Cloud Starter** cluster.
2. In the **SQL Editor**, run `sql/schema.sql` (`CREATE DATABASE IF NOT EXISTS student_db`, `users`, and `students`).
3. Ensure **Networking** allows `0.0.0.0/0` so Render can connect, and save `DB_HOST`, `DB_PORT` (`4000`), `DB_USER`, and `DB_PASSWORD`.

---

## 2. Set Up Google OAuth 2.0 Client ID

1. Open [Google Cloud Console -> APIs & Services -> Credentials](https://console.cloud.google.com/apis/credentials).
2. Configure the **OAuth consent screen** (External, add your app name and email).
3. Create an **OAuth 2.0 Client ID** of type **Web application**.
4. Under **Authorized JavaScript origins**, add:
   - Your Vercel URL: `https://<your-app>.vercel.app`
   - Optional for local testing: `http://localhost:8080`
5. Copy the generated **Client ID** (`...apps.googleusercontent.com`) into `GOOGLE_CLIENT_ID` on Render (and optionally Vercel).

---

## 3. Deploy Backend on Render

1. Connect your GitHub repository in Render as a **Docker** Web Service (`Health Check Path: /health`).
2. Set **Environment Variables**:
   - `DB_HOST`, `DB_PORT=4000`, `DB_NAME=student_db`, `DB_USER`, `DB_PASSWORD`, `DB_SSL_MODE=VERIFY_IDENTITY`
   - `JWT_SECRET` — strong random secret string (so JWT sessions persist across restarts)
   - `GOOGLE_CLIENT_ID` — your Google Web Client ID
   - `ALLOWED_ORIGIN` — your Vercel URL (`https://<your-app>.vercel.app`, or `*` while testing)
3. Verify `https://<your-render-service>.onrender.com/health` returns `{"status":"ok","database":"connected"}`.

---

## 4. Deploy Frontend on Vercel

1. Import the GitHub repository into Vercel (`vercel.json` builds `dist/` with only `index.html`, `css/`, and `js/`).
2. Add **Environment Variable**:
   - `API_BASE_URL` = `https://<your-render-service>.onrender.com` (no trailing slash)
3. Deploy, then update `ALLOWED_ORIGIN` in Render and **Authorized JavaScript origins** in Google Cloud Console with your Vercel URL.
