# DayLedger PWA

Standalone, mobile-first Progressive Web App (PWA) for daily tasks, timed reminders, habit & milestone tracking, deep focus, and an 8:30 PM end-of-day rollover ritual.

Built with strict relative paths (`./`) and `.nojekyll` so it deploys cleanly on both **GitHub Pages** (`https://<username>.github.io/<repo>/`) and **Cloudflare Pages** (`/`).

## Repository Structure
- `index.html` — Complete DayLedger PWA (Today, Tasks & Reminders, Tracking & Focus, End My Day)
- `manifest.json` — Subpath-safe PWA manifest (`start_url: "./"`, `scope: "./"`)
- `sw.js` — Offline-ready Service Worker (`dayledger-pro-v4`) with navigation fallback
- `icon-192.png` / `icon-512.png` — Maskable PWA icons
- `.nojekyll` — Disables Jekyll processing on GitHub Pages
- `.gitignore` — Standard OS/editor ignores
- `dayledger_agy_handoff.md` — Architecture & upgrade brief for Antigravity CLI (`agy`)

## Push to Your GitHub Repository
Unzip this folder, then run inside it:

```bash
git init -b main
git add .
git commit -m "Initial commit: DayLedger PWA"
git remote add origin https://github.com/<your-username>/<your-repo>.git
git push -u origin main
```

Or upload all files directly via **Add file → Upload files** in your new GitHub repo.

## Deploy as a Live PWA

### Option A: GitHub Pages
1. Open your repo on GitHub → **Settings → Pages**.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch**.
3. Select branch **`main`** and folder **`/ (root)`**, then click **Save**.
4. Open the generated `https://<your-username>.github.io/<your-repo>/` URL on your phone and tap **Share → Add to Home Screen** (iOS Safari) or **Install App** (Android Chrome).

### Option B: Cloudflare Pages
1. Open **Cloudflare Dashboard → Workers & Pages → Create → Pages → Import an existing Git repository**.
2. Select this repository.
3. Leave **Build command** blank and set **Build output directory** to `/`.
4. Click **Save and Deploy**.
