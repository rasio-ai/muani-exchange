import { existsSync } from "node:fs";
import { createServer, request } from "node:http";
import { fileURLToPath } from "node:url";
import next from "next";
import send from "next/dist/compiled/send/index.js";

const hostname = "127.0.0.1";
const port = Number(process.env.PORT ?? 3000);
if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error("Invalid PORT");
const root = fileURLToPath(new URL("./", import.meta.url));
const out = fileURLToPath(new URL("./out/", import.meta.url));
const dev = process.argv[2] === "--dev";
const app = dev ? next({ dev, dir: root, hostname, port }) : null;
if (app) await app.prepare();
else if (!existsSync(out)) throw new Error("Run npm run build before starting the preview");
const render = app?.getRequestHandler();
const backend = /^\/(?:uc|market|exchange|swap|otc)\//;
const otcRead = /^\/otc\/(?:coin\/all|advertise\/page-by-unit|order\/pre)$/;
const trustedHost = host => host === `${hostname}:${port}` || host === `localhost:${port}`;
const sameOrigin = req => trustedHost(req.headers.host) && (!req.headers.origin || req.headers.origin === `http://${req.headers.host}`)
  && !["cross-site", "same-site"].includes(req.headers["sec-fetch-site"]);
const publicRead = /^\/(?:market\/(?:symbol|symbol-info|symbol-thumb(?:-trend)?|ctc-usdt|history|exchange-plate-mini|latest-trade|htx-spot|indicative-spot)|swap\/(?:symbol|symbol-info|symbol-thumb|history|reference\/(?:history|quote)|exchange-plate-mini|latest-trade))$/;
const publicSocket = /^\/(?:market\/market-ws|swap\/swap-ws)\/websocket$/;

function error(res, status, message) {
  if (res.headersSent) return res.destroy();
  res.writeHead(status, { "Content-Type": "application/json", "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" });
  res.end(JSON.stringify({ error: message }));
}

const server = createServer(async (req, res) => {
  if (!trustedHost(req.headers.host)) return error(res, 403, "Invalid host");
  const pathname = req.url.split("?", 1)[0];
  if (backend.test(pathname)) {
    // Keep the checked route and the gateway's decoded route in the same namespace.
    if (/(?:\\|\/\/|(?:^|\/)\.{1,2}(?:\/|$)|%(?:2e|2f|5c|25))/i.test(pathname)) return error(res, 400, "Invalid path");
    const otc = pathname.startsWith("/otc/");
    const guestRead = otc || pathname === "/uc/support/country";
    if (otc && !otcRead.test(pathname)) return error(res, 404, "OTC route unavailable");
    if (!sameOrigin(req) || (!publicRead.test(pathname) && req.headers.origin !== `http://${req.headers.host}`)) return error(res, 403, "Invalid origin");
    if (guestRead ? req.method !== "POST" : !["GET", "POST"].includes(req.method)) return error(res, 405, "Method not allowed");
    const headers = {};
    for (const name of ["content-type", "content-length", "accept", "lang", "x-auth-token"]) {
      if (req.headers[name] && !(guestRead && name === "x-auth-token")) headers[name] = req.headers[name];
    }
    const upstream = request({ hostname, port: 8801, path: guestRead ? pathname : req.url, method: req.method, headers, timeout: 10_000 }, received => {
      res.writeHead(received.statusCode ?? 502, {
        "Content-Type": received.headers["content-type"] ?? "application/octet-stream",
        "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff",
      });
      received.on("error", () => res.destroy()).pipe(res);
    });
    upstream.on("timeout", () => upstream.destroy()).on("error", () => error(res, 502, "Exchange gateway unavailable"));
    res.on("close", () => { if (!res.writableEnded) upstream.destroy(); });
    req.pipe(upstream);
    return;
  }
  if (render) {
    try { return await render(req, res); } catch { return error(res, 500, "Next dev request failed"); }
  }
  if (req.method !== "GET" && req.method !== "HEAD") return error(res, 405, "Method not allowed");
  send(req, pathname.replace(/\/$/, "") || "/index.html", { root: out, extensions: ["html"], dotfiles: "deny" })
    .on("error", err => { if (res.headersSent) return res.destroy(); res.writeHead(err.statusCode ?? 500).end(); })
    .pipe(res);
});
server.on("upgrade", (req, socket, head) => {
  if (!publicSocket.test(req.url) || !sameOrigin(req) || req.headers.origin !== `http://${req.headers.host}`) {
    if (app && !backend.test(req.url) && sameOrigin(req)) return app.getUpgradeHandler()(req, socket, head);
    socket.destroy();
    return;
  }
  const headers = { ...req.headers, host: `${hostname}:8801` };
  for (const name of ["authorization", "cookie", "x-auth-token"]) delete headers[name];
  const upstream = request({ hostname, port: 8801, path: req.url, headers, timeout: 10_000 });
  upstream.on("upgrade", (reply, peer, buffered) => {
    upstream.setTimeout(0);
    socket.write(`HTTP/1.1 101 Switching Protocols\r\n${Object.entries(reply.headers).map(([key, value]) => `${key}: ${value}`).join("\r\n")}\r\n\r\n`);
    if (buffered.length) socket.write(buffered);
    if (head.length) peer.write(head);
    peer.on("error", () => socket.destroy()).on("close", () => socket.destroy());
    socket.on("error", () => peer.destroy()).on("close", () => peer.destroy());
    socket.pipe(peer).pipe(socket);
  });
  upstream.on("response", reply => { reply.resume(); socket.destroy(); });
  upstream.on("error", () => socket.destroy()).on("timeout", () => upstream.destroy());
  socket.on("close", () => upstream.destroy());
  upstream.end();
});
server.listen(port, hostname, () => console.log(`Muani ${dev ? "dev" : "preview"}: http://${hostname}:${port}/pro/id/markets`));
