import assert from "node:assert/strict";
import { readFileSync, statSync } from "node:fs";
import { test } from "node:test";

const read = path => readFileSync(new URL(path, import.meta.url), "utf8");

test("disabled sign-in badges and trading chrome have no missing local images", () => {
  const auth = read("./auth-preview.tsx");
  assert.match(auth, /<button key=\{provider\} type="button" disabled\b/);
  assert.match(auth, /\/assets\/rasio\/images\/auth-/);

  const asset = path => {
    const file = statSync(new URL(`../../../public${path}`, import.meta.url));
    assert(file.isFile() && file.size > 0, path);
  };
  for (const path of ["./muani-wordmark.tsx", "./position-share.tsx", "../pro/id/trade/_components/spot-chart.tsx", "../../lib/market-icon.ts"]) {
    const refs = [...read(path).matchAll(/["'](\/assets\/[^"']+)["']/g)];
    assert(refs.length, path);
    for (const [, ref] of refs) asset(ref);
  }
  for (const path of ["rasio/images/auth-google.png", "rasio/images/auth-apple.png", "rasio/svg/lab-launchpool.svg",
    "p2p/guide-phone.svg", "p2p/guide-quote.svg"]) asset(`/assets/${path}`);
  const icons = JSON.parse(read("../../lib/market-icons.json"));
  assert(icons.length);
  for (const file of icons) asset(`/assets/market-icons/${file}`);
});
