# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in **WhatsHub**, please **do not** open a public issue with exploit details.

Instead, report it privately via **GitHub Security Advisories** (`Security` tab → `Report a vulnerability`) on this repository. Include:
- A clear description of the issue and its potential impact.
- Minimal steps to reproduce.
- Any suggested fix or mitigation.

We will acknowledge and investigate reports as quickly as possible.

## Safe Self-Hosting Guidelines

- **Protect your `data/` directory**: `data/sessions/` contains live WhatsApp authentication keys. Never commit, upload, or share it.
- **Set `APP_ACCESS_PIN`**: Always configure a strong `APP_ACCESS_PIN` in `.env` when exposing WhatsHub beyond `localhost` or a trusted private LAN.
- **Use HTTPS**: Place WhatsHub behind a free TLS reverse proxy (such as Caddy, Nginx + Let's Encrypt, or Cloudflare Tunnel) before accessing it over the public internet.
- **Keep dependencies updated**: Periodically run `npm update` and restart WhatsHub to pick up upstream security fixes.
