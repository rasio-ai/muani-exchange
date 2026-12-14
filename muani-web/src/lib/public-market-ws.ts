export type PublicMarket = 'market' | 'swap';
type Topic = 'thumb' | 'trade-plate' | 'trade' | 'kline';
type Listener = (body: unknown) => void;

export function readPair(value: unknown): string | null {
  return typeof value === 'string' && /^[A-Z0-9]{1,24}\/[A-Z0-9]{1,24}$/i.test(value) ? value.toUpperCase() : null;
}

const clients: Partial<Record<PublicMarket, ReturnType<typeof client>>> = {};

export function subscribePublic(market: PublicMarket, topic: Topic, listen: Listener, symbol?: string): () => void {
  if (typeof window === 'undefined' || typeof WebSocket === 'undefined') return () => {};
  const { protocol, host } = window.location;
  const pair = readPair(symbol);
  if ((protocol !== 'http:' && protocol !== 'https:') || (topic !== 'thumb' && !pair)) return () => {};
  const url = `${protocol === 'https:' ? 'wss' : 'ws'}://${host}/${market}/${market}-ws/websocket`;
  const destination = `/topic/${market}/${topic}${topic === 'thumb' ? '' : `/${pair}`}`;
  return (clients[market] ??= client(url, host))(destination, listen);
}

function client(url: string, host: string) {
  const subscriptions = new Map<string, { destination: string; listen: Listener }>();
  let sequence = 0;
  let socket: WebSocket | undefined;
  let connected = false;
  let retry: ReturnType<typeof setTimeout> | undefined;
  let deadline: ReturnType<typeof setTimeout> | undefined;
  let beat: ReturnType<typeof setInterval> | undefined;

  function send(frame: string) {
    if (socket?.readyState === WebSocket.OPEN) socket.send(frame);
  }

  function subscribe(id: string, destination: string) {
    send(`SUBSCRIBE\nid:${id}\ndestination:${destination}\n\n\0`);
  }

  function reconnect() {
    if (subscriptions.size) retry = setTimeout(open, 10_000);
  }

  function reset() {
    socket = undefined;
    connected = false;
    clearTimeout(deadline);
    clearInterval(beat);
  }

  function open() {
    retry = undefined;
    if (!subscriptions.size) return;
    let ws: WebSocket;
    try {
      ws = new WebSocket(url);
    } catch {
      reconnect();
      return;
    }
    socket = ws;
    deadline = setTimeout(() => ws.close(), 8_000);
    ws.onopen = () => {
      if (socket === ws) send(`CONNECT\naccept-version:1.2,1.1\nhost:${host}\nheart-beat:10000,0\n\n\0`);
    };
    ws.onclose = () => {
      if (socket !== ws) return;
      reset();
      reconnect();
    };
    ws.onmessage = ({ data }) => {
      if (socket !== ws || typeof data !== 'string' || data.length > 512_000) return;
      // ponytail: expect complete frames like the Vue bridge. Add a carry buffer only if splits are observed.
      for (const raw of data.split('\0').slice(0, -1)) {
        if (socket !== ws) return;
        const frame = raw.replace(/^[\r\n]+/, '');
        const separator = /\r?\n\r?\n/.exec(frame);
        if (!separator) continue;
        const [command, ...headers] = frame.slice(0, separator.index).split(/\r?\n/);
        if (command === 'CONNECTED' && !connected) {
          clearTimeout(deadline);
          connected = true;
          beat = setInterval(() => send('\n'), 10_000);
          for (const [id, sub] of subscriptions) subscribe(id, sub.destination);
        } else if (command === 'ERROR') {
          ws.close();
          return;
        } else if (command === 'MESSAGE' && connected) {
          const id = headers.find(header => header.startsWith('subscription:'))?.slice('subscription:'.length);
          const sub = id && subscriptions.get(id);
          if (!sub || headers.find(header => header.startsWith('destination:')) !== `destination:${sub.destination}`) continue;
          let body: unknown;
          try {
            body = JSON.parse(frame.slice(separator.index + separator[0].length));
          } catch {
            continue;
          }
          sub.listen(body);
        }
      }
    };
  }

  return (destination: string, listen: Listener) => {
    const id = `muani-${++sequence}`;
    subscriptions.set(id, { destination, listen });
    if (connected) subscribe(id, destination);
    else if (!socket && retry === undefined) open();
    return () => {
      if (!subscriptions.delete(id)) return;
      if (connected) send(`UNSUBSCRIBE\nid:${id}\n\n\0`);
      if (subscriptions.size) return;
      clearTimeout(retry);
      retry = undefined;
      const ws = socket;
      reset();
      ws?.close();
    };
  };
}
