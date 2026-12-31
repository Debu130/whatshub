import { api } from './api.js';
import {
  escapeHtml,
  formatMessageTime,
  formatRelativeTime,
  getInitials,
  getStatusLabel,
  showToast,
} from './utils.js';

export class ChatView {
  constructor(container, callbacks) {
    this.container = container;
    this.callbacks = callbacks;
    this.activeAccount = null;
    this.allAccounts = [];
    this.chats = [];
    this.activeJid = null;
    this.messages = [];
    this.chatSearch = '';
    this.mobileThreadOpen = false;
  }

  async open(account, allAccounts) {
    this.activeAccount = account;
    this.allAccounts = allAccounts;
    this.activeJid = null;
    this.messages = [];
    this.chatSearch = '';
    this.mobileThreadOpen = false;
    this.render();
    await this.loadChats();
  }

  updateAccounts(accounts) {
    this.allAccounts = accounts;
    if (!this.activeAccount) return;
    const latest = accounts.find((a) => a.id === this.activeAccount.id);
    if (!latest) {
      this.callbacks.onBackHome?.();
      return;
    }
    this.activeAccount = latest;
    this._updateTopbarStatus();
  }

  async loadChats() {
    if (!this.activeAccount) return;
    try {
      const { chats } = await api.getChats(this.activeAccount.id, this.chatSearch);
      this.chats = chats || [];
      this._renderChatList();
    } catch (err) {
      showToast(err.message || 'Failed to load chats', 'error');
    }
  }

  async selectChat(jid) {
    if (!this.activeAccount) return;
    this.activeJid = jid;
    this.mobileThreadOpen = true;
    const workspace = this.container.querySelector('.chat-workspace');
    workspace?.classList.add('thread-open');

    this._renderChatList();
    this._renderThreadShell();

    try {
      const { messages } = await api.getMessages(this.activeAccount.id, jid, 120);
      this.messages = messages || [];
      this._renderMessages();
      await api.markChatRead(this.activeAccount.id, jid).catch(() => {});
      const target = this.chats.find((c) => c.id === jid);
      if (target) {
        target.unreadCount = 0;
        this._renderChatList();
      }
    } catch (err) {
      showToast(err.message || 'Could not load messages', 'error');
    }
  }

  handleNewMessage({ sessionId, jid, message, chat }) {
    if (!this.activeAccount || sessionId !== this.activeAccount.id) return;

    const existingIdx = this.chats.findIndex((c) => c.id === jid);
    if (existingIdx >= 0) {
      this.chats[existingIdx] = chat;
    } else if (chat) {
      this.chats.unshift(chat);
    }
    this.chats.sort((a, b) => (b.lastMessageTime || 0) - (a.lastMessageTime || 0));
    this._renderChatList();

    if (this.activeJid === jid && message) {
      if (!this.messages.some((m) => m.id === message.id)) {
        this.messages.push(message);
        this._renderMessages();
      }
      if (!message.fromMe) {
        api.markChatRead(sessionId, jid).catch(() => {});
      }
    }
  }

  handleChatsUpdated({ sessionId }) {
    if (!this.activeAccount || sessionId !== this.activeAccount.id) return;
    this.loadChats();
  }

  _updateTopbarStatus() {
    const badge = this.container.querySelector('#chatStatusBadge');
    if (!badge || !this.activeAccount) return;
    const status = this.activeAccount.status || 'disconnected';
    badge.innerHTML = `
      <span class="status-dot ${escapeHtml(status)}"></span>
      <span class="badge-text">${escapeHtml(getStatusLabel(status))}</span>
    `;
  }

  render() {
    if (!this.activeAccount) return;
    const status = this.activeAccount.status || 'disconnected';

    const switcherOptions = this.allAccounts
      .map((a) => {
        const label = a.name || a.label || a.phone || a.id;
        return `<option value="${escapeHtml(a.id)}" ${a.id === this.activeAccount.id ? 'selected' : ''}>${escapeHtml(label)}</option>`;
      })
      .join('');

    this.container.innerHTML = `
      <div class="chat-topbar">
        <div class="chat-topbar-left">
          <button id="chatBackHomeBtn" class="btn" type="button" title="All accounts">
            <svg width="14" height="14" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
              <path d="M7.78 12.53a.75.75 0 0 1-1.06 0L2.47 8.28a.75.75 0 0 1 0-1.06l4.25-4.25a.751.751 0 0 1 1.042.018.751.751 0 0 1 .018 1.042L4.81 7h7.44a.75.75 0 0 1 0 1.5H4.81l2.97 2.97a.75.75 0 0 1 0 1.06Z"/>
            </svg>
            <span>Accounts</span>
          </button>
          <select id="accountSwitcher" class="account-switcher-select" aria-label="Switch WhatsApp account">
            ${switcherOptions}
          </select>
        </div>
        <div class="chat-topbar-right">
          <span id="chatStatusBadge" class="chat-status-badge">
            <span class="status-dot ${escapeHtml(status)}"></span>
            <span class="badge-text">${escapeHtml(getStatusLabel(status))}</span>
          </span>
          <button id="openNewChatBtn" class="btn btn-primary" type="button" title="Message a new number">
            New Chat
          </button>
        </div>
      </div>

      <div class="chat-workspace ${this.mobileThreadOpen ? 'thread-open' : ''}">
        <aside class="chat-sidebar">
          <div class="chat-sidebar-search">
            <input
              id="chatSearchInput"
              type="search"
              class="text-input search-input"
              style="padding-left:10px"
              placeholder="Search chats…"
              value="${escapeHtml(this.chatSearch)}"
            />
          </div>
          <div id="chatListContainer" class="chat-list"></div>
        </aside>

        <div id="chatThreadPane" class="chat-thread-pane"></div>
      </div>
    `;

    document
      .getElementById('chatBackHomeBtn')
      ?.addEventListener('click', () => this.callbacks.onBackHome?.());

    document.getElementById('accountSwitcher')?.addEventListener('change', (e) => {
      const target = this.allAccounts.find((a) => a.id === e.target.value);
      if (target) this.callbacks.onSwitchAccount?.(target);
    });

    document
      .getElementById('openNewChatBtn')
      ?.addEventListener('click', () => this.callbacks.onOpenNewChat?.(this.activeAccount));

    let searchDebounce = null;
    document.getElementById('chatSearchInput')?.addEventListener('input', (e) => {
      this.chatSearch = e.target.value;
      window.clearTimeout(searchDebounce);
      searchDebounce = window.setTimeout(() => this.loadChats(), 160);
    });

    this._renderChatList();
    this._renderThreadShell();
  }

  _renderChatList() {
    const listEl = this.container.querySelector('#chatListContainer');
    if (!listEl) return;

    if (!this.chats.length) {
      const status = this.activeAccount?.status;
      listEl.innerHTML = `
        <div class="chat-empty-note">
          ${
            status === 'connected'
              ? 'No chats synced yet.<br/>Incoming messages will appear live, or tap <strong>New Chat</strong> to message someone.'
              : `This account is currently <strong>${escapeHtml(getStatusLabel(status))}</strong>.<br/>Go back to reconnect or scan the QR code.`
          }
        </div>
      `;
      return;
    }

    listEl.innerHTML = this.chats
      .map((chat) => {
        const avatar = chat.avatarUrl
          ? `<img src="${escapeHtml(chat.avatarUrl)}" alt="" loading="lazy" />`
          : escapeHtml(getInitials(chat.name));
        const activeClass = chat.id === this.activeJid ? 'active' : '';
        const prefix = chat.lastMessageFromMe ? 'You: ' : '';

        return `
          <button type="button" class="chat-list-item ${activeClass}" data-jid="${escapeHtml(chat.id)}">
            <div class="account-avatar">${avatar}</div>
            <div class="chat-item-body">
              <div class="chat-item-top">
                <span class="chat-item-name">${escapeHtml(chat.name)}</span>
                <span class="chat-item-time">${escapeHtml(formatRelativeTime(chat.lastMessageTime))}</span>
              </div>
              <div class="chat-item-bottom">
                <span class="chat-item-preview">${escapeHtml(prefix + (chat.lastMessageText || 'No messages yet'))}</span>
                ${chat.unreadCount > 0 ? `<span class="unread-pill">${chat.unreadCount}</span>` : ''}
              </div>
            </div>
          </button>
        `;
      })
      .join('');

    listEl.querySelectorAll('.chat-list-item').forEach((btn) => {
      btn.addEventListener('click', () => {
        const jid = btn.getAttribute('data-jid');
        if (jid) this.selectChat(jid);
      });
    });
  }

  _renderThreadShell() {
    const pane = this.container.querySelector('#chatThreadPane');
    if (!pane) return;

    if (!this.activeJid) {
      const name = this.activeAccount?.name || 'WhatsApp Account';
      pane.innerHTML = `
        <div class="thread-placeholder">
          <img src="/icons/logo-black.png" alt="" width="56" height="56" style="border-radius:14px;background:#000" />
          <h3>${escapeHtml(name)}</h3>
          <p>Isolated session workspace. Select a chat on the left or start a new conversation without logging out of your other accounts.</p>
          <button id="placeholderNewChatBtn" type="button" class="btn btn-primary">Start New Chat</button>
        </div>
      `;
      document
        .getElementById('placeholderNewChatBtn')
        ?.addEventListener('click', () => this.callbacks.onOpenNewChat?.(this.activeAccount));
      return;
    }

    const chat = this.chats.find((c) => c.id === this.activeJid);
    const title = chat?.name || this.activeJid.split('@')[0];

    pane.innerHTML = `
      <div class="thread-header">
        <div class="thread-header-left">
          <button id="threadBackBtn" class="icon-btn thread-back-btn" type="button" aria-label="Back to chats">
            <svg width="16" height="16" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
              <path d="M7.78 12.53a.75.75 0 0 1-1.06 0L2.47 8.28a.75.75 0 0 1 0-1.06l4.25-4.25a.751.751 0 0 1 1.042.018.751.751 0 0 1 .018 1.042L4.81 7h7.44a.75.75 0 0 1 0 1.5H4.81l2.97 2.97a.75.75 0 0 1 0 1.06Z"/>
            </svg>
          </button>
          <div style="min-width:0">
            <div class="thread-title">${escapeHtml(title)}</div>
            <div class="thread-subtitle">${escapeHtml(this.activeJid)}</div>
          </div>
        </div>
      </div>

      <div id="threadMessages" class="thread-messages"></div>

      <form id="composerForm" class="thread-composer">
        <textarea
          id="composerInput"
          class="composer-input"
          rows="1"
          placeholder="Type a message…"
        ></textarea>
        <button id="composerSendBtn" type="submit" class="btn btn-primary composer-send-btn">
          Send
        </button>
      </form>
    `;

    document.getElementById('threadBackBtn')?.addEventListener('click', () => {
      this.mobileThreadOpen = false;
      this.container.querySelector('.chat-workspace')?.classList.remove('thread-open');
    });

    const input = document.getElementById('composerInput');
    const form = document.getElementById('composerForm');

    input?.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && !e.shiftKey) {
        e.preventDefault();
        form?.requestSubmit();
      }
    });

    form?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const text = (input?.value || '').trim();
      if (!text || !this.activeAccount || !this.activeJid) return;
      const sendBtn = document.getElementById('composerSendBtn');
      if (sendBtn) sendBtn.disabled = true;
      input.value = '';
      try {
        await api.sendMessage(this.activeAccount.id, this.activeJid, text);
      } catch (err) {
        input.value = text;
        showToast(err.message || 'Failed to send message', 'error');
      } finally {
        if (sendBtn) sendBtn.disabled = false;
        input.focus();
      }
    });

    this._renderMessages();
  }

  _renderMessages() {
    const box = this.container.querySelector('#threadMessages');
    if (!box) return;

    if (!this.messages.length) {
      box.innerHTML = `<div class="chat-empty-note">No messages loaded yet for this chat.</div>`;
      return;
    }

    box.innerHTML = this.messages
      .map((msg) => {
        const cls = msg.fromMe ? 'outgoing' : 'incoming';
        const showSender = !msg.fromMe && msg.jid?.endsWith('@g.us') && msg.pushName;
        return `
          <div class="msg-row ${cls}">
            <div class="msg-bubble">
              ${showSender ? `<div class="msg-sender">${escapeHtml(msg.pushName)}</div>` : ''}
              <div class="msg-text">${escapeHtml(msg.text || '')}</div>
              <div class="msg-meta">${escapeHtml(formatMessageTime(msg.timestamp))}</div>
            </div>
          </div>
        `;
      })
      .join('');

    box.scrollTop = box.scrollHeight;
  }
}
