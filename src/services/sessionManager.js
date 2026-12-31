import fs from 'node:fs';
import crypto from 'node:crypto';
import pino from 'pino';
import QRCode from 'qrcode';
import { Boom } from '@hapi/boom';
import makeWASocket, {
  DisconnectReason,
  fetchLatestBaileysVersion,
  jidNormalizedUser,
  useMultiFileAuthState,
} from '@whiskeysockets/baileys';
import { config, safeResolveInside } from '../config.js';
import { AccountStore } from './accountStore.js';
import { MessageStore } from './messageStore.js';

const MAX_RECONNECT_ATTEMPTS = 6;

function extractPhoneFromJid(jid) {
  if (!jid) return '';
  const user = jid.split('@')[0]?.split(':')[0] || '';
  if (!/^\d+$/.test(user)) return '';
  return `+${user}`;
}

/**
 * Manages unlimited isolated WhatsApp Web multi-device sessions using Baileys.
 * Each session stores its auth state in data/sessions/<sessionId>/ and its
 * message history cache in data/store/<sessionId>.json.
 */
export class SessionManager {
  constructor(io, logger) {
    this.io = io;
    this.logger = logger;
    this.accountStore = new AccountStore();
    this.sessions = new Map(); // sessionId -> runtime state
    this.waVersion = null;
  }

  async _getWaVersion() {
    if (this.waVersion) return this.waVersion;
    try {
      const { version } = await fetchLatestBaileysVersion();
      this.waVersion = version;
      return version;
    } catch {
      return undefined;
    }
  }

  _getSessionDir(sessionId) {
    return safeResolveInside(config.sessionsDir, sessionId);
  }

  _generateSessionId() {
    return `wa-${crypto.randomBytes(5).toString('hex')}`;
  }

  _emit(event, payload) {
    if (this.io) {
      this.io.emit(event, payload);
    }
  }

  _getRuntime(sessionId) {
    let runtime = this.sessions.get(sessionId);
    if (!runtime) {
      runtime = {
        id: sessionId,
        socket: null,
        qrDataUrl: '',
        qrRaw: '',
        status: 'disconnected',
        reconnectAttempts: 0,
        reconnectTimer: null,
        manualStop: false,
        store: new MessageStore(sessionId),
      };
      this.sessions.set(sessionId, runtime);
    }
    return runtime;
  }

  /**
   * Returns enriched account object safe for API responses.
   */
  serializeAccount(account) {
    if (!account) return null;
    const runtime = this.sessions.get(account.id);
    const chats = runtime ? runtime.store.getChats() : [];
    const unreadTotal = chats.reduce((sum, c) => sum + (c.unreadCount || 0), 0);
    return {
      ...account,
      status: runtime?.status || account.status || 'disconnected',
      hasQr: Boolean(runtime?.qrDataUrl),
      chatCount: chats.length,
      unreadTotal,
    };
  }

  listAccounts() {
    return this.accountStore.list().map((acc) => this.serializeAccount(acc));
  }

  getAccount(sessionId) {
    const acc = this.accountStore.get(sessionId);
    if (!acc) return null;
    return this.serializeAccount(acc);
  }

  getQr(sessionId) {
    const runtime = this.sessions.get(sessionId);
    return {
      sessionId,
      status: runtime?.status || 'disconnected',
      qr: runtime?.qrDataUrl || '',
    };
  }

  /**
   * Restores all previously persisted accounts on server startup.
   */
  async restoreAll() {
    if (!config.autoRestoreSessions) return;
    const saved = this.accountStore.list();
    if (!saved.length) return;
    this.logger.info({ count: saved.length }, 'Restoring persisted WhatsApp sessions');
    for (const acc of saved) {
      if (acc.status === 'logged_out') continue;
      // Only auto-restore if credentials exist on disk
      const credsPath = `${this._getSessionDir(acc.id)}/creds.json`;
      if (fs.existsSync(credsPath)) {
        this.startSession(acc.id).catch((err) => {
          this.logger.warn({ sessionId: acc.id, err: err.message }, 'Failed to restore session');
        });
      } else {
        this.accountStore.upsert(acc.id, { status: 'disconnected' });
      }
    }
  }

  /**
   * Creates a new account slot and starts QR linking immediately.
   */
  async createSession({ label = '' } = {}) {
    const sessionId = this._generateSessionId();
    const account = this.accountStore.upsert(sessionId, {
      label: label.trim().slice(0, 48),
      name: label.trim().slice(0, 48) || 'New WhatsApp Account',
      status: 'initializing',
      lastError: '',
    });
    this._emit('account:updated', this.serializeAccount(account));
    await this.startSession(sessionId);
    return this.serializeAccount(this.accountStore.get(sessionId));
  }

  /**
   * Starts or reconnects a Baileys socket for a specific session ID.
   */
  async startSession(sessionId) {
    const runtime = this._getRuntime(sessionId);
    runtime.manualStop = false;
    if (runtime.reconnectTimer) {
      clearTimeout(runtime.reconnectTimer);
      runtime.reconnectTimer = null;
    }

    if (runtime.socket) {
      try {
        runtime.socket.ev.removeAllListeners();
        runtime.socket.end(undefined);
      } catch {
        // ignore cleanup errors
      }
      runtime.socket = null;
    }

    const sessionDir = this._getSessionDir(sessionId);
    fs.mkdirSync(sessionDir, { recursive: true });

    runtime.status = 'connecting';
    this._updateAndEmitStatus(sessionId, 'connecting');

    const { state, saveCreds } = await useMultiFileAuthState(sessionDir);
    const version = await this._getWaVersion();
    const baileysLogger = pino({ level: config.baileysLogLevel });

    const sock = makeWASocket({
      version,
      auth: state,
      logger: baileysLogger,
      printQRInTerminal: false,
      browser: [config.clientBrowserName, config.clientOsName, '1.0.0'],
      markOnlineOnConnect: false,
      syncFullHistory: false,
      generateHighQualityLinkPreview: false,
      defaultQueryTimeoutMs: 60000,
    });

    runtime.socket = sock;

    sock.ev.on('creds.update', async () => {
      try {
        await saveCreds();
      } catch (err) {
        this.logger.warn({ sessionId, err: err.message }, 'Failed saving creds');
      }
    });

    sock.ev.on('connection.update', async (update) => {
      if (runtime.socket !== sock) return;
      const { connection, lastDisconnect, qr } = update;

      if (qr) {
        try {
          const qrDataUrl = await QRCode.toDataURL(qr, {
            errorCorrectionLevel: 'M',
            margin: 2,
            width: 300,
            color: {
              dark: '#0d1117',
              light: '#ffffff',
            },
          });
          runtime.qrRaw = qr;
          runtime.qrDataUrl = qrDataUrl;
          runtime.status = 'qr';
          this._updateAndEmitStatus(sessionId, 'qr');
          this._emit('session:qr', {
            sessionId,
            qr: qrDataUrl,
            status: 'qr',
          });
        } catch (err) {
          this.logger.error({ sessionId, err: err.message }, 'Failed generating QR image');
        }
      }

      if (connection === 'open') {
        runtime.qrRaw = '';
        runtime.qrDataUrl = '';
        runtime.reconnectAttempts = 0;
        runtime.status = 'connected';

        const rawJid = sock.user?.id || '';
        const normalizedJid = rawJid ? jidNormalizedUser(rawJid) : '';
        const phone = extractPhoneFromJid(rawJid);
        const existing = this.accountStore.get(sessionId);
        const profileName =
          sock.user?.name ||
          sock.user?.verifiedName ||
          existing?.label ||
          phone ||
          'WhatsApp Account';

        let avatarUrl = existing?.avatarUrl || '';
        if (normalizedJid) {
          sock
            .profilePictureUrl(normalizedJid, 'image')
            .then((url) => {
              if (url && this.accountStore.has(sessionId)) {
                const updated = this.accountStore.upsert(sessionId, { avatarUrl: url });
                this._emit('account:updated', this.serializeAccount(updated));
              }
            })
            .catch(() => {
              // Privacy settings may hide profile picture
            });
        }

        const updated = this.accountStore.upsert(sessionId, {
          name: profileName,
          phone,
          jid: normalizedJid,
          avatarUrl,
          status: 'connected',
          lastError: '',
          lastActiveAt: new Date().toISOString(),
        });

        this._emit('account:updated', this.serializeAccount(updated));
        this._emit('session:connected', {
          sessionId,
          account: this.serializeAccount(updated),
        });
        this.logger.info({ sessionId, name: profileName, phone }, 'WhatsApp session connected');
      }

      if (connection === 'close') {
        const boomError = lastDisconnect?.error instanceof Boom
          ? lastDisconnect.error
          : new Boom(lastDisconnect?.error);
        const statusCode = boomError?.output?.statusCode;
        const isLoggedOut = statusCode === DisconnectReason.loggedOut;

        runtime.socket = null;

        if (runtime.manualStop) {
          runtime.status = 'disconnected';
          this._updateAndEmitStatus(sessionId, 'disconnected');
          return;
        }

        if (isLoggedOut) {
          runtime.qrRaw = '';
          runtime.qrDataUrl = '';
          runtime.status = 'logged_out';
          this._clearSessionAuthDir(sessionId);
          const updated = this.accountStore.upsert(sessionId, {
            status: 'logged_out',
            lastError: 'Logged out from phone. Re-link to continue.',
          });
          this._emit('account:updated', this.serializeAccount(updated));
          this.logger.info({ sessionId }, 'Session logged out from WhatsApp');
          return;
        }

        // Reconnect for transient errors or QR restart required
        const shouldReconnect = runtime.reconnectAttempts < MAX_RECONNECT_ATTEMPTS;
        if (shouldReconnect && this.accountStore.has(sessionId)) {
          runtime.reconnectAttempts += 1;
          const delayMs =
            statusCode === DisconnectReason.restartRequired
              ? 800
              : Math.min(2000 * 2 ** (runtime.reconnectAttempts - 1), 30000);

          runtime.status = 'reconnecting';
          this._updateAndEmitStatus(sessionId, 'reconnecting', 'Reconnecting…');

          runtime.reconnectTimer = setTimeout(() => {
            runtime.reconnectTimer = null;
            if (!runtime.manualStop && this.accountStore.has(sessionId)) {
              this.startSession(sessionId).catch((err) => {
                this.logger.warn({ sessionId, err: err.message }, 'Reconnect failed');
              });
            }
          }, delayMs);
        } else {
          runtime.status = 'disconnected';
          this._updateAndEmitStatus(
            sessionId,
            'disconnected',
            'Connection paused. Tap Reconnect or scan QR again.'
          );
        }
      }
    });

    // Messaging & contact sync events
    sock.ev.on('messaging-history.set', ({ chats, contacts, messages }) => {
      if (contacts?.length) runtime.store.upsertContacts(contacts);
      if (chats?.length) runtime.store.upsertChats(chats);
      if (messages?.length) {
        for (const msg of messages) {
          runtime.store.addMessage(msg, { incrementUnread: false });
        }
      }
      this._emit('chats:updated', { sessionId });
    });

    sock.ev.on('chats.upsert', (chats) => {
      if (runtime.store.upsertChats(chats)) {
        this._emit('chats:updated', { sessionId });
      }
    });

    sock.ev.on('chats.update', (updates) => {
      if (runtime.store.upsertChats(updates)) {
        this._emit('chats:updated', { sessionId });
      }
    });

    sock.ev.on('contacts.upsert', (contacts) => {
      if (runtime.store.upsertContacts(contacts)) {
        this._emit('chats:updated', { sessionId });
      }
    });

    sock.ev.on('contacts.update', (updates) => {
      if (runtime.store.upsertContacts(updates)) {
        this._emit('chats:updated', { sessionId });
      }
    });

    sock.ev.on('messages.upsert', ({ messages, type }) => {
      const incrementUnread = type === 'notify';
      let touched = false;
      for (const msg of messages || []) {
        const result = runtime.store.addMessage(msg, { incrementUnread });
        if (result) {
          touched = true;
          this._emit('message:new', {
            sessionId,
            jid: result.message.jid,
            message: result.message,
            chat: result.chat,
          });
        }
      }
      if (touched && this.accountStore.has(sessionId)) {
        const updated = this.accountStore.upsert(sessionId, {
          lastActiveAt: new Date().toISOString(),
        });
        this._emit('account:updated', this.serializeAccount(updated));
      }
    });
  }

  _updateAndEmitStatus(sessionId, status, lastError = '') {
    if (!this.accountStore.has(sessionId)) return;
    const updated = this.accountStore.upsert(sessionId, {
      status,
      ...(lastError ? { lastError } : status === 'connected' ? { lastError: '' } : {}),
    });
    this._emit('account:updated', this.serializeAccount(updated));
  }

  _clearSessionAuthDir(sessionId) {
    try {
      const dir = this._getSessionDir(sessionId);
      if (fs.existsSync(dir)) {
        fs.rmSync(dir, { recursive: true, force: true });
      }
    } catch (err) {
      this.logger.warn({ sessionId, err: err.message }, 'Failed clearing session auth dir');
    }
  }

  updateLabel(sessionId, label) {
    if (!this.accountStore.has(sessionId)) return null;
    const updated = this.accountStore.upsert(sessionId, {
      label: label.trim().slice(0, 48),
    });
    const serialized = this.serializeAccount(updated);
    this._emit('account:updated', serialized);
    return serialized;
  }

  getChats(sessionId, query = '') {
    if (!this.accountStore.has(sessionId)) return null;
    const runtime = this._getRuntime(sessionId);
    return runtime.store.getChats(query);
  }

  getMessages(sessionId, jid, limit = 100) {
    if (!this.accountStore.has(sessionId)) return null;
    const runtime = this._getRuntime(sessionId);
    return runtime.store.getMessages(jid, limit);
  }

  markChatRead(sessionId, jid) {
    if (!this.accountStore.has(sessionId)) return null;
    const runtime = this._getRuntime(sessionId);
    const chat = runtime.store.markRead(jid);
    if (chat) {
      this._emit('chats:updated', { sessionId });
    }
    return chat;
  }

  async sendTextMessage(sessionId, jid, text) {
    const runtime = this.sessions.get(sessionId);
    if (!runtime?.socket || runtime.status !== 'connected') {
      throw new Error('This WhatsApp account is not currently connected.');
    }
    const sent = await runtime.socket.sendMessage(jid, { text });
    const stored = runtime.store.addMessage(sent, { incrementUnread: false });
    const updated = this.accountStore.upsert(sessionId, {
      lastActiveAt: new Date().toISOString(),
    });
    this._emit('account:updated', this.serializeAccount(updated));
    if (stored) {
      this._emit('message:new', {
        sessionId,
        jid: stored.message.jid,
        message: stored.message,
        chat: stored.chat,
      });
    }
    return stored?.message || null;
  }

  /**
   * Safely logs out from WhatsApp, closes the socket, wipes local auth keys &
   * message store, and removes the account from the registry.
   */
  async removeSession(sessionId, { logoutRemote = true } = {}) {
    const runtime = this.sessions.get(sessionId);
    if (runtime) {
      runtime.manualStop = true;
      if (runtime.reconnectTimer) {
        clearTimeout(runtime.reconnectTimer);
        runtime.reconnectTimer = null;
      }
      if (runtime.socket) {
        if (logoutRemote && runtime.status === 'connected') {
          try {
            await Promise.race([
              runtime.socket.logout(),
              new Promise((resolve) => setTimeout(resolve, 4000)),
            ]);
          } catch {
            // Proceed with local cleanup even if remote logout times out
          }
        }
        try {
          runtime.socket.ev.removeAllListeners();
          runtime.socket.end(undefined);
        } catch {
          // ignore
        }
      }
      runtime.store.destroy();
      this.sessions.delete(sessionId);
    }

    this._clearSessionAuthDir(sessionId);
    const removed = this.accountStore.delete(sessionId);
    this._emit('account:deleted', { sessionId });
    return removed;
  }

  /**
   * Gracefully shuts down all sockets and flushes local stores on exit.
   */
  async shutdown() {
    for (const [sessionId, runtime] of this.sessions.entries()) {
      runtime.manualStop = true;
      if (runtime.reconnectTimer) {
        clearTimeout(runtime.reconnectTimer);
        runtime.reconnectTimer = null;
      }
      if (runtime.socket) {
        try {
          runtime.socket.ev.removeAllListeners();
          runtime.socket.end(undefined);
        } catch {
          // ignore
        }
      }
      runtime.store.flush();
      this.logger.debug({ sessionId }, 'Flushed session store');
    }
  }
}
