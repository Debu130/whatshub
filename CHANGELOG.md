# Changelog

All notable changes to **WhatsHub** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.1.0] - 2026-12-31

### Improved
- **Tablet & Phone Responsive Homepage**: Centered `720dp` max-width layout on tablets, safe-area padding on notched phones, crisp GitHub-style **Summary Stats Strip** (`Linked`, `Total`, `Free Slots` on Android; `Active`, `Linked`, `Unread` on Web), and thumb-friendly floating **`+`** button.
- **Smoother Native Android Interactions**: Added native `RippleDrawable` touch feedback on all cards/buttons, staggered fade/slide-up entrance animation, `44dp+` touch targets, and a safe `⋮` overflow menu (`Open`, `Rename`, `Log Out & Wipe`) alongside swipe-left-to-delete.
- **Enhanced Splash & Session Screen**: Soft emerald radial glow on the animated black-logo splash screen, smooth black-logo loading overlay when opening WhatsApp Web sessions, `Fit` ↔ `100%` zoom toggle for easy reading on phones & tablets, and a clean offline Retry screen.
- **PWA Update**: Bumped service worker cache (`whatshub-shell-v3`) with safe-area insets and summary stats strip.

## [1.0.0] - 2026-12-31

### Added
- **Multi-Session Engine**: Pure Node.js ESM backend powered by `@whiskeysockets/baileys` v7 with isolated per-account authentication state (`data/sessions/<id>/`) and local JSON chat/message caches (`data/store/<id>.json`).
- **Animated Splash Screen**: Modern pulsing intro transitioning smoothly into the Home Screen.
- **GitHub-Style Home Screen**: Clean Dark/Light mode interface with stacked horizontal account bars, live status dots, unread badges, search filter, and mobile swipe-left-to-delete.
- **Live Multi-Account QR Linking**: Prominent `+` button (centered when empty, persistent below account bars once linked) opening a live QR modal with custom labels and auto-refresh.
- **Isolated Chat Workspace**: Responsive two-pane desktop / stacked mobile chat UI with account switcher dropdown, real-time Socket.IO messaging, and "New Chat" modal.
- **Security & Persistence**: Optional `APP_ACCESS_PIN` with HMAC token derivation, Helmet CSP, CORS, rate limiting, path traversal protection, and graceful shutdown.
- **Self-Hosting & PWA**: Installable PWA manifest and offline shell service worker, `Dockerfile`, `docker-compose.yml`, Termux guide, and GitHub Actions CI workflow (Node 20 & 22).
