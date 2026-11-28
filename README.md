# Student Management System

Full-stack CRUD web application built with vanilla HTML/CSS/JavaScript, Jakarta Servlets (Tomcat 10.1), JDBC, and MySQL / TiDB Cloud, secured with stateless HS256 JWT authentication and PBKDF2 password hashing (zero external frameworks).

## Project Structure

- `src/main/java/com/student/`
  - `model/Student.java`, `model/User.java` — data models and grade calculation (`A+` to `F`)
  - `util/DBConnection.java` — environment-driven JDBC configuration (local MySQL & TiDB Cloud SSL)
  - `util/PasswordUtil.java` — salted `PBKDF2WithHmacSHA256` password hashing
  - `util/JwtUtil.java` — HS256 JWT generation & verification via Java standard crypto
  - `util/JsonUtil.java` — shared JSON parsing, escaping, and HTTP response helpers
  - `dao/StudentDAO.java`, `dao/UserDAO.java` — parameterized JDBC CRUD + automatic table creation
  - `servlet/AuthServlet.java` — `/auth/register`, `/auth/login`, and `/auth/me`
  - `servlet/StudentServlet.java` — `/students` REST JSON API (`GET`, `POST`, `PUT`, `DELETE`)
  - `servlet/HealthServlet.java` — `/health` readiness endpoint
  - `filter/CorsFilter.java`, `filter/AuthFilter.java` — CORS headers (`ALLOWED_ORIGIN`) and Bearer JWT protection
  - `listener/AppStartupListener.java` — creates `students` and `users` tables on startup if missing
- `src/main/webapp/` — static frontend (`index.html`, `css/style.css`, `js/config.js`, `js/app.js`)
- `sql/schema.sql` — MySQL / TiDB schema
- `pom.xml`, `Dockerfile`, `render.yaml` — backend build & Render deployment
- `vercel.json` — Vercel static frontend deployment

---

## 1. Set Up TiDB Cloud (Starter / Serverless)

1. Create a free **TiDB Cloud Starter** instance in [TiDB Cloud](https://tidbcloud.com/).
2. Run `sql/schema.sql` in the TiDB **SQL Editor** to create `student_db`, `students`, and `users` (the backend also auto-creates missing tables on startup once `student_db` exists).
3. Copy your connection parameters from **Connect -> Java(MySQL Connector)**:
   - `DB_HOST`: e.g. `gateway01.ap-southeast-1.prod.aws.tidbcloud.com`
   - `DB_PORT`: `4000`
   - `DB_NAME`: `student_db`
   - `DB_USER`: e.g. `<prefix>.root`
   - `DB_PASSWORD`: generated password
   - `DB_SSL_MODE`: `VERIFY_IDENTITY`

---

## 2. Deploy Backend on Render

1. Push this repository to GitHub.
2. In Render, create a **New Web Service** (or **Blueprint** using `render.yaml`) with **Docker** runtime and **Health Check Path** `/health`.
3. Set the environment variables in Render:
   - `DB_HOST`
   - `DB_PORT` = `4000`
   - `DB_NAME` = `student_db`
   - `DB_USER`
   - `DB_PASSWORD`
   - `DB_SSL_MODE` = `VERIFY_IDENTITY`
   - `JWT_SECRET` = a long random secret string (e.g. 32+ random characters)
   - `ALLOWED_ORIGIN` = your Vercel URL (e.g. `https://your-app.vercel.app`, or `*` while testing)
4. Verify deployment at `https://<your-render-service>.onrender.com/health`.

---

## 3. Deploy Frontend on Vercel

1. Import the same GitHub repository into Vercel (`vercel.json` automatically outputs only `index.html`, `css/`, and `js/` into `dist/`).
2. In Vercel **Project Settings -> Environment Variables**, add:
   - `API_BASE_URL` = `https://<your-render-service>.onrender.com` (no trailing slash)
3. Deploy (or redeploy after setting `API_BASE_URL`).
4. Update `ALLOWED_ORIGIN` on Render to your exact Vercel URL.
