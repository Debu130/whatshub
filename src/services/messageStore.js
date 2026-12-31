import fs from 'node:fs';
import { config, safeResolveInside } from '../config.js';
import { isJidBroadcast, isJidStatusBroadcast, jidNormalizedUser } from '@whiskeysockets/baileys';

function extractText(message) {
  if (!message) return { text: '', mediaType: '' };
  const inner =
    message.ephemeralMessage?.message ||
    message.viewOnceMessage?.message ||
    message.viewOnceMessageV2?.message ||
    message.documentWithCaptionMessage?.message ||
    message;

  if (inner.conversation) {
    return { text: inner.conversation, mediaType: '' };
  }
  if (inner.extendedTextMessage?.text) {
    return { text: inner.extendedTextMessage.text, mediaType: '' };
  }
  if (inner.imageMessage) {
    return {
      text: inner.imageMessage.caption || 'Photo',
      mediaType: 'image',
    };
  }
  if (inner.videoMessage) {
    return {
      text: inner.videoMessage.caption || 'Video',
      mediaType: 'video',
    };
  }
  if (inner.audioMessage) {
    return {
      text: inner.audioMessage.ptt ? 'Voice message' : 'Audio',
      mediaType: 'audio',
    };
  }
  if (inner.documentMessage) {
    return {
      text: inner.documentMessage.fileName || inner.documentMessage.title || 'Document',
      mediaType: 'document',
    };
  }
  if (inner.stickerMessage) {
    return { text: 'Sticker', mediaType: 'sticker' };
  }
  if (inner.locationMessage) {
    return {
      text: inner.locationMessage.name || 'Location shared',
      mediaType: 'location',
    };
  }
  if (inner.contactMessage) {
    return {
      text: inner.contactMessage.displayName || 'Contact card',
      mediaType: 'contact',
    };
  }
  if (inner.pollCreationMessage || inner.pollCreationMessageV3) {
    const poll = inner.pollCreationMessage || inner.pollCreationMessageV3;
    return { text: `Poll: ${poll.name || 'Untitled'}`, mediaType: 'poll' };
  }
  if (inner.reactionMessage) {
    return {
      text: inner.reactionMessage.text ? `Reacted ${inner.reactionMessage.text}` : 'Reaction removed',
      mediaType: 'reaction',
    };
  }
  if (inner.protocolMessage) {
    return { text: '', mediaType: 'protocol' };
  }
  return { text: '', mediaType: '' };
}

function toTimestampMs(raw) {
  if (!raw) return Date.now();
  if (typeof raw === 'number') {
    return raw < 1e12 ? raw * 1000 : raw;
  }
  if (typeof raw === 'object' && typeof raw.toNumber === 'function') {
    const num = raw.toNumber();
    return num < 1e12 ? num * 1000 : num;
  }
  if (typeof raw === 'object' && 'low' in raw) {
    const num = Number(raw.low);
    return num < 1e12 ? num * 1000 : num;
  }
  return Date.now();
}

function formatJidAsName(jid) {
  if (!jid) return 'Unknown';
  const base = jid.split('@')[0] || jid;
  if (jid.endsWith('@g.us')) return `Group ${base.slice(-6)}`;
  if (/^\d+$/.test(base)) return `+${base}`;
  return base;
}

/**
 * Per-account persistent JSON store for chats, contacts, and recent messages.
 * Uses debounced atomic writes to minimize disk wear on mobile devices / SD cards.
 */
export class MessageStore {
  constructor(sessionId) {
    this.sessionId = sessionId;
    this.filePath = safeResolveInside(config.storeDir, `${sessionId}.json`);
    this.contacts = new Map();
    this.chats = new Map();
    this.messages = new Map();
    this._saveTimer = null;
    this._load();
  }

  _load() {
    try {
      if (!fs.existsSync(this.filePath)) return;
      const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
      if (parsed.contacts && typeof parsed.contacts === 'object') {
        for (const [jid, contact] of Object.entries(parsed.contacts)) {
          this.contacts.set(jid, contact);
        }
      }
      if (parsed.chats && typeof parsed.chats === 'object') {
        for (const [jid, chat] of Object.entries(parsed.chats)) {
          this.chats.set(jid, chat);
        }
      }
      if (parsed.messages && typeof parsed.messages === 'object') {
        for (const [jid, list] of Object.entries(parsed.messages)) {
          if (Array.isArray(list)) {
            this.messages.set(jid, list.slice(-config.maxMessagesPerChat));
          }
        }
      }
    } catch {
      this.contacts = new Map();
      this.chats = new Map();
      this.messages = new Map();
    }
  }

  _scheduleSave() {
    if (this._saveTimer) return;
    this._saveTimer = setTimeout(() => {
      this._saveTimer = null;
      this.flush();
    }, 1200);
  }

  flush() {
    if (this._saveTimer) {
      clearTimeout(this._saveTimer);
      this._saveTimer = null;
    }
    try {
      fs.mkdirSync(config.storeDir, { recursive: true });
      const payload = {
        contacts: Object.fromEntries(this.contacts.entries()),
        chats: Object.fromEntries(this.chats.entries()),
        messages: Object.fromEntries(this.messages.entries()),
      };
      const tmpPath = `${this.filePath}.tmp`;
      fs.writeFileSync(tmpPath, JSON.stringify(payload), 'utf8');
      fs.renameSync(tmpPath, this.filePath);
    } catch {
      // Ignore write failures if session is being deleted concurrently
    }
  }

  destroy() {
    if (this._saveTimer) {
      clearTimeout(this._saveTimer);
      this._saveTimer = null;
    }
    this.contacts.clear();
    this.chats.clear();
    this.messages.clear();
    try {
      if (fs.existsSync(this.filePath)) fs.unlinkSync(this.filePath);
    } catch {
      // ignore
    }
  }

  _shouldSkipJid(jid) {
    if (!jid) return true;
    if (jid === 'status@broadcast') return true;
    if (isJidStatusBroadcast(jid) || isJidBroadcast(jid)) return true;
    return false;
  }

  resolveName(jid) {
    const contact = this.contacts.get(jid);
    const chat = this.chats.get(jid);
    return (
      chat?.name ||
      contact?.name ||
      contact?.notify ||
      contact?.verifiedName ||
      formatJidAsName(jid)
    );
  }

  upsertContacts(contacts = []) {
    let changed = false;
    for (const c of contacts) {
      const jid = c.id ? jidNormalizedUser(c.id) : '';
      if (this._shouldSkipJid(jid)) continue;
      const existing = this.contacts.get(jid) || { id: jid };
      this.contacts.set(jid, {
        ...existing,
        id: jid,
        name: c.name || existing.name || '',
        notify: c.notify || existing.notify || '',
        verifiedName: c.verifiedName || existing.verifiedName || '',
        avatarUrl: c.imgUrl && c.imgUrl !== 'changed' ? c.imgUrl : existing.avatarUrl || '',
      });
      const chat = this.chats.get(jid);
      if (chat) {
        chat.name = c.name || chat.name || c.notify || c.verifiedName || '';
      }
      changed = true;
    }
    if (changed) this._scheduleSave();
    return changed;
  }

  upsertChats(chats = []) {
    let changed = false;
    for (const c of chats) {
      const jid = c.id ? jidNormalizedUser(c.id) : '';
      if (this._shouldSkipJid(jid)) continue;
      const existing = this.chats.get(jid) || {
        id: jid,
        name: '',
        unreadCount: 0,
        lastMessageText: '',
        lastMessageTime: 0,
        lastMessageFromMe: false,
        isGroup: jid.endsWith('@g.us'),
      };
      const ts = toTimestampMs(c.conversationTimestamp || existing.lastMessageTime);
      this.chats.set(jid, {
        ...existing,
        id: jid,
        name: c.name || existing.name || '',
        unreadCount:
          typeof c.unreadCount === 'number'
            ? Math.max(0, c.unreadCount)
            : existing.unreadCount,
        lastMessageTime: Math.max(existing.lastMessageTime || 0, ts),
        isGroup: jid.endsWith('@g.us'),
      });
      changed = true;
    }
    if (changed) this._scheduleSave();
    return changed;
  }

  setAvatar(jid, avatarUrl) {
    if (!jid || !avatarUrl) return;
    const normalized = jidNormalizedUser(jid);
    const contact = this.contacts.get(normalized) || { id: normalized };
    contact.avatarUrl = avatarUrl;
    this.contacts.set(normalized, contact);
    const chat = this.chats.get(normalized);
    if (chat) chat.avatarUrl = avatarUrl;
    this._scheduleSave();
  }

  addMessage(rawMsg, { incrementUnread = false } = {}) {
    if (!rawMsg?.key?.remoteJid) return null;
    const jid = jidNormalizedUser(rawMsg.key.remoteJid);
    if (this._shouldSkipJid(jid)) return null;

    const { text, mediaType } = extractText(rawMsg.message);
    if (mediaType === 'protocol' || mediaType === 'reaction') return null;
    if (!text && !mediaType) return null;

    const id = rawMsg.key.id || `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
    const fromMe = Boolean(rawMsg.key.fromMe);
    const timestamp = toTimestampMs(rawMsg.messageTimestamp);
    const pushName = rawMsg.pushName || '';
    const participant = rawMsg.key.participant
      ? jidNormalizedUser(rawMsg.key.participant)
      : '';

    const normalizedMsg = {
      id,
      jid,
      fromMe,
      text,
      mediaType,
      timestamp,
      pushName,
      participant,
      status: fromMe ? 'sent' : 'received',
    };

    const list = this.messages.get(jid) || [];
    const existingIdx = list.findIndex((m) => m.id === id);
    if (existingIdx >= 0) {
      list[existingIdx] = { ...list[existingIdx], ...normalizedMsg };
    } else {
      list.push(normalizedMsg);
      list.sort((a, b) => a.timestamp - b.timestamp);
      if (list.length > config.maxMessagesPerChat) {
        list.splice(0, list.length - config.maxMessagesPerChat);
      }
    }
    this.messages.set(jid, list);

    if (!fromMe && pushName && !jid.endsWith('@g.us')) {
      const contact = this.contacts.get(jid) || { id: jid };
      if (!contact.notify) {
        contact.notify = pushName;
        this.contacts.set(jid, contact);
      }
    }

    const existingChat = this.chats.get(jid) || {
      id: jid,
      name: '',
      unreadCount: 0,
      lastMessageText: '',
      lastMessageTime: 0,
      lastMessageFromMe: false,
      isGroup: jid.endsWith('@g.us'),
    };

    if (timestamp >= (existingChat.lastMessageTime || 0)) {
      existingChat.lastMessageText = text;
      existingChat.lastMessageTime = timestamp;
      existingChat.lastMessageFromMe = fromMe;
    }
    if (!existingChat.name && pushName && !jid.endsWith('@g.us') && !fromMe) {
      existingChat.name = pushName;
    }
    if (incrementUnread && !fromMe) {
      existingChat.unreadCount = (existingChat.unreadCount || 0) + 1;
    }
    this.chats.set(jid, existingChat);
    this._scheduleSave();

    return {
      message: normalizedMsg,
      chat: this._decorateChat(existingChat),
    };
  }

  markRead(jid) {
    const normalized = jidNormalizedUser(jid);
    const chat = this.chats.get(normalized);
    if (!chat) return null;
    chat.unreadCount = 0;
    this.chats.set(normalized, chat);
    this._scheduleSave();
    return this._decorateChat(chat);
  }

  _decorateChat(chat) {
    const contact = this.contacts.get(chat.id);
    return {
      ...chat,
      name: this.resolveName(chat.id),
      avatarUrl: chat.avatarUrl || contact?.avatarUrl || '',
    };
  }

  getChats(query = '') {
    const q = query.trim().toLowerCase();
    const list = Array.from(this.chats.values()).map((c) => this._decorateChat(c));
    const filtered = q
      ? list.filter(
          (c) =>
            c.name.toLowerCase().includes(q) ||
            c.id.toLowerCase().includes(q) ||
            (c.lastMessageText || '').toLowerCase().includes(q)
        )
      : list;
    return filtered.sort((a, b) => (b.lastMessageTime || 0) - (a.lastMessageTime || 0));
  }

  getMessages(jid, limit = 100) {
    const normalized = jidNormalizedUser(jid);
    const list = this.messages.get(normalized) || [];
    return list.slice(-Math.min(limit, config.maxMessagesPerChat));
  }
}
