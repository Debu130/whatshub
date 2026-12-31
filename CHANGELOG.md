# Changelog

All notable changes to **WhatsHub** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-31

### Added
- **Multi-Session Engine**: Pure Node.js ESM backend powered by `@whiskeysockets/baileys` v7 with isolated per-account authentication state (`data/sessions/<id>/`) and local JSON chat/message caches (`data/store/<id>.json`).
- **Animated Splash Screen**: Modern pulsing intro transitioning smoothly into the Home Screen.
- **GitHub-Style Home Screen**: Clean Dark/Light mode interface with stacked horizontal account bars, live status dots, unread badges, search filter, and mobile swipe-left-to-delete.
- **Live Multi-Account QR Linking**: Prominent `+` button (centered when empty, persistent below account bars once linked) opening a live QR modal with custom labels and auto-refresh.
- **Isolated Chat Workspace**: Responsive two-pane desktop / stacked mobile chat UI with account switcher dropdown, real-time Socket.IO messaging, and "New Chat" modal.
- **Security & Persistence**: Optional `APP_ACCESS_PIN` with HMAC token derivation, Helmet CSP, CORS, rate limiting, path traversal protection, and graceful shutdown.
- **Self-Hosting & PWA**: Installable PWA manifest and offline shell service worker, `Dockerfile`, `docker-compose.yml`, Termux guide, and GitHub Actions CI workflow (Node 20 & 22).
