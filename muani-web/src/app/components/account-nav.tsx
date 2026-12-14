"use client";

import { useEffect, useState } from "react";
import { usePathname } from "next/navigation";
import { accountApi } from "../../lib/api";
import { OPERATOR_LOGIN_ONLY } from "../../lib/site";
import { Copy, LocalizedLink } from "./locale";

export default function AccountNav({ mobile = false, onSelect }: { mobile?: boolean; onSelect?: () => void }) {
  const pathname = usePathname();
  const [signedIn, setSignedIn] = useState(false);
  useEffect(() => {
    let request: AbortController;
    function check() {
      request?.abort();
      const current = request = new AbortController();
      accountApi("session", undefined, AbortSignal.any([current.signal, AbortSignal.timeout(5000)]))
        .then(() => { if (!current.signal.aborted) setSignedIn(true); })
        .catch(() => { if (!current.signal.aborted) setSignedIn(false); });
    }
    check();
    window.addEventListener("muani-session", check);
    return () => { request.abort(); window.removeEventListener("muani-session", check); };
  }, [pathname]);
  const item = mobile ? "grid min-h-10 place-items-center rounded-sm border border-border px-3" : "grid h-7 min-w-[5.875rem] place-items-center rounded-sm border border-border px-3 text-xs font-semibold";
  if (mobile) return <LocalizedLink href={signedIn ? "/pro/id/dashboard" : "/pro/id/login"} onClick={onSelect} className={`${item} mt-2 hover:bg-[var(--header-hover)] focus-visible:outline-2 focus-visible:outline-primary`}>
    <Copy text={signedIn ? "Dashboard" : "Login"} />
  </LocalizedLink>;
  return <div className="flex items-center gap-3 max-lg:hidden">
    {signedIn ? <>
      <LocalizedLink href="/pro/id/dashboard" className="px-2">Dashboard</LocalizedLink>
      <LocalizedLink href="/pro/id/wallet" className="px-2">Wallet</LocalizedLink>
      <LocalizedLink href="/pro/id/account" className={item}><Copy text="Akun" /></LocalizedLink>
    </> : <>
      {!OPERATOR_LOGIN_ONLY && <LocalizedLink href="/pro/id/register" className={`${item} border-primary bg-primary text-white`}><Copy text="Daftar" /></LocalizedLink>}
      <LocalizedLink href="/pro/id/login" className={item}><Copy text="Login" /></LocalizedLink>
    </>}
  </div>;
}
