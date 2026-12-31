/**
 * Shared frontend utilities: escaping, timestamps, status labels, toasts, and mobile swipe-to-delete.
 */

export function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

export function getInitials(name) {
  const clean = String(name || 'WA').trim();
  const parts = clean.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) {
    return (parts[0][0] + parts[1][0]).toUpperCase();
  }
  return clean.slice(0, 2).toUpperCase();
}

export function formatRelativeTime(isoOrMs) {
  if (!isoOrMs) return 'Never';
  const ts = typeof isoOrMs === 'number' ? isoOrMs : Date.parse(isoOrMs);
  if (!Number.isFinite(ts)) return 'Never';
  const diffSec = Math.max(0, Math.floor((Date.now() - ts) / 1000));
  if (diffSec < 15) return 'Just now';
  if (diffSec < 60) return `${diffSec}s ago`;
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return `${diffHr}h ago`;
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay < 7) return `${diffDay}d ago`;
  return new Date(ts).toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
  });
}

export function formatMessageTime(ts) {
  if (!ts) return '';
  return new Date(ts).toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function getStatusLabel(status) {
  switch (status) {
    case 'connected':
      return 'Active';
    case 'qr':
      return 'Awaiting QR scan';
    case 'connecting':
      return 'Connecting…';
    case 'reconnecting':
      return 'Reconnecting…';
    case 'initializing':
      return 'Initializing…';
    case 'logged_out':
      return 'Logged out';
    default:
      return 'Disconnected';
  }
}

export function showToast(message, type = 'info', durationMs = 3400) {
  const container = document.getElementById('toastContainer');
  if (!container) return;
  const el = document.createElement('div');
  el.className = `toast ${type === 'success' ? 'toast-success' : type === 'error' ? 'toast-error' : ''}`;
  el.textContent = message;
  container.appendChild(el);
  window.setTimeout(() => {
    el.style.opacity = '0';
    el.style.transform = 'translateY(8px)';
    el.style.transition = 'opacity 200ms ease, transform 200ms ease';
    window.setTimeout(() => el.remove(), 220);
  }, durationMs);
}

/**
 * Enables touch swipe-left-to-delete on a mobile account bar.
 */
export function attachSwipeToDelete(barEl, onDeleteTriggered) {
  let startX = 0;
  let startY = 0;
  let currentX = 0;
  let tracking = false;
  let horizontalLock = false;

  barEl.addEventListener(
    'touchstart',
    (e) => {
      if (e.touches.length !== 1) return;
      startX = e.touches[0].clientX;
      startY = e.touches[0].clientY;
      currentX = 0;
      tracking = true;
      horizontalLock = false;
    },
    { passive: true }
  );

  barEl.addEventListener(
    'touchmove',
    (e) => {
      if (!tracking || e.touches.length !== 1) return;
      const dx = e.touches[0].clientX - startX;
      const dy = e.touches[0].clientY - startY;

      if (!horizontalLock) {
        if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return;
        if (Math.abs(dy) > Math.abs(dx)) {
          tracking = false;
          return;
        }
        horizontalLock = true;
        barEl.classList.add('swiping');
      }

      if (dx < 0) {
        currentX = Math.max(dx, -120);
        barEl.style.transform = `translateX(${currentX}px)`;
      }
    },
    { passive: true }
  );

  const finish = () => {
    if (!tracking) return;
    tracking = false;
    barEl.classList.remove('swiping');
    const shouldTrigger = currentX <= -86;
    barEl.style.transform = '';
    if (shouldTrigger) {
      onDeleteTriggered();
    }
    currentX = 0;
  };

  barEl.addEventListener('touchend', finish, { passive: true });
  barEl.addEventListener('touchcancel', finish, { passive: true });
}
