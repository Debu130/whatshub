import { api } from './api.js';
import { escapeHtml, showToast } from './utils.js';

export class QrModal {
  constructor({ onAccountConnected }) {
    this.onAccountConnected = onAccountConnected;
    this.modal = document.getElementById('qrModal');
    this.stage = document.getElementById('qrStage');
    this.labelInput = document.getElementById('qrLabelInput');
    this.closeBtn = document.getElementById('qrCloseBtn');
    this.doneBtn = document.getElementById('qrDoneBtn');
    this.regenBtn = document.getElementById('qrRegenerateBtn');
    this.activeSessionId = null;
    this.pollTimer = null;

    this._bind();
  }

  _bind() {
    this.closeBtn?.addEventListener('click', () => this.close());
    this.doneBtn?.addEventListener('click', () => this.close());
    this.modal?.addEventListener('click', (e) => {
      if (e.target === this.modal) this.close();
    });
    this.regenBtn?.addEventListener('click', () => this.refreshQr());
    this.labelInput?.addEventListener('change', () => this._syncLabel());
    window.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && !this.modal?.classList.contains('hidden')) {
        this.close();
      }
    });
  }

  async _syncLabel() {
    if (!this.activeSessionId) return;
    const label = (this.labelInput?.value || '').trim();
    try {
      await api.updateLabel(this.activeSessionId, label);
    } catch {
      // non-fatal
    }
  }

  _renderLoading(message = 'Generating live QR code…') {
    if (!this.stage) return;
    this.stage.innerHTML = `
      <div class="spinner" aria-hidden="true"></div>
      <p class="qr-status-text">${escapeHtml(message)}</p>
    `;
  }

  _renderQrImage(qrDataUrl) {
    if (!this.stage) return;
    this.stage.innerHTML = `
      <div class="qr-frame">
        <img src="${qrDataUrl}" alt="WhatsApp Web QR Code" />
      </div>
      <p class="qr-status-text">
        <span class="status-dot qr" aria-hidden="true"></span>
        <span>Waiting for scan… refreshes automatically</span>
      </p>
    `;
  }

  _renderError(message) {
    if (!this.stage) return;
    this.stage.innerHTML = `
      <p class="qr-status-text" style="color:var(--status-red);margin-top:0">${escapeHtml(message)}</p>
      <p class="qr-status-text" style="font-size:12px">Tap "Refresh QR" below to try again.</p>
    `;
  }

  _renderSuccess(account) {
    if (!this.stage) return;
    this.stage.innerHTML = `
      <div style="width:52px;height:52px;border-radius:50%;background:var(--accent-green-soft);color:var(--accent-green-dot);display:flex;align-items:center;justify-content:center;margin-bottom:8px">
        <svg width="26" height="26" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
          <path d="M13.78 4.22a.75.75 0 0 1 0 1.06l-7.25 7.25a.75.75 0 0 1-1.06 0L2.22 9.28a.751.751 0 0 1 .018-1.042.751.751 0 0 1 1.042-.018L6 10.94l6.72-6.72a.75.75 0 0 1 1.06 0Z"/>
        </svg>
      </div>
      <p class="qr-status-text" style="color:var(--text-primary);font-weight:600;margin-top:4px">
        Linked: ${escapeHtml(account?.name || 'WhatsApp Account')}
      </p>
      <p class="qr-status-text" style="font-size:12px;margin-top:4px">
        ${escapeHtml(account?.phone || 'Session saved locally')}
      </p>
    `;
  }

  _startPolling() {
    this._stopPolling();
    this.pollTimer = window.setInterval(async () => {
      if (!this.activeSessionId) return;
      try {
        const res = await api.getQr(this.activeSessionId);
        if (res.status === 'connected') {
          this._stopPolling();
          return;
        }
        if (res.qr) {
          this._renderQrImage(res.qr);
        }
      } catch {
        // ignore transient poll errors
      }
    }, 3500);
  }

  _stopPolling() {
    if (this.pollTimer) {
      window.clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  async openNew() {
    this.modal?.classList.remove('hidden');
    if (this.labelInput) {
      this.labelInput.value = '';
      this.labelInput.disabled = false;
    }
    this._renderLoading('Creating isolated session & fetching QR code…');

    try {
      const { account } = await api.createAccount('');
      this.activeSessionId = account.id;
      const qrRes = await api.getQr(account.id);
      if (qrRes.qr) {
        this._renderQrImage(qrRes.qr);
      }
      this._startPolling();
    } catch (err) {
      this._renderError(err.message || 'Could not initialize WhatsApp session.');
    }
  }

  async openForExisting(account) {
    this.modal?.classList.remove('hidden');
    this.activeSessionId = account.id;
    if (this.labelInput) {
      this.labelInput.value = account.label || '';
    }
    this._renderLoading('Connecting to WhatsApp…');

    try {
      const qrRes = await api.getQr(account.id);
      if (qrRes.qr) {
        this._renderQrImage(qrRes.qr);
      } else if (account.status !== 'connected') {
        await api.reconnectAccount(account.id);
      }
      this._startPolling();
    } catch (err) {
      this._renderError(err.message || 'Could not fetch QR code.');
    }
  }

  async refreshQr() {
    if (!this.activeSessionId) return this.openNew();
    this._renderLoading('Refreshing QR code…');
    try {
      await api.reconnectAccount(this.activeSessionId);
      this._startPolling();
    } catch (err) {
      this._renderError(err.message || 'Failed to refresh QR code.');
    }
  }

  handleQrEvent({ sessionId, qr }) {
    if (sessionId !== this.activeSessionId || this.modal?.classList.contains('hidden')) {
      return;
    }
    if (qr) {
      this._renderQrImage(qr);
    }
  }

  handleConnectedEvent({ sessionId, account }) {
    if (sessionId !== this.activeSessionId) return;
    this._stopPolling();
    this._renderSuccess(account);
    showToast(`Linked ${account?.name || 'WhatsApp account'}`, 'success');
    window.setTimeout(() => {
      this.close();
      this.onAccountConnected?.(account);
    }, 950);
  }

  close() {
    this._stopPolling();
    this.modal?.classList.add('hidden');
    this.activeSessionId = null;
  }
}
