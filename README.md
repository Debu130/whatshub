<p align="center">
  <img src="public/icons/logo-black.png" alt="WhatsHub Logo" width="96" />
</p>

<h1 align="center">WhatsHub — Multi-Session WhatsApp Web Wrapper & Manager</h1>

<p align="center">
  <a href="https://github.com/Debu130/whatshub/actions/workflows/ci.yml"><img src="https://github.com/Debu130/whatshub/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/Debu130/whatshub/raw/main/releases/WhatsHub-v1.1.0.apk"><img src="https://img.shields.io/badge/Android%20APK-Download%20v1.1.0-238636?logo=android&logoColor=white" alt="Download APK" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-green.svg" alt="License: MIT" /></a>
  <a href="https://nodejs.org/"><img src="https://img.shields.io/badge/Node.js-20%2B-339933?logo=node.js&logoColor=white" alt="Node.js 20+" /></a>
  <a href="#chosen-architecture-and-why"><img src="https://img.shields.io/badge/Cost-100%25%20Free%20%26%20OSS-238636.svg" alt="100% Free & OSS" /></a>
</p>

> ### 📲 Download Standalone Android APK (No Server Required)
> Just want to install and use WhatsHub on your phone or tablet?
> **[Download `WhatsHub-v1.1.0.apk` (Direct Download · 602 KB) →](https://github.com/Debu130/whatshub/raw/main/releases/WhatsHub-v1.1.0.apk)**
> - Runs **8 truly isolated WhatsApp Web sessions** directly on Android 9+ (`WebView.setDataDirectorySuffix` per OS process).
> - **~602 KB** lightweight native APK · Tablet & phone responsive · Animated black-logo intro · Green launcher icon · Summary stats · Safe `⋮` menu & swipe-left-to-delete.

A **100% free, open-source, self-hosted** Multi-Session WhatsApp Web Manager with a crisp **GitHub-inspired dark/light mobile-friendly UI**. Link multiple WhatsApp accounts via live QR codes, persist sessions locally across restarts, switch between isolated chat workspaces instantly, and safely log out anytime.

- **Zero paid APIs** · **Zero paid AI services** · **Zero third-party subscriptions**
- **Two ready-to-use modes:** Standalone **Android APK** (`android/`) **or** Self-Hosted **Node.js + Baileys Web App/PWA** (`src/` + `public/`)
- **Local persistence & security** (isolated auth state per account, optional PIN lock, Helmet CSP, rate limiting)

[Download APK](https://github.com/Debu130/whatshub/releases/latest) · [Quick Start (Web/Node)](#quick-start-free-local-setup) · [Build APK from Source](#build-the-android-apk-from-source) · [Android (Termux)](#running-on-android-termux) · [Docker](#docker-deployment-self-hosted) · [Contributing](CONTRIBUTING.md)

---

## Chosen Architecture (and Why)

| Approach | RAM per session | Mobile/Termux friendly? | Remote multi-device access? |
| --- | --- | --- | --- |
| Chromium / `whatsapp-web.js` | ~400–800 MB | ❌ Heavy | Requires VNC/server |
| Android WebView Wrapper | ~150–300 MB | Android only | ❌ Local only |
| **Node.js + `@whiskeysockets/baileys` + PWA (Chosen)** | **~30–50 MB** | **✅ Lightweight** | **✅ Works on any phone/browser** |

**WhatsHub** uses **`@whiskeysockets/baileys` v7** on a lightweight Express + Socket.IO backend paired with a zero-build Vanilla HTML/CSS/JS Progressive Web App frontend:
1. Each WhatsApp account runs as an **isolated socket instance** with its own auth keys under `data/sessions/<sessionId>/` and its own chat/message JSON cache under `data/store/<sessionId>.json`.
2. Restarting the server automatically restores all linked sessions without re-scanning QR codes.
3. Because there is no frontend bundler or Chromium dependency, you can run it smoothly on **Android (Termux)**, a laptop, a Raspberry Pi, or any free-tier Linux VM.

---

## Features

1. **Animated Splash Screen** — Clean animated intro transitioning smoothly into the Home Screen.
2. **GitHub-Style Home Screen** — Stacked horizontal repository/file-list bars with crisp borders, live status indicators (`Active`, `Awaiting QR scan`, `Reconnecting`, `Logged out`), unread counts, search filter, and Dark/Light theme toggle.
3. **Unlimited Multi-Account QR Linking** — Prominent `+` button (centered when empty, always displayed below the account list once accounts are added) opens a live, auto-refreshing QR code modal with optional custom labels.
4. **Account Saving & Instant Switching** — Automatically fetches the account's profile name, phone number, and avatar upon linking. Tap any bar (or use the top account switcher) to open that account's isolated chat workspace without logging out of other accounts.
5. **Persistence & Safe Logout** — Local auth state and recent message history survive restarts. Swipe left on mobile (or click the trash icon) to safely log out from WhatsApp and wipe local session credentials.
6. **Optional Remote Access PIN** — Set `APP_ACCESS_PIN` in `.env` to protect your instance with HMAC-derived tokens, Helmet security headers, and rate limiting.

---

## Folder Structure

```text
whatshub/
├── package.json
├── .env.example
├── .gitignore
├── Dockerfile
├── docker-compose.yml
├── LICENSE
├── README.md
├── src/
│   ├── server.js                 # Express + HTTP + Socket.IO entry point
│   ├── config.js                 # Environment config & safe path helpers
│   ├── middleware/
│   │   ├── security.js           # Helmet CSP, CORS, rate limiting, optional PIN auth
│   │   └── validate.js           # Session ID & JID validation/sanitization
│   ├── routes/
│   │   └── api.js                # REST API routes
│   └── services/
│       ├── accountStore.js       # Atomic JSON registry of linked accounts
│       ├── messageStore.js       # Per-account persistent chat/message store
│       └── sessionManager.js     # Multi-session Baileys lifecycle manager
├── public/
│   ├── index.html                # App shell (Splash, PIN Lock, Home, Chat, Modals)
│   ├── manifest.json             # PWA manifest
│   ├── sw.js                     # Offline shell service worker
│   ├── icons/
│   │   └── icon.svg              # Scalable app icon & favicon
│   ├── css/
│   │   ├── tokens.css            # GitHub-inspired Dark/Light design tokens
│   │   ├── base.css              # Reset, splash animation, modals, toasts
│   │   ├── home.css              # Account bar list, swipe-to-delete, QR modal
│   │   └── chat.css              # Responsive 2-pane / stacked mobile chat UI
│   └── js/
│       ├── api.js                # REST fetch wrapper
│       ├── utils.js              # Escaping, timestamps, toasts, swipe helper
│       ├── socket.js             # Socket.IO client & event bus
│       ├── splash.js             # Splash screen controller
│       ├── qrModal.js            # Live QR linking modal
│       ├── homeView.js           # GitHub-style Home Screen view
│       ├── chatView.js           # Isolated chat workspace view
│       └── app.js                # Main router/orchestrator
└── data/                         # Runtime storage (gitignored!)
    ├── .gitkeep
    ├── sessions/                 # Per-account Baileys auth keys
    └── store/                    # Per-account chat & message caches
```

---

## Quick Start (Free Local Setup)

### Prerequisites
- **Node.js 20+** (`node -v`)
- **npm** (`npm -v`)
- A phone with WhatsApp to scan the QR code

### 1. Clone & Install

```bash
git clone https://github.com/Debu130/whatshub.git
cd whatshub
npm install
```

### 2. Configure Environment (Optional)

```bash
cp .env.example .env
```

Edit `.env` if you want to set a custom port or enable a security PIN (`APP_ACCESS_PIN=123456`).

### 3. Run the App

```bash
npm start
```

Open **`http://localhost:3000`** in your browser.
- On the same Wi-Fi network, open `http://<YOUR_LOCAL_IP>:3000` on your phone.
- Tap **"Add to Home Screen"** in your mobile browser to install WhatsHub as a standalone app.

For development with auto-reload:

```bash
npm run dev
```

---

## Build the Android APK from Source

Requires **OpenJDK 17+** and the **Android SDK** (`platforms/android-35` and `build-tools/35.0.0`):

```bash
export ANDROID_HOME=/path/to/android-sdk
bash android/build-apk.sh
```

The signed, zipaligned APK is written to:
`android/build/WhatsHub-v1.0.0.apk`

---

## Running on Android (Termux)

1. Install **Termux** from F-Droid (free & open-source).
2. Run:
   ```bash
   pkg update && pkg upgrade -y
   pkg install git nodejs-lts -y
   git clone https://github.com/Debu130/whatshub.git
   cd whatshub
   npm install
   npm start
   ```
3. Open `http://localhost:3000` in Chrome or Brave on your phone and add it to your Home Screen.

---

## Docker Deployment (Self-Hosted)

```bash
docker compose up -d --build
```

Sessions and message caches are mounted to `./data` so they persist across container rebuilds and updates.

---

## REST API Overview

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/health` | Health check & auth status |
| `POST` | `/api/auth/verify` | Verify optional PIN and obtain session token |
| `GET` | `/api/accounts` | List all saved/linking accounts |
| `POST` | `/api/accounts` | Create new session slot & generate QR |
| `GET` | `/api/accounts/:id` | Get single account details |
| `PATCH` | `/api/accounts/:id` | Update optional custom label |
| `GET` | `/api/accounts/:id/qr` | Fetch latest QR code data URL |
| `POST` | `/api/accounts/:id/reconnect` | Reconnect or regenerate QR |
| `DELETE` | `/api/accounts/:id` | Safely log out & wipe local session data |
| `GET` | `/api/accounts/:id/chats` | List/search chats for an account |
| `GET` | `/api/accounts/:id/chats/:jid/messages` | Get recent messages for a chat |
| `POST` | `/api/accounts/:id/chats/:jid/read` | Mark a chat as read locally |
| `POST` | `/api/accounts/:id/messages` | Send a text message (`{ to, text }`) |

---

## Security Best Practices

- **Never commit `data/` or `.env`** — both are excluded by `.gitignore`. Your `data/sessions/` directory contains live WhatsApp authentication keys.
- **Set `APP_ACCESS_PIN`** before exposing WhatsHub outside `localhost` or a trusted home LAN.
- **Use HTTPS** (e.g., via a free reverse proxy like Caddy or Cloudflare Tunnel) when accessing remotely over the internet.

---

## License

Released under the [MIT License](LICENSE). Use, modify, and self-host freely.

> *Disclaimer:* WhatsHub is an independent open-source project and is not affiliated with, endorsed by, or officially connected to WhatsApp or Meta.
