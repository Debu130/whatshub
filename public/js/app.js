import { api, setStoredToken } from './api.js';
import { ChatView } from './chatView.js';
import { HomeView } from './homeView.js';
import { QrModal } from './qrModal.js';
import { connectSocket, onSocketEvent } from './socket.js';
import { hideSplashScreen } from './splash.js';
import { showToast } from './utils.js';

const THEME_STORAGE_KEY = 'whatshub_theme';

class WhatsHubApp {
  constructor() {
    this.accounts = [];
    this.socketConnected = false;
    this.currentView = 'home'; // 'home' | 'chat'
    this.pendingDeleteAccount = null;
    this.newChatAccount = null;

    this.homeEl = document.getElementById('homeView');
    this.chatEl = document.getElementById('chatView');
    this.pinOverlay = document.getElementById('pinOverlay');
    this.confirmModal = document.getElementById('confirmModal');
    this.newChatModal = document.getElementById('newChatModal');

    this.qrModal = new QrModal({
      onAccountConnected: () => {
        this.refreshAccounts();
      },
    });

    this.homeView = new HomeView(this.homeEl, {
      onAddAccount: () => this.qrModal.openNew(),
      onOpenAccount: (acc) => this.openAccount(acc),
      onRelinkAccount: (acc) => this.qrModal.openForExisting(acc),
      onDeleteAccount: (acc) => this.promptDeleteAccount(acc),
    });

    this.chatView = new ChatView(this.chatEl, {
      onBackHome: () => this.showHome(),
      onSwitchAccount: (acc) => this.openAccount(acc),
      onOpenNewChat: (acc) => this.openNewChatModal(acc),
    });

    this._initTheme();
    this._bindGlobalControls();
    this._registerServiceWorker();
    this._bindSocketEvents();
  }

  _initTheme() {
    const saved = localStorage.getItem(THEME_STORAGE_KEY);
    const preferred =
      saved === 'light' || saved === 'dark'
        ? saved
        : window.matchMedia?.('(prefers-color-scheme: light)').matches
          ? 'light'
          : 'dark';
    this._applyTheme(preferred);
  }

  _applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem(THEME_STORAGE_KEY, theme);
    const sun = document.getElementById('themeIconSun');
    const moon = document.getElementById('themeIconMoon');
    if (theme === 'dark') {
      sun?.classList.remove('hidden');
      moon?.classList.add('hidden');
    } else {
      sun?.classList.add('hidden');
      moon?.classList.remove('hidden');
    }
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute('content', theme === 'dark' ? '#0d1117' : '#ffffff');
    }
  }

  _bindGlobalControls() {
    document.getElementById('brandHomeBtn')?.addEventListener('click', () => this.showHome());
    document
      .getElementById('addAccountHeaderBtn')
      ?.addEventListener('click', () => this.qrModal.openNew());
    document.getElementById('themeToggleBtn')?.addEventListener('click', () => {
      const current = document.documentElement.getAttribute('data-theme') || 'dark';
      this._applyTheme(current === 'dark' ? 'light' : 'dark');
    });
    document
      .getElementById('refreshAccountsBtn')
      ?.addEventListener('click', () => this.refreshAccounts({ notify: true }));

    // PIN form
    document.getElementById('pinForm')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const input = document.getElementById('pinInput');
      const errEl = document.getElementById('pinError');
      const btn = document.getElementById('pinSubmitBtn');
      const pin = (input?.value || '').trim();
      if (!pin) return;

      errEl?.classList.add('hidden');
      if (btn) btn.disabled = true;
      try {
        const res = await api.verifyPin(pin);
        setStoredToken(res.token || '');
        this.pinOverlay?.classList.add('hidden');
        if (input) input.value = '';
        await this._connectAndLoad();
      } catch (err) {
        if (errEl) {
          errEl.textContent = err.message || 'Incorrect PIN.';
          errEl.classList.remove('hidden');
        }
      } finally {
        if (btn) btn.disabled = false;
      }
    });

    // Confirm Logout/Delete modal
    document
      .getElementById('confirmCancelBtn')
      ?.addEventListener('click', () => this._closeConfirmModal());
    this.confirmModal?.addEventListener('click', (e) => {
      if (e.target === this.confirmModal) this._closeConfirmModal();
    });
    document.getElementById('confirmActionBtn')?.addEventListener('click', async () => {
      const acc = this.pendingDeleteAccount;
      if (!acc) return;
      const btn = document.getElementById('confirmActionBtn');
      if (btn) btn.disabled = true;
      try {
        await api.deleteAccount(acc.id, true);
        showToast(`Logged out and removed ${acc.name || acc.id}`, 'success');
        this.accounts = this.accounts.filter((a) => a.id !== acc.id);
        this._closeConfirmModal();
        this._syncViews();
      } catch (err) {
        showToast(err.message || 'Could not remove account', 'error');
      } finally {
        if (btn) btn.disabled = false;
      }
    });

    // New Chat modal
    document
      .getElementById('newChatCloseBtn')
      ?.addEventListener('click', () => this._closeNewChatModal());
    document
      .getElementById('newChatCancelBtn')
      ?.addEventListener('click', () => this._closeNewChatModal());
    this.newChatModal?.addEventListener('click', (e) => {
      if (e.target === this.newChatModal) this._closeNewChatModal();
    });
    document.getElementById('newChatForm')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!this.newChatAccount) return;
      const phone = (document.getElementById('newChatPhoneInput')?.value || '').trim();
      const text = (document.getElementById('newChatMsgInput')?.value || '').trim();
      const sendBtn = document.getElementById('newChatSendBtn');
      if (!phone || !text) return;

      if (sendBtn) sendBtn.disabled = true;
      try {
        const res = await api.sendMessage(this.newChatAccount.id, phone, text);
        showToast('Message sent', 'success');
        this._closeNewChatModal();
        await this.chatView.loadChats();
        if (res.message?.jid) {
          this.chatView.selectChat(res.message.jid);
        }
      } catch (err) {
        showToast(err.message || 'Failed to send message', 'error');
      } finally {
        if (sendBtn) sendBtn.disabled = false;
      }
    });
  }

  _registerServiceWorker() {
    if ('serviceWorker' in navigator) {
      window.addEventListener('load', () => {
        navigator.serviceWorker.register('/sw.js').catch(() => {
          // Service worker registration is optional
        });
      });
    }
  }

  _bindSocketEvents() {
    onSocketEvent('connect', () => {
      this.socketConnected = true;
      this._syncViews();
    });

    onSocketEvent('disconnect', () => {
      this.socketConnected = false;
      this._syncViews();
    });

    onSocketEvent('connect_error', (err) => {
      if (err?.message === 'AUTH_REQUIRED') {
        setStoredToken('');
        this.pinOverlay?.classList.remove('hidden');
      }
    });

    onSocketEvent('accounts:sync', ({ accounts }) => {
      if (Array.isArray(accounts)) {
        this.accounts = accounts;
        this._syncViews();
      }
    });

    onSocketEvent('account:updated', (account) => {
      if (!account?.id) return;
      const idx = this.accounts.findIndex((a) => a.id === account.id);
      if (idx >= 0) {
        this.accounts[idx] = account;
      } else {
        this.accounts.push(account);
      }
      this._syncViews();
    });

    onSocketEvent('account:deleted', ({ sessionId }) => {
      this.accounts = this.accounts.filter((a) => a.id !== sessionId);
      this._syncViews();
    });

    onSocketEvent('session:qr', (payload) => this.qrModal.handleQrEvent(payload));
    onSocketEvent('session:connected', (payload) => this.qrModal.handleConnectedEvent(payload));
    onSocketEvent('message:new', (payload) => this.chatView.handleNewMessage(payload));
    onSocketEvent('chats:updated', (payload) => this.chatView.handleChatsUpdated(payload));
  }

  _syncViews() {
    if (this.currentView === 'home') {
      this.homeView.render(this.accounts, { socketConnected: this.socketConnected });
    } else {
      this.chatView.updateAccounts(this.accounts);
    }
  }

  showHome() {
    this.currentView = 'home';
    this.homeEl?.classList.remove('hidden');
    this.chatEl?.classList.add('hidden');
    this.homeView.render(this.accounts, { socketConnected: this.socketConnected });
  }

  openAccount(account) {
    if (account.status === 'qr' || account.status === 'initializing') {
      this.qrModal.openForExisting(account);
      return;
    }
    this.currentView = 'chat';
    this.homeEl?.classList.add('hidden');
    this.chatEl?.classList.remove('hidden');
    this.chatView.open(account, this.accounts);
  }

  promptDeleteAccount(account) {
    this.pendingDeleteAccount = account;
    const msg = document.getElementById('confirmMessage');
    if (msg) {
      const label = account.name || account.label || account.id;
      msg.innerHTML = `Log out <strong>${label.replace(/[<>&]/g, '')}</strong> and permanently wipe its local session credentials and cached messages?`;
    }
    this.confirmModal?.classList.remove('hidden');
  }

  _closeConfirmModal() {
    this.confirmModal?.classList.add('hidden');
    this.pendingDeleteAccount = null;
  }

  openNewChatModal(account) {
    this.newChatAccount = account;
    const phoneInput = document.getElementById('newChatPhoneInput');
    const msgInput = document.getElementById('newChatMsgInput');
    if (phoneInput) phoneInput.value = '';
    if (msgInput) msgInput.value = '';
    this.newChatModal?.classList.remove('hidden');
    phoneInput?.focus();
  }

  _closeNewChatModal() {
    this.newChatModal?.classList.add('hidden');
    this.newChatAccount = null;
  }

  async refreshAccounts({ notify = false } = {}) {
    try {
      const { accounts } = await api.listAccounts();
      this.accounts = accounts || [];
      this._syncViews();
      if (notify) showToast('Accounts refreshed', 'info', 1800);
    } catch (err) {
      if (err.authRequired) {
        this.pinOverlay?.classList.remove('hidden');
        return;
      }
      if (notify) showToast(err.message || 'Refresh failed', 'error');
    }
  }

  async _connectAndLoad() {
    await this.refreshAccounts();
    connectSocket();
    this.showHome();
  }

  async start() {
    try {
      const health = await api.health();
      if (health.authRequired) {
        try {
          await api.listAccounts();
        } catch (err) {
          if (err.authRequired) {
            this.pinOverlay?.classList.remove('hidden');
            hideSplashScreen(1150);
            return;
          }
        }
      }
      await this._connectAndLoad();
    } catch {
      this.showHome();
      showToast('Unable to reach WhatsHub server. Check connection.', 'error');
    } finally {
      hideSplashScreen(1200);
    }
  }
}

const app = new WhatsHubApp();
app.start();
