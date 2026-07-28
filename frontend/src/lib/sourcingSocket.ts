import { API_URL, tokenStorage } from "./api";

export interface SourcingSocketMessage {
  type?: string;
  event?: string;
  data?: unknown;
  [key: string]: unknown;
}

export interface SourcingSocketOptions {
  onOpen?: () => void;
  onMessage?: (message: SourcingSocketMessage) => void;
  onError?: (event: Event) => void;
  onClose?: (event: CloseEvent) => void;
  reconnect?: boolean;
  maxRetries?: number;
}

export interface SourcingSocketHandle {
  close: () => void;
  reconnect: () => void;
  send: (message: unknown) => void;
}

function websocketUrl(jobId: string): string {
  const base = new URL(API_URL, window.location.origin);
  base.protocol = base.protocol === "https:" ? "wss:" : "ws:";
  base.pathname = `${base.pathname.replace(/\/$/, "")}/ws/sourcing/${encodeURIComponent(jobId)}`;
  base.search = "";
  const token = tokenStorage.get();
  if (token) {
    base.searchParams.set("token", token);
  }
  return base.toString();
}

export function connectSourcingSocket(jobId: string, options: SourcingSocketOptions = {}): SourcingSocketHandle {
  let socket: WebSocket | null = null;
  let closedByClient = false;
  let retryCount = 0;
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  const shouldReconnect = options.reconnect ?? true;
  const maxRetries = options.maxRetries ?? 8;

  function clearReconnectTimer() {
    if (reconnectTimer) {
      window.clearTimeout(reconnectTimer);
      reconnectTimer = null;
    }
  }

  function scheduleReconnect() {
    if (closedByClient || !shouldReconnect || retryCount >= maxRetries) return;
    const delay = Math.min(30000, 1000 * 2 ** retryCount);
    retryCount += 1;
    clearReconnectTimer();
    reconnectTimer = window.setTimeout(open, delay);
  }

  function open() {
    clearReconnectTimer();
    socket?.close();
    socket = new WebSocket(websocketUrl(jobId));

    socket.onopen = () => {
      retryCount = 0;
      options.onOpen?.();
    };

    socket.onmessage = (event) => {
      try {
        options.onMessage?.(JSON.parse(event.data) as SourcingSocketMessage);
      } catch {
        options.onMessage?.({ type: "message", data: event.data });
      }
    };

    socket.onerror = (event) => {
      options.onError?.(event);
    };

    socket.onclose = (event) => {
      options.onClose?.(event);
      scheduleReconnect();
    };
  }

  open();

  return {
    close() {
      closedByClient = true;
      clearReconnectTimer();
      socket?.close();
      socket = null;
    },
    reconnect() {
      closedByClient = false;
      retryCount = 0;
      open();
    },
    send(message: unknown) {
      if (socket?.readyState === WebSocket.OPEN) {
        socket.send(typeof message === "string" ? message : JSON.stringify(message));
      }
    },
  };
}
