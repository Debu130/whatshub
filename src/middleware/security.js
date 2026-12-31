import crypto from 'node:crypto';
import helmet from 'helmet';
import cors from 'cors';
import rateLimit from 'express-rate-limit';
import { config } from '../config.js';

/**
 * Constant-time PIN comparison to prevent timing side-channels.
 */
export function verifyPinValue(candidate) {
  if (!config.accessPin) return true;
  if (typeof candidate !== 'string' || !candidate.length) return false;
  const expectedBuf = Buffer.from(config.accessPin, 'utf8');
  const candidateBuf = Buffer.from(candidate, 'utf8');
  if (expectedBuf.length !== candidateBuf.length) return false;
  return crypto.timingSafeEqual(expectedBuf, candidateBuf);
}

/**
 * Computes a deterministic session token from the configured PIN so browsers
 * don't need to store the raw PIN in localStorage.
 */
export function deriveAuthToken(pin) {
  if (!pin) return '';
  return crypto
    .createHmac('sha256', 'whatshub-session-token-v1')
    .update(pin)
    .digest('hex');
}

export function verifyAuthToken(token) {
  if (!config.accessPin) return true;
  if (typeof token !== 'string' || !token.length) return false;
  const expected = deriveAuthToken(config.accessPin);
  const expectedBuf = Buffer.from(expected, 'utf8');
  const tokenBuf = Buffer.from(token, 'utf8');
  if (expectedBuf.length !== tokenBuf.length) return false;
  return crypto.timingSafeEqual(expectedBuf, tokenBuf);
}

export function createHelmetMiddleware() {
  return helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'self'"],
        scriptSrc: ["'self'"],
        styleSrc: ["'self'", "'unsafe-inline'", 'https://fonts.googleapis.com'],
        fontSrc: ["'self'", 'https://fonts.gstatic.com', 'data:'],
        imgSrc: ["'self'", 'data:', 'blob:', 'https://*.whatsapp.net', 'https://pps.whatsapp.net'],
        connectSrc: ["'self'", 'ws:', 'wss:'],
        manifestSrc: ["'self'"],
        workerSrc: ["'self'"],
        objectSrc: ["'none'"],
        frameAncestors: ["'self'"],
        baseUri: ["'self'"],
        upgradeInsecureRequests: null,
      },
    },
    crossOriginEmbedderPolicy: false,
    crossOriginResourcePolicy: { policy: 'cross-origin' },
  });
}

export function createCorsMiddleware() {
  return cors({
    origin: config.corsOrigins,
    methods: ['GET', 'POST', 'PATCH', 'DELETE', 'OPTIONS'],
    allowedHeaders: ['Content-Type', 'X-WhatsHub-Token'],
    credentials: false,
  });
}

export const apiRateLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 240,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: 'Too many requests. Please slow down and try again.' },
});

export const authRateLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 20,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: 'Too many PIN attempts. Please wait 15 minutes.' },
});

export function requireAuth(req, res, next) {
  if (!config.accessPin) return next();
  const token = req.get('X-WhatsHub-Token') || '';
  if (!verifyAuthToken(token)) {
    return res.status(401).json({
      error: 'Authentication required.',
      authRequired: true,
    });
  }
  return next();
}

export function socketAuthMiddleware(socket, next) {
  if (!config.accessPin) return next();
  const token = socket.handshake.auth?.token || '';
  if (!verifyAuthToken(token)) {
    return next(new Error('AUTH_REQUIRED'));
  }
  return next();
}
