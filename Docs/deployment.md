# Deploying ParkAssist: Vercel (frontend) + Render (backend and database)

Vercel hosts the React frontend. The Java backend and PostgreSQL run on Render, because Vercel cannot run a Java server or keep WebSocket connections open.

```
Browser ──► Vercel (React app)  ──API calls and WebSocket──►  Render (Spring Boot)  ──►  Render PostgreSQL
```

## 1. Backend and database on Render

1. Push this repository to GitHub (the changes must be on the `main` branch).
2. On [render.com](https://render.com): **New → Blueprint**, pick the repository. Render reads `render.yaml` and creates the `parkassist-api` web service (Docker, from `backend/Dockerfile`) and the `parkassist-db` PostgreSQL database.
3. When asked, fill in the variables:

| Variable | Value |
|---|---|
| `PARKASSIST_JWT_SECRET` | Base64 of at least 32 random bytes. In PowerShell: `[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))` |
| `PARKASSIST_CORS_ORIGINS` | Your Vercel address, e.g. `https://parkassist.vercel.app` (several, separated by commas). Without it the browser blocks every call |
| `PARKASSIST_SUPER_ADMIN_USERNAME` | Super Admin username, e.g. `platform.owner` |
| `PARKASSIST_SUPER_ADMIN_PASSWORD` | 12+ characters with upper, lower, digit and symbol. Remove it from Render after the first start |

4. Wait for the first deploy (a few minutes) and note the address, e.g. `https://parkassist-api.onrender.com`. Open `/v3/api-docs` on it: JSON means the backend is up.
5. Optional: load the demo data. In the Render dashboard open the database → **Connect** → copy the *External* connection command and run it with the script:

```bat
psql "<external connection string>" -f database\mall-demo-data.sql
```

The script expects facility users to exist (see `Docs/demo-guide.md`).

Notes on the free plan:
- The service sleeps after about 15 minutes without traffic, so the first request after a pause takes about a minute.
- The free database expires after a limited period. For a longer demo use a paid plan or another PostgreSQL host.

## 2. Frontend on Vercel

1. In Vercel: **Add New → Project**, import the repository.
2. Settings:
   - **Root Directory:** `frontend`
   - **Framework Preset:** Vite (the build command and output folder come from `frontend/vercel.json`)
   - **Environment variable:** `VITE_API_URL` = the Render address from step 1.4, with no trailing slash
3. Deploy. Open the Vercel address; the sign-in page should load and signing in should work.
4. If sign-in shows a network or CORS error, check that `PARKASSIST_CORS_ORIGINS` on Render is exactly the Vercel address (same `https://`, no trailing slash), and redeploy the backend.

`VITE_API_URL` is read when the frontend is built, so after changing it redeploy the frontend on Vercel.

## 3. Checklist

- [ ] `https://<render>/v3/api-docs` returns JSON
- [ ] `https://<vercel>/super-admin/login` loads (a refresh on any page must not show a 404)
- [ ] Super Admin sign-in works with the username and password you set
- [ ] Live availability on the entry console updates (the WebSocket uses `wss://` automatically for an `https://` backend)
