import { getStoredToken } from './api.js';

let socketInstance = null;
const listeners = new Map();

export function onSocketEvent(event, handler) {
  if (!listeners.has(event)) {
    listeners.set(event, new Set());
  }
  listeners.get(event).add(handler);
  return () => listeners.get(event)?.delete(handler);
}

function dispatch(event, payload) {
  const set = listeners.get(event);
  if (!set) return;
  for (const fn of set) {
    try {
      fn(payload);
    } catch (err) {
      console.error('Socket listener error:', event, err);
    }
  }
}

export function connectSocket() {
  if (socketInstance) {
    socketInstance.disconnect();
    socketInstance = null;
  }

  if (typeof window.io !== 'function') {
    return null;
  }

  const token = getStoredToken();
  socketInstance = window.io({
    auth: token ? { token } : {},
    reconnection: true,
    reconnectionDelay: 1000,
    reconnectionDelayMax: 8000,
  });

  const events = [
    'connect',
    'disconnect',
    'connect_error',
    'accounts:sync',
    'account:updated',
    'account:deleted',
    'session:qr',
    'session:connected',
    'chats:updated',
    'message:new',
  ];

  for (const evt of events) {
    socketInstance.on(evt, (payload) => dispatch(evt, payload));
  }

  return socketInstance;
}
