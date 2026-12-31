# Contributing to WhatsHub

Thank you for your interest in contributing to **WhatsHub**! This project is committed to staying **100% free, open-source, lightweight, and self-hostable**.

## Guiding Principles

1. **Zero Paid Dependencies**: Do not introduce paid APIs, paid AI services, or third-party subscriptions.
2. **Lightweight Footprint**: Keep runtime memory and CPU low so WhatsHub continues to run smoothly on Android (Termux), Raspberry Pi, and modest VMs.
3. **Security First**: Never log or commit session credentials, phone numbers, or tokens. Always validate inputs and preserve path-traversal protections.
4. **Clean, Zero-Build Frontend**: Keep the UI in clean Vanilla HTML, CSS, and ES Modules so anyone can edit and run it directly—even from a mobile IDE.

## Development Workflow

1. Fork the repository and create a feature branch:
   ```bash
   git checkout -b feat/my-improvement
   ```
2. Install dependencies:
   ```bash
   npm install
   ```
3. Run locally with auto-reload:
   ```bash
   npm run dev
   ```
4. Verify syntax checks before committing:
   ```bash
   npm run check
   for f in public/js/*.js public/sw.js; do node --check "$f"; done
   ```
5. Commit your changes with clear messages and open a Pull Request using the PR template.

## Reporting Bugs & Requesting Features

Please use the provided GitHub Issue Templates so reports include the running environment (Linux/Windows/Termux/Docker), Node.js version, and reproduction steps.
