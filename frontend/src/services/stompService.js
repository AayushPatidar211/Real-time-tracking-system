import { Client } from '@stomp/stompjs';
import { getWsUrl } from '../utils/geoUtils';
import { refreshAccessToken, tokenStorage } from './api';

function isJwtExpiredOrExpiring(token, bufferSeconds = 30) {
  if (!token || typeof token !== 'string') return false;
  const parts = token.split('.');
  if (parts.length !== 3) return false;
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const payload = JSON.parse(atob(padded));
    if (typeof payload?.exp !== 'number') return false;
    return payload.exp * 1000 <= Date.now() + bufferSeconds * 1000;
  } catch {
    return false;
  }
}

function clearExpiredAuthSession() {
  const hadSession = Boolean(
    tokenStorage.getAccessToken() || tokenStorage.getRefreshToken() || tokenStorage.getUser()
  );
  tokenStorage.clear();
  if (hadSession && typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('rt:session-expired'));
  }
}

class StompService {
  constructor() {
    this.client = null;
    this.subscriptions = new Map();
    this.statusListeners = new Set();
    this.connected = false;
  }

  onStatusChange(listener) {
    this.statusListeners.add(listener);
    listener(this.connected);
    return () => this.statusListeners.delete(listener);
  }

  emitStatus(isConnected) {
    this.connected = isConnected;
    this.statusListeners.forEach((fn) => fn(isConnected));
  }

  connect() {
    if (this.client && this.client.active) return;

    this.client = new Client({
      brokerURL: getWsUrl(),
      reconnectDelay: 4000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: async () => {
        let currentToken = tokenStorage.getAccessToken();
        const needsRefresh = !currentToken || isJwtExpiredOrExpiring(currentToken, 30);
        if (needsRefresh && tokenStorage.getRefreshToken()) {
          try {
            currentToken = await refreshAccessToken();
          } catch {
            clearExpiredAuthSession();
            currentToken = null;
          }
        } else if (currentToken && isJwtExpiredOrExpiring(currentToken, 0)) {
          clearExpiredAuthSession();
          currentToken = null;
        }
        if (this.client) {
          this.client.connectHeaders = currentToken
            ? { Authorization: `Bearer ${currentToken}` }
            : {};
        }
      },
      onConnect: () => {
        this.emitStatus(true);
        // Restore active subscriptions on reconnect
        this.subscriptions.forEach((entry, destination) => {
          if (entry.stompSub) {
            try {
              entry.stompSub.unsubscribe();
            } catch {
              // ignore
            }
          }
          entry.stompSub = this.client.subscribe(destination, (frame) => {
            try {
              const payload = JSON.parse(frame.body);
              entry.callbacks.forEach((cb) => cb(payload));
            } catch {
              // ignore malformed payload
            }
          });
        });
      },
      onDisconnect: () => {
        this.emitStatus(false);
      },
      onWebSocketClose: () => {
        this.emitStatus(false);
      },
      onStompError: async (frame) => {
        this.emitStatus(false);
        const msg = (frame?.headers?.message || '').toLowerCase();
        if (msg.includes('token') || msg.includes('jwt') || msg.includes('auth') || msg.includes('expired')) {
          if (tokenStorage.getRefreshToken()) {
            try {
              await refreshAccessToken();
              return;
            } catch {
              clearExpiredAuthSession();
              this.disconnect();
            }
          } else if (tokenStorage.getAccessToken() || tokenStorage.getUser()) {
            clearExpiredAuthSession();
            this.disconnect();
          }
        }
      },
    });

    this.client.activate();
  }

  disconnect() {
    if (this.client) {
      this.subscriptions.forEach((entry) => {
        if (entry.stompSub) {
          try {
            entry.stompSub.unsubscribe();
          } catch {
            // ignore
          }
          entry.stompSub = null;
        }
      });
      this.client.deactivate();
      this.client = null;
    }
    this.emitStatus(false);
  }

  subscribe(destination, callback) {
    let entry = this.subscriptions.get(destination);
    if (!entry) {
      entry = { callbacks: new Set(), stompSub: null };
      this.subscriptions.set(destination, entry);
    }
    entry.callbacks.add(callback);

    if (this.client?.connected && !entry.stompSub) {
      entry.stompSub = this.client.subscribe(destination, (frame) => {
        try {
          const payload = JSON.parse(frame.body);
          entry.callbacks.forEach((cb) => cb(payload));
        } catch {
          // ignore
        }
      });
    }

    return () => {
      const current = this.subscriptions.get(destination);
      if (!current) return;
      current.callbacks.delete(callback);
      if (current.callbacks.size === 0) {
        if (current.stompSub) {
          try {
            current.stompSub.unsubscribe();
          } catch {
            // ignore
          }
        }
        this.subscriptions.delete(destination);
      }
    };
  }

  publish(destination, body) {
    if (!this.client?.connected) {
      return false;
    }
    this.client.publish({
      destination,
      body: JSON.stringify(body),
    });
    return true;
  }
}

export const stompService = new StompService();
