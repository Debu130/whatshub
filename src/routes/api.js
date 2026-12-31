import express from 'express';
import { config } from '../config.js';
import {
  authRateLimiter,
  deriveAuthToken,
  requireAuth,
  verifyPinValue,
} from '../middleware/security.js';
import {
  isNonEmptyText,
  normalizeTargetJid,
  validateSessionIdParam,
} from '../middleware/validate.js';

export function createApiRouter(sessionManager) {
  const router = express.Router();

  // Public health check
  router.get('/health', (_req, res) => {
    const accounts = sessionManager.listAccounts();
    const activeCount = accounts.filter((a) => a.status === 'connected').length;
    res.json({
      ok: true,
      name: 'WhatsHub',
      version: '1.0.0',
      authRequired: Boolean(config.accessPin),
      totalAccounts: accounts.length,
      activeAccounts: activeCount,
      uptimeSeconds: Math.floor(process.uptime()),
    });
  });

  // Optional PIN authentication
  router.post('/auth/verify', authRateLimiter, (req, res) => {
    if (!config.accessPin) {
      return res.json({ ok: true, authRequired: false, token: '' });
    }
    const { pin } = req.body || {};
    if (!verifyPinValue(typeof pin === 'string' ? pin : '')) {
      return res.status(401).json({ ok: false, error: 'Incorrect PIN. Please try again.' });
    }
    return res.json({
      ok: true,
      authRequired: true,
      token: deriveAuthToken(config.accessPin),
    });
  });

  // All routes below require valid token when APP_ACCESS_PIN is configured
  router.use(requireAuth);

  // List all linked / linking accounts
  router.get('/accounts', (_req, res) => {
    res.json({ accounts: sessionManager.listAccounts() });
  });

  // Create a new isolated WhatsApp account slot & start QR generation
  router.post('/accounts', async (req, res, next) => {
    try {
      const label = typeof req.body?.label === 'string' ? req.body.label : '';
      const account = await sessionManager.createSession({ label });
      res.status(201).json({ account });
    } catch (err) {
      next(err);
    }
  });

  // Get single account details
  router.get('/accounts/:id', validateSessionIdParam, (req, res) => {
    const account = sessionManager.getAccount(req.params.id);
    if (!account) {
      return res.status(404).json({ error: 'Account not found.' });
    }
    return res.json({ account });
  });

  // Update optional custom label for an account
  router.patch('/accounts/:id', validateSessionIdParam, (req, res) => {
    const label = typeof req.body?.label === 'string' ? req.body.label : '';
    const updated = sessionManager.updateLabel(req.params.id, label);
    if (!updated) {
      return res.status(404).json({ error: 'Account not found.' });
    }
    return res.json({ account: updated });
  });

  // Get latest QR code for an account
  router.get('/accounts/:id/qr', validateSessionIdParam, (req, res) => {
    const account = sessionManager.getAccount(req.params.id);
    if (!account) {
      return res.status(404).json({ error: 'Account not found.' });
    }
    return res.json(sessionManager.getQr(req.params.id));
  });

  // Reconnect or regenerate QR for an existing session
  router.post('/accounts/:id/reconnect', validateSessionIdParam, async (req, res, next) => {
    try {
      const account = sessionManager.getAccount(req.params.id);
      if (!account) {
        return res.status(404).json({ error: 'Account not found.' });
      }
      await sessionManager.startSession(req.params.id);
      return res.json({ account: sessionManager.getAccount(req.params.id) });
    } catch (err) {
      return next(err);
    }
  });

  // Safely log out and remove an account + all its local session data
  router.delete('/accounts/:id', validateSessionIdParam, async (req, res, next) => {
    try {
      const logoutRemote = req.query.logout !== 'false';
      const removed = await sessionManager.removeSession(req.params.id, { logoutRemote });
      if (!removed) {
        return res.status(404).json({ error: 'Account not found.' });
      }
      return res.json({ ok: true, id: req.params.id });
    } catch (err) {
      return next(err);
    }
  });

  // List chats for an isolated account
  router.get('/accounts/:id/chats', validateSessionIdParam, (req, res) => {
    const q = typeof req.query.q === 'string' ? req.query.q : '';
    const chats = sessionManager.getChats(req.params.id, q);
    if (chats === null) {
      return res.status(404).json({ error: 'Account not found.' });
    }
    return res.json({ chats });
  });

  // Get messages for a specific chat inside an isolated account
  router.get('/accounts/:id/chats/:jid/messages', validateSessionIdParam, (req, res) => {
    const jid = normalizeTargetJid(decodeURIComponent(req.params.jid || ''));
    if (!jid) {
      return res.status(400).json({ error: 'Invalid chat JID.' });
    }
    const limitRaw = Number.parseInt(String(req.query.limit || '100'), 10);
    const limit = Number.isFinite(limitRaw) ? Math.max(1, Math.min(limitRaw, 200)) : 100;
    const messages = sessionManager.getMessages(req.params.id, jid, limit);
    if (messages === null) {
      return res.status(404).json({ error: 'Account not found.' });
    }
    return res.json({ messages });
  });

  // Mark a chat as read locally
  router.post('/accounts/:id/chats/:jid/read', validateSessionIdParam, (req, res) => {
    const jid = normalizeTargetJid(decodeURIComponent(req.params.jid || ''));
    if (!jid) {
      return res.status(400).json({ error: 'Invalid chat JID.' });
    }
    const chat = sessionManager.markChatRead(req.params.id, jid);
    if (!chat) {
      return res.status(404).json({ error: 'Chat not found.' });
    }
    return res.json({ chat });
  });

  // Send a text message from a specific account
  router.post('/accounts/:id/messages', validateSessionIdParam, async (req, res, next) => {
    try {
      const to = normalizeTargetJid(req.body?.to || '');
      const text = req.body?.text;
      if (!to) {
        return res.status(400).json({
          error: 'Please enter a valid phone number (with country code) or chat JID.',
        });
      }
      if (!isNonEmptyText(text, 4096)) {
        return res.status(400).json({
          error: 'Message text must be between 1 and 4096 characters.',
        });
      }
      const message = await sessionManager.sendTextMessage(req.params.id, to, text.trim());
      return res.status(201).json({ ok: true, message });
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
