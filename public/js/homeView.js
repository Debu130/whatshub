import {
  attachSwipeToDelete,
  escapeHtml,
  formatRelativeTime,
  getInitials,
  getStatusLabel,
} from './utils.js';

export class HomeView {
  constructor(container, callbacks) {
    this.container = container;
    this.callbacks = callbacks;
    this.searchQuery = '';
  }

  render(accounts, { socketConnected = true } = {}) {
    if (!this.container) return;

    const q = this.searchQuery.trim().toLowerCase();
    const filtered = q
      ? accounts.filter((acc) => {
          return (
            (acc.name || '').toLowerCase().includes(q) ||
            (acc.label || '').toLowerCase().includes(q) ||
            (acc.phone || '').toLowerCase().includes(q) ||
            (acc.id || '').toLowerCase().includes(q)
          );
        })
      : accounts;

    const activeCount = accounts.filter((a) => a.status === 'connected').length;
    const totalUnread = accounts.reduce((sum, a) => sum + (a.unreadTotal || 0), 0);

    const statsStripHtml = `
      <div class="stats-strip" aria-label="Account summary">
        <div class="stat-card">
          <div class="stat-value active">${activeCount}</div>
          <div class="stat-label">Active</div>
        </div>
        <div class="stat-card">
          <div class="stat-value total">${accounts.length}</div>
          <div class="stat-label">Linked</div>
        </div>
        <div class="stat-card">
          <div class="stat-value">${totalUnread}</div>
          <div class="stat-label">Unread</div>
        </div>
      </div>
    `;

    const toolbarHtml = `
      ${statsStripHtml}
      <div class="home-toolbar">
        <div class="home-heading-group">
          <h1 class="home-heading">Accounts</h1>
          <span class="counter-pill" title="Active / Total linked accounts">
            ${activeCount}/${accounts.length} active
          </span>
        </div>
        <div class="home-toolbar-right">
          ${
            accounts.length > 0
              ? `
            <div class="search-wrap">
              <svg width="14" height="14" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
                <path d="M10.68 11.74a6 6 0 0 1-7.922-8.982 6 6 0 0 1 8.982 7.922l3.04 3.04a.749.749 0 0 1-.326 1.275.749.749 0 0 1-.734-.215ZM11.5 7a4.499 4.499 0 1 0-8.997 0A4.499 4.499 0 0 0 11.5 7Z"/>
              </svg>
              <input
                id="accountSearchInput"
                type="search"
                class="text-input search-input"
                placeholder="Filter accounts…"
                value="${escapeHtml(this.searchQuery)}"
                aria-label="Filter accounts"
              />
            </div>
          `
              : ''
          }
        </div>
      </div>
    `;

    // Empty state: prominent centered "+" button
    if (accounts.length === 0) {
      this.container.innerHTML = `
        ${toolbarHtml}
        <div class="empty-state">
          <button id="emptyAddBtn" class="empty-plus-btn" type="button" aria-label="Link your first WhatsApp account">
            <svg width="32" height="32" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
              <path d="M7.75 2a.75.75 0 0 1 .75.75V7h4.25a.75.75 0 0 1 0 1.5H8.5v4.25a.75.75 0 0 1-1.5 0V8.5H2.75a.75.75 0 0 1 0-1.5H7V2.75A.75.75 0 0 1 7.75 2Z"/>
            </svg>
          </button>
          <h2>Link your first WhatsApp account</h2>
          <p>Tap the <strong>+</strong> button to generate a live QR code and connect multiple isolated WhatsApp accounts on one screen — 100% free and locally persisted.</p>
        </div>
        <div class="home-footer-note">
          <span>Status: <code>${socketConnected ? 'Live sync online' : 'Reconnecting…'}</code></span>
          <span>Sessions persist locally in <code>data/sessions/</code></span>
        </div>
      `;

      document
        .getElementById('emptyAddBtn')
        ?.addEventListener('click', () => this.callbacks.onAddAccount?.());
      return;
    }

    const rowsHtml = filtered.length
      ? filtered
          .map((acc) => {
            const status = acc.status || 'disconnected';
            const statusText = getStatusLabel(status);
            const displayName = acc.name || acc.label || 'WhatsApp Account';
            const avatarContent = acc.avatarUrl
              ? `<img src="${escapeHtml(acc.avatarUrl)}" alt="${escapeHtml(displayName)}" loading="lazy" />`
              : escapeHtml(getInitials(displayName));

            return `
              <div class="account-swipe-row" data-id="${escapeHtml(acc.id)}">
                <div class="swipe-delete-bg" aria-hidden="true">
                  <svg width="15" height="15" viewBox="0 0 16 16" fill="currentColor">
                    <path d="M11 1.75V3h2.25a.75.75 0 0 1 0 1.5H2.75a.75.75 0 0 1 0-1.5H5V1.75C5 .784 5.784 0 6.75 0h2.5C10.216 0 11 .784 11 1.75ZM4.496 6.675l.66 6.6a.25.25 0 0 0 .249.225h5.19a.25.25 0 0 0 .249-.225l.66-6.6a.75.75 0 0 1 1.492.149l-.66 6.6A1.748 1.748 0 0 1 10.595 15h-5.19a1.75 1.75 0 0 1-1.741-1.575l-.66-6.6a.75.75 0 1 1 1.492-.15Z"/>
                  </svg>
                  <span>Log out</span>
                </div>
                <div class="account-bar" role="button" tabindex="0" data-action="open" data-id="${escapeHtml(acc.id)}">
                  <div class="account-bar-main">
                    <span class="status-dot ${escapeHtml(status)}" title="${escapeHtml(statusText)}"></span>
                    <div class="account-avatar">${avatarContent}</div>
                    <div class="account-meta">
                      <div class="account-title-line">
                        <span class="account-name">${escapeHtml(displayName)}</span>
                        ${
                          acc.label && acc.label !== displayName
                            ? `<span class="account-label-tag">${escapeHtml(acc.label)}</span>`
                            : ''
                        }
                        ${
                          acc.unreadTotal > 0
                            ? `<span class="unread-pill">${acc.unreadTotal}</span>`
                            : ''
                        }
                      </div>
                      <div class="account-sub-line">
                        <span class="account-status-label ${escapeHtml(status)}">${escapeHtml(statusText)}</span>
                        ${acc.phone ? `<span>·</span><span>${escapeHtml(acc.phone)}</span>` : ''}
                        ${acc.chatCount ? `<span>·</span><span>${acc.chatCount} chats</span>` : ''}
                      </div>
                    </div>
                  </div>
                  <div class="account-bar-right">
                    <span class="account-last-active" title="Last active">${escapeHtml(formatRelativeTime(acc.lastActiveAt))}</span>
                    <div class="account-actions">
                      ${
                        status === 'qr' || status === 'logged_out' || status === 'disconnected'
                          ? `
                        <button
                          class="icon-btn"
                          type="button"
                          data-action="qr"
                          data-id="${escapeHtml(acc.id)}"
                          title="${status === 'qr' ? 'View QR code' : 'Reconnect / Re-link'}"
                          aria-label="Link or reconnect account"
                        >
                          <svg width="15" height="15" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
                            <path d="M0 1.75C0 .784.784 0 1.75 0h3.5C6.216 0 7 .784 7 1.75v3.5A1.75 1.75 0 0 1 5.25 7h-3.5A1.75 1.75 0 0 1 0 5.25Zm1.75-.25a.25.25 0 0 0-.25.25v3.5c0 .138.112.25.25.25h3.5a.25.25 0 0 0 .25-.25v-3.5a.25.25 0 0 0-.25-.25ZM9 1.75C9 .784 9.784 0 10.75 0h3.5C15.216 0 16 .784 16 1.75v3.5A1.75 1.75 0 0 1 14.25 7h-3.5A1.75 1.75 0 0 1 9 5.25Zm1.75-.25a.25.25 0 0 0-.25.25v3.5c0 .138.112.25.25.25h3.5a.25.25 0 0 0 .25-.25v-3.5a.25.25 0 0 0-.25-.25ZM0 10.75C0 9.784.784 9 1.75 9h3.5C6.216 9 7 9.784 7 10.75v3.5A1.75 1.75 0 0 1 5.25 16h-3.5A1.75 1.75 0 0 1 0 14.25Zm1.75-.25a.25.25 0 0 0-.25.25v3.5c0 .138.112.25.25.25h3.5a.25.25 0 0 0 .25-.25v-3.5a.25.25 0 0 0-.25-.25ZM10 9.5a.5.5 0 0 1 .5-.5h1a.5.5 0 0 1 .5.5v1a.5.5 0 0 1-.5.5h-1a.5.5 0 0 1-.5-.5Zm3.5 0a.5.5 0 0 1 .5-.5h1a.5.5 0 0 1 .5.5v1a.5.5 0 0 1-.5.5h-1a.5.5 0 0 1-.5-.5ZM12 12a.5.5 0 0 1 .5-.5h1a.5.5 0 0 1 .5.5v1a.5.5 0 0 1-.5.5h-1a.5.5 0 0 1-.5-.5Zm-2 2a.5.5 0 0 1 .5-.5h1a.5.5 0 0 1 .5.5v1a.5.5 0 0 1-.5.5h-1a.5.5 0 0 1-.5-.5Zm4 0a.5.5 0 0 1 .5-.5h1a.5.5 0 0 1 .5.5v1a.5.5 0 0 1-.5.5h-1a.5.5 0 0 1-.5-.5Z"/>
                          </svg>
                        </button>
                      `
                          : ''
                      }
                      <button
                        class="icon-btn danger"
                        type="button"
                        data-action="delete"
                        data-id="${escapeHtml(acc.id)}"
                        title="Log out & delete session"
                        aria-label="Log out and delete ${escapeHtml(displayName)}"
                      >
                        <svg width="15" height="15" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
                          <path d="M11 1.75V3h2.25a.75.75 0 0 1 0 1.5H2.75a.75.75 0 0 1 0-1.5H5V1.75C5 .784 5.784 0 6.75 0h2.5C10.216 0 11 .784 11 1.75ZM4.496 6.675l.66 6.6a.25.25 0 0 0 .249.225h5.19a.25.25 0 0 0 .249-.225l.66-6.6a.75.75 0 0 1 1.492.149l-.66 6.6A1.748 1.748 0 0 1 10.595 15h-5.19a1.75 1.75 0 0 1-1.741-1.575l-.66-6.6a.75.75 0 1 1 1.492-.15Z"/>
                        </svg>
                      </button>
                    </div>
                  </div>
                </div>
              </div>
            `;
          })
          .join('')
      : `<div class="chat-empty-note">No accounts match "<strong>${escapeHtml(this.searchQuery)}</strong>".</div>`;

    this.container.innerHTML = `
      ${toolbarHtml}
      <div class="repo-list-box">
        <div class="repo-list-header">
          <span class="repo-list-header-left">
            <svg width="14" height="14" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
              <path d="M2 2.5A2.5 2.5 0 0 1 4.5 0h8.75a.75.75 0 0 1 .75.75v12.5a.75.75 0 0 1-.75.75h-2.5a.75.75 0 0 1 0-1.5h1.75v-2h-8a1 1 0 0 0-.714 1.7.75.75 0 1 1-1.072 1.05A2.495 2.495 0 0 1 2 11.5Zm10.5-1h-8a1 1 0 0 0-1 1v6.708A2.486 2.486 0 0 1 4.5 9h8ZM5 12.25a.25.25 0 0 1 .25-.25h3.5a.25.25 0 0 1 .25.25v3.25a.25.25 0 0 1-.4.2l-1.45-1.087a.249.249 0 0 0-.3 0L5.4 15.7a.25.25 0 0 1-.4-.2Z"/>
            </svg>
            <span>Connected Sessions</span>
          </span>
          <span class="connection-pill">
            <span class="status-dot ${socketConnected ? 'connected' : 'reconnecting'}"></span>
            <span>${socketConnected ? 'live' : 'syncing'}</span>
          </span>
        </div>
        ${rowsHtml}
      </div>

      <!-- Always show "+" button right below saved accounts -->
      <button id="listAddBtn" class="add-account-bar" type="button">
        <span class="add-account-plus-circle" aria-hidden="true">+</span>
        <span>Add another WhatsApp account</span>
      </button>

      <div class="home-footer-note">
        <span>Tip: Tap any account to open chats, or swipe left on mobile to log out.</span>
        <span>Isolated local auth state · Zero paid APIs</span>
      </div>
    `;

    // Bind search input
    const searchInput = document.getElementById('accountSearchInput');
    if (searchInput) {
      searchInput.addEventListener('input', (e) => {
        this.searchQuery = e.target.value;
        this.render(accounts, { socketConnected });
        const nextInput = document.getElementById('accountSearchInput');
        if (nextInput) {
          nextInput.focus();
          nextInput.setSelectionRange(nextInput.value.length, nextInput.value.length);
        }
      });
    }

    // Bind bottom "+" button
    document
      .getElementById('listAddBtn')
      ?.addEventListener('click', () => this.callbacks.onAddAccount?.());

    // Bind account bar clicks, actions, and swipe-to-delete
    this.container.querySelectorAll('.account-bar').forEach((bar) => {
      const id = bar.getAttribute('data-id');
      const acc = accounts.find((a) => a.id === id);
      if (!acc) return;

      bar.addEventListener('click', (e) => {
        const actionBtn = e.target.closest('button[data-action]');
        if (actionBtn) {
          e.stopPropagation();
          const action = actionBtn.getAttribute('data-action');
          if (action === 'delete') this.callbacks.onDeleteAccount?.(acc);
          if (action === 'qr') this.callbacks.onRelinkAccount?.(acc);
          return;
        }
        this.callbacks.onOpenAccount?.(acc);
      });

      bar.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          this.callbacks.onOpenAccount?.(acc);
        }
      });

      attachSwipeToDelete(bar, () => this.callbacks.onDeleteAccount?.(acc));
    });
  }
}
