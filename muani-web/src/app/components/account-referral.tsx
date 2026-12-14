"use client";

import { useEffect, useState } from "react";
import { accountApi } from "../../lib/api";
import { LocalizedLink, useLocale } from "./locale";

type Profile = { promotionCode?: string | null };
type Referral = { state: "loading" | "session" | "error" } | { state: "ready"; code: string };

const panel = "asset-panel asset-panel-body grid gap-4 @min-[40rem]:grid-cols-2";
const action = "asset-action min-h-11!";

export default function AccountReferral() {
  const en = useLocale() === "en";
  const [referral, setReferral] = useState<Referral>({ state: "loading" });
  const [revision, refresh] = useState(0);
  const [copied, setCopied] = useState<"yes" | "error">();

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]);
    accountApi<Profile>("profile", undefined, signal).then(profile => {
      if (!controller.signal.aborted) {
        const code = profile?.promotionCode;
        setReferral({ state: "ready", code: typeof code === "string" && code.trim() ? code : "" });
      }
    }).catch(error => {
      if (!controller.signal.aborted) setReferral({ state: error instanceof Error && error.message === "session" ? "session" : "error" });
    });
    return () => controller.abort();
  }, [revision]);

  const code = referral.state === "ready" ? referral.code : "";
  async function copyCode() {
    try {
      await navigator.clipboard.writeText(code);
      setCopied("yes");
    } catch {
      setCopied("error");
    }
  }

  return <div className="@container grid min-w-0 gap-4">
    <section className={panel} aria-labelledby="referral-heading">
      <div>
        <h2 id="referral-heading" className="text-base font-semibold">{en ? "Account referrals" : "Referral akun"}</h2>
        <p className="mt-1 text-muted-foreground">{en ? "Find the referral code linked to your account." : "Lihat kode referral yang terhubung dengan akun Anda."}</p>
      </div>
      <div className="min-w-0">
        <p id="referral-code-label" className="mb-2 font-semibold">{en ? "Your referral code" : "Kode referral Anda"}</p>
        {code ? <div className="flex min-w-0">
          <input aria-labelledby="referral-code-label" className="min-w-0 flex-1 rounded-s-lg border border-e-0 border-border bg-color-006 px-3 font-mono focus-visible:z-10" readOnly value={code} spellCheck={false} />
          <button type="button" className={`${action} asset-action-primary shrink-0 rounded-s-none!`} onClick={() => void copyCode()}>{en ? "Copy code" : "Salin kode"}</button>
        </div> : referral.state === "session" ? <LocalizedLink className={action} href="/pro/id/login">{en ? "Log in to view code" : "Masuk untuk melihat kode"}</LocalizedLink>
        : referral.state === "error" ? <div className="flex flex-wrap items-center gap-2">
          <p role="alert" className="text-muted-foreground">{en ? "Couldn’t load the referral code." : "Kode referral gagal dimuat."}</p>
          <button type="button" className={action} onClick={() => { setReferral({ state: "loading" }); refresh(value => value + 1); }}>{en ? "Retry" : "Coba lagi"}</button>
        </div> : <p role="status" className="flex min-h-11 items-center text-muted-foreground">{referral.state === "loading" ? (en ? "Loading referral code…" : "Memuat kode referral…") : (en ? "No referral code is available for this account." : "Kode referral tidak tersedia untuk akun ini.")}</p>}
        {code && <p role="status" className="mt-1 min-h-5 text-muted-foreground">{copied === "yes" ? (en ? "Code copied." : "Kode disalin.") : copied === "error" ? (en ? "Couldn’t copy. Select the code to copy it manually." : "Gagal menyalin. Pilih kode untuk menyalinnya secara manual.") : ""}</p>}
      </div>
    </section>
    {/* ponytail: the gateway returns only a code. Replace these unavailable states when it exposes verified stats. */}
    <section className={panel} aria-labelledby="commission-status-heading">
      <div>
        <h2 id="commission-status-heading" className="text-base font-semibold">{en ? "Commission status" : "Status komisi"}</h2>
        <p className="mt-1 text-muted-foreground">{en ? "Commission history is not available here." : "Riwayat komisi tidak tersedia di sini."}</p>
      </div>
      <dl className="divide-y divide-border">
        {[en ? "Referred accounts" : "Akun yang dirujuk", en ? "Total commission" : "Total komisi"].map(label => <div key={label} className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 py-2 first:pt-0 last:pb-0">
          <dt>{label}</dt>
          <dd className="text-muted-foreground">{en ? "Not available" : "Tidak tersedia"}</dd>
        </div>)}
      </dl>
    </section>
  </div>;
}
