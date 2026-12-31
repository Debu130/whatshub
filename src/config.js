import path from 'node:path';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';

dotenv.config();

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
export const ROOT_DIR = path.resolve(__dirname, '..');

function parseOrigins(raw) {
  if (!raw || raw.trim() === '*') return '*';
  return raw
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
}

const dataDir = path.resolve(ROOT_DIR, process.env.DATA_DIR || './data');

export const config = {
  port: Number.parseInt(process.env.PORT || '3000', 10),
  host: process.env.HOST || '0.0.0.0',
  nodeEnv: process.env.NODE_ENV || 'production',
  publicDir: path.join(ROOT_DIR, 'public'),
  dataDir,
  sessionsDir: path.join(dataDir, 'sessions'),
  storeDir: path.join(dataDir, 'store'),
  accountsFile: path.join(dataDir, 'accounts.json'),
  accessPin: (process.env.APP_ACCESS_PIN || '').trim(),
  corsOrigins: parseOrigins(process.env.CORS_ORIGINS),
  logLevel: process.env.LOG_LEVEL || 'info',
  baileysLogLevel: process.env.BAILEYS_LOG_LEVEL || 'silent',
  maxMessagesPerChat: Math.max(
    20,
    Number.parseInt(process.env.MAX_MESSAGES_PER_CHAT || '150', 10)
  ),
  autoRestoreSessions:
    (process.env.AUTO_RESTORE_SESSIONS || 'true').toLowerCase() !== 'false',
  clientBrowserName: process.env.CLIENT_BROWSER_NAME || 'WhatsHub',
  clientOsName: process.env.CLIENT_OS_NAME || 'Multi-Session Manager',
};

export function ensureDirectories() {
  for (const dir of [config.dataDir, config.sessionsDir, config.storeDir]) {
    fs.mkdirSync(dir, { recursive: true });
  }
}

/**
 * Resolves a path strictly inside `baseDir` to prevent path traversal attacks.
 */
export function safeResolveInside(baseDir, segment) {
  const resolvedBase = path.resolve(baseDir);
  const resolvedTarget = path.resolve(resolvedBase, segment);
  if (
    resolvedTarget === resolvedBase ||
    !resolvedTarget.startsWith(resolvedBase + path.sep)
  ) {
    throw new Error('Invalid path segment');
  }
  return resolvedTarget;
}
