"use client";

import { useEffect, useState } from "react";
import { accountApi, guardAccountSession, type FuturesUsdtAccount } from "../../lib/api";

export function useFuturesUsdt(revision: number | string, active = true, live = true) {
  const [session, setSession] = useState(0);
  const key = `${session}:${revision}`;
  const [snapshot, setSnapshot] = useState<{ key: string; account: FuturesUsdtAccount | null; sameSession: () => boolean }>();

  useEffect(() => {
    if (!active) return;
    let sameSession = guardAccountSession();
    function sync() {
      if (sameSession()) return;
      sameSession = guardAccountSession();
      setSession(value => value + 1);
    }
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener("muani-session", sync);
      window.removeEventListener("storage", sync);
    };
  }, [active]);

  useEffect(() => {
    if (!active) return;
    const controller = new AbortController();
    const sameSession = guardAccountSession();
    let next: ReturnType<typeof setTimeout> | undefined;
    let expires: ReturnType<typeof setTimeout> | undefined;
    async function load() {
      const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12_000)]);
      let sessionLost = false;
      const account = await accountApi<FuturesUsdtAccount>("futures-usdt", undefined, signal).catch((error: Error) => {
        sessionLost = error.message === "session";
        return null;
      });
      if (controller.signal.aborted || !sameSession()) return;
      clearTimeout(expires);
      setSnapshot({ key, account, sameSession });
      if (!live || sessionLost || account?.enabled === false) return;
      if (account?.enabled === true) {
        expires = setTimeout(() => setSnapshot(previous => previous?.account === account
          ? { key, account: { ...account, available: null, reserved: null }, sameSession } : previous), Math.max(0, account.expiresAt - Date.now()));
      }
      next = setTimeout(load, 12_000);
    }
    void load();
    return () => { controller.abort(); clearTimeout(next); clearTimeout(expires); };
  }, [active, key, live]);

  return active && snapshot?.key === key && snapshot.sameSession() ? snapshot.account : undefined;
}
