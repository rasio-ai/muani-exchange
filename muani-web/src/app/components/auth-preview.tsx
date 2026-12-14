"use client";

import { useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { accountApi, registerPhone } from "../../lib/api";
import { MARKET_ONLY, OPERATOR_LOGIN_ONLY, STATIC_PREVIEW } from "../../lib/site";
import { LocalizedLink, LocalizedTitle, useLocale } from "./locale";

export default function AuthPreview({ register = false }: { register?: boolean }) {
  const en = useLocale() === "en";
  const registrationClosed = OPERATOR_LOGIN_ONLY && register;
  const title = registrationClosed ? (en ? "Registration is closed" : "Pendaftaran ditutup") : register ? (en ? "Sign up" : "Daftar") : (en ? "Log in to Muani" : "Login dengan Akun Muani");
  const unavailable = en ? "Not available yet" : "Belum tersedia";
  const [showPassword, setShowPassword] = useState(false);
  const [state, setState] = useState<"idle" | "busy" | "success">("idle");
  const [error, setError] = useState("");
  const [invalid, setInvalid] = useState<"account" | "password">();
  const pending = useRef<AbortController | null>(null);
  const busy = state !== "idle";
  const successText = en ? "Login successful." : "Login berhasil.";
  const account = useRef<HTMLInputElement>(null);
  const name = useRef<HTMLInputElement>(null);
  const password = useRef<HTMLInputElement>(null);
  const confirm = useRef<HTMLInputElement>(null);
  const router = useRouter();
  const field = "h-10 w-full rounded-sm border border-border bg-background px-3 text-sm outline-none focus:border-primary focus:ring-1 focus:ring-primary aria-invalid:border-color-004";
  const link = "font-semibold text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary";

  useEffect(() => () => pending.current?.abort(), []);
  useEffect(() => {
    if (state !== "success") return;
    const timer = window.setTimeout(() => router.replace(`/pro/${en ? "en" : "id"}/dashboard`), 1000);
    return () => window.clearTimeout(timer);
  }, [en, router, state]);

  if (STATIC_PREVIEW || MARKET_ONLY || registrationClosed) return (
    <main className="mx-auto max-w-md px-4 py-16">
      <LocalizedTitle text={`${title} | Muani Exchange`} />
      <h1 className="text-2xl font-semibold">{title}</h1>
      <p className="my-4 text-sm text-muted-foreground">{registrationClosed
        ? (en ? "Log in with the account your operator provided." : "Masuk dengan akun yang diberikan operator.")
        : MARKET_ONLY
        ? (en ? "Market data is live. Account access is not public yet." : "Data pasar live. Akses akun belum dibuka untuk publik.")
        : (en ? "Account access is disabled in this preview." : "Akses akun dinonaktifkan di pratinjau ini.")}</p>
      <LocalizedLink href={registrationClosed ? "/pro/id/login" : "/pro/id/markets"} className={link}>
        {registrationClosed ? (en ? "Log in" : "Login") : (en ? "Back to markets" : "Kembali ke Market")}
      </LocalizedLink>
    </main>
  );

  return (
    <main className="flex min-h-[calc(100svh-3.5rem)] flex-col items-center px-4 pt-[clamp(3rem,15vh,9rem)] pb-8 text-foreground">
      <LocalizedTitle text={`${title} | Muani Exchange`} />
      <section className="w-full max-w-[26rem]" aria-labelledby="auth-title">
        <h1 id="auth-title" className="text-[1.75rem] leading-10 font-semibold">{title}</h1>
        <form autoComplete="off" noValidate={!register} onChange={() => { setError(""); setInvalid(undefined); }} onSubmit={async event => {
          event.preventDefault();
          if (busy || pending.current) return;
          const user = account.current?.value.trim() ?? "", pass = password.current?.value ?? "";
          setError("");
          setInvalid(undefined);
          if (!register) {
            const mobile = user.replace(/[\s-]/g, "");
            if (!user || user.length > 193 || !(user.includes("@") ? /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(user) : /^\+?\d{8,15}$/.test(mobile))) {
              setError(en ? "Enter a valid email address or mobile number." : "Masukkan email atau nomor HP yang valid.");
              setInvalid("account");
              account.current?.focus();
              return;
            }
            if (!pass || pass.length > 128) {
              setError(en ? "Enter your password (up to 128 characters)." : "Masukkan kata sandi (maksimal 128 karakter).");
              setInvalid("password");
              password.current?.focus();
              return;
            }
          } else if (pass !== confirm.current?.value) {
            setError(en ? "Passwords do not match." : "Kata sandi tidak cocok.");
            return;
          }
          const attempt = new AbortController();
          pending.current = attempt;
          const signal = () => AbortSignal.any([attempt.signal, AbortSignal.timeout(15_000)]);
          setShowPassword(false);
          setState("busy");
          try {
            if (register) await registerPhone(user, name.current?.value ?? "", pass, signal());
            await accountApi("login", { username: user, password: pass }, signal());
            setState("success");
          } catch (failure) {
            if (attempt.signal.aborted) return;
            const code = (failure as Error).message;
            setError(code === "credentials" ? (en ? "Email, mobile number, or password is incorrect." : "Email, nomor HP, atau kata sandi salah.")
              : code === "rate_limited" ? (en ? "Too many attempts. Try again later." : "Terlalu banyak percobaan. Coba lagi nanti.")
              : code === "invalid_input" ? (en ? "Check the fields and try again." : "Periksa isian dan coba lagi.")
              : code === "rejected" && register ? (en ? "Registration rejected. Check the phone number and username." : "Pendaftaran ditolak. Periksa nomor HP dan nama pengguna.")
              : (en ? "Account service unavailable. Try again in a moment." : "Layanan akun belum tersedia. Coba lagi sebentar."));
            setState("idle");
          } finally {
            pending.current = null;
            if (password.current) password.current.value = "";
            if (confirm.current) confirm.current.value = "";
          }
        }} className={`grid min-w-0 gap-4 ${register ? "mt-6" : "mt-12"}`}>
          <label className="grid gap-2 text-xs leading-4 font-semibold">
            {register ? (en ? "Mobile phone" : "Nomor HP") : (en ? "Email or mobile phone" : "Email atau nomor HP")}
            <input ref={account} type={register ? "tel" : "text"} autoComplete={register ? "tel" : "username"} autoCapitalize="none" spellCheck={false}
              className={field} disabled={busy} required maxLength={193} aria-invalid={invalid === "account" || undefined} aria-describedby={invalid === "account" ? "auth-error" : undefined} />
          </label>
          {register && <label className="grid gap-2 text-xs leading-4 font-semibold">
            {en ? "Username" : "Nama pengguna"}
            <input ref={name} type="text" autoComplete="nickname" className={field} disabled={busy} required minLength={3} maxLength={20} />
          </label>}
          <div className="grid gap-2">
            <div className="flex items-center justify-between gap-2 text-xs leading-4 font-semibold">
              <label htmlFor="muani-password">{en ? "Password" : "Kata sandi"}</label>
              {!register && <button type="button" disabled title={unavailable} className="text-primary">
                {en ? "Forgot password?" : "Lupa Password?"}
              </button>}
            </div>
            <div className="relative">
              <input ref={password} id="muani-password" type={showPassword ? "text" : "password"} className={`${field} pr-11`} disabled={busy} autoComplete={register ? "new-password" : "current-password"} required minLength={register ? 6 : undefined} maxLength={register ? 20 : 128}
                aria-invalid={invalid === "password" || undefined} aria-describedby={invalid === "password" ? "auth-error" : undefined} />
              <button type="button" disabled={busy} className="absolute inset-y-0 right-0 grid w-11 cursor-pointer place-items-center rounded-sm focus-visible:outline-2 focus-visible:outline-primary disabled:cursor-not-allowed"
                aria-label={showPassword ? (en ? "Hide password" : "Sembunyikan kata sandi") : (en ? "Show password" : "Tampilkan kata sandi")}
                aria-controls="muani-password" onClick={() => setShowPassword(value => !value)}>
                <svg aria-hidden="true" viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M2 12c2.4-4 5.7-6 10-6s7.6 2 10 6c-2.4 4-5.7 6-10 6s-7.6-2-10-6Z" />
                  <circle cx="12" cy="12" r="2.5" />
                  {!showPassword && <path d="m3 3 18 18" />}
                </svg>
              </button>
            </div>
          </div>
          {register && <label className="grid gap-2 text-xs leading-4 font-semibold">
            {en ? "Confirm password" : "Konfirmasi kata sandi"}
            <input ref={confirm} type={showPassword ? "text" : "password"} autoComplete="new-password" className={field} disabled={busy} required minLength={6} maxLength={20} />
          </label>}
          <p id="auth-error" role="alert" className={error ? "rounded-sm border border-color-004 bg-color-007 p-3 text-sm text-foreground" : "sr-only"}>{error}</p>
          <div role="status" className={state === "success" ? "rounded-sm border border-accent bg-color-008 p-3 text-sm text-foreground" : "sr-only"}>
            {state === "success" ? `${successText} ${en ? "Opening your dashboard…" : "Membuka dashboard…"}` : state === "busy" ? (en ? "Checking your account…" : "Memeriksa akun…") : ""}
          </div>
          <button type="submit" disabled={busy} className="grid h-10 w-full cursor-pointer place-items-center rounded-sm bg-primary text-center text-sm font-semibold text-white hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:cursor-not-allowed disabled:opacity-60">
            {state === "success" ? successText : register ? (busy ? (en ? "Creating account…" : "Membuat akun…") : (en ? "Create Muani account" : "Buat Akun Muani")) : busy ? (en ? "Signing in…" : "Sedang masuk…") : (en ? "Log in" : "Login")}
          </button>
        </form>
        <div className={`grid ${register ? "mt-4 gap-2" : "mt-8 gap-4"}`}>
          <div className="flex items-center gap-2 text-xs text-muted-foreground before:h-px before:flex-1 before:bg-border after:h-px after:flex-1 after:bg-border">
            {en ? "or" : "atau"}
          </div>
          <div className="grid gap-4">
          {(["Google", "Apple"] as const).map(provider => (
            <button key={provider} type="button" disabled title={unavailable} className="relative flex h-10 items-center justify-center rounded-sm border border-border px-11 text-sm font-semibold text-foreground">
              <img alt="" width={20} height={20} className={`absolute left-6 size-5 object-contain ${provider === "Apple" ? "[[data-theme=light]_&]:invert" : ""}`}
                src={`/assets/rasio/images/auth-${provider.toLowerCase()}.png`} />
              {en ? `${register ? "Sign up" : "Log in"} with ${provider}` : `${register ? "Daftar" : "Login"} dengan ${provider}${register && provider === "Apple" ? " ID" : ""}`}
            </button>
          ))}
          </div>
        </div>
        <p className="mt-4 text-center text-xs leading-5 text-muted-foreground">
          {register ? (en ? "Use an Indonesian mobile number. This environment does not send an SMS code." : "Gunakan nomor HP Indonesia. Lingkungan ini tidak mengirim kode SMS.")
            : (en ? "Log in with your existing exchange account." : "Masuk dengan akun exchange yang sudah terdaftar.")}
        </p>
        {!OPERATOR_LOGIN_ONLY && <p className={`mt-5 flex flex-wrap items-center gap-x-3 text-sm ${register ? "justify-center" : ""}`}>
          {register && (en ? "Already have a Muani account?" : "Sudah punya akun Muani?")}
          <LocalizedLink href={register ? "/pro/id/login" : "/pro/id/register"} className={`inline-flex min-h-10 items-center text-xs ${link}`}>
            {register ? (en ? "Log in now" : "Masuk Sekarang") : (en ? "Sign up now" : "Daftar Sekarang")}
          </LocalizedLink>
        </p>}
      </section>
      {register && <div className="mt-auto pt-16 text-center">
        <button type="button" disabled title={unavailable} className="text-xs font-semibold text-primary">
          {en ? "Register as a company" : "Daftar Sebagai Perusahaan"}
        </button>
      </div>}
    </main>
  );
}
