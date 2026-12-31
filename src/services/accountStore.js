import fs from 'node:fs';
import path from 'node:path';
import { config } from '../config.js';

/**
 * Lightweight, atomic JSON store for linked WhatsApp account metadata.
 * Credentials are NOT stored here; they live isolated per account in data/sessions/<id>/.
 */
export class AccountStore {
  constructor(filePath = config.accountsFile) {
    this.filePath = filePath;
    this.accounts = new Map();
    this._load();
  }

  _load() {
    try {
      if (!fs.existsSync(this.filePath)) {
        return;
      }
      const raw = fs.readFileSync(this.filePath, 'utf8');
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) {
        for (const item of parsed) {
          if (item && typeof item.id === 'string') {
            this.accounts.set(item.id, item);
          }
        }
      }
    } catch {
      this.accounts = new Map();
    }
  }

  _persist() {
    const dir = path.dirname(this.filePath);
    fs.mkdirSync(dir, { recursive: true });
    const tmpPath = `${this.filePath}.tmp`;
    const list = this.list();
    fs.writeFileSync(tmpPath, JSON.stringify(list, null, 2), 'utf8');
    fs.renameSync(tmpPath, this.filePath);
  }

  list() {
    return Array.from(this.accounts.values()).sort((a, b) => {
      const orderDiff = (a.order ?? 0) - (b.order ?? 0);
      if (orderDiff !== 0) return orderDiff;
      return (a.createdAt || '').localeCompare(b.createdAt || '');
    });
  }

  get(id) {
    return this.accounts.get(id) || null;
  }

  has(id) {
    return this.accounts.has(id);
  }

  upsert(id, patch) {
    const existing = this.accounts.get(id);
    const now = new Date().toISOString();
    const record = existing
      ? { ...existing, ...patch, id, updatedAt: now }
      : {
          id,
          label: patch.label || '',
          name: patch.name || 'Linking Account…',
          phone: patch.phone || '',
          jid: patch.jid || '',
          avatarUrl: patch.avatarUrl || '',
          status: patch.status || 'initializing',
          lastError: patch.lastError || '',
          createdAt: now,
          updatedAt: now,
          lastActiveAt: now,
          order: this.accounts.size,
          ...patch,
        };
    this.accounts.set(id, record);
    this._persist();
    return record;
  }

  delete(id) {
    const existed = this.accounts.delete(id);
    if (existed) {
      this._persist();
    }
    return existed;
  }
}
