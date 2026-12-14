export const SITE_ORIGIN = (process.env.NEXT_PUBLIC_SITE_ORIGIN ?? "").replace(/\/$/, "");
export const STATIC_PREVIEW = process.env.NEXT_PUBLIC_MUANI_STATIC_PREVIEW === "1";
// ponytail: UI control only; the public gateway must also block unverified registration.
export const OPERATOR_LOGIN_ONLY = process.env.NEXT_PUBLIC_MUANI_OPERATOR_LOGIN_ONLY === "1";
export const MARKET_ONLY = !OPERATOR_LOGIN_ONLY && process.env.NEXT_PUBLIC_MUANI_MARKET_ONLY === "1";
