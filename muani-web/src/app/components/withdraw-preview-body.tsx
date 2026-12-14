"use client";

import { useId, useState } from "react";
import { AssetCoin } from "./asset-ui";
import FundingEmptyIcon from "./funding-empty-icon";
import { LocalizedLink } from "./locale";
import "./withdraw-preview.css";

// ponytail: presentation examples, not Muani's supported networks or transaction inputs.
const examples = {
  USDT: ["TRC20", "ERC20", "BEP20", "Solana"],
  BTC: ["Bitcoin"],
  ETH: ["ERC20", "Arbitrum One"],
  SOL: ["Solana"],
  XRP: ["XRP Ledger"],
  DOGE: ["Dogecoin"],
} as const;
const methods = ["on-chain", "internal"] as const;

export default function WithdrawPreviewBody({ en }: { en: boolean }) {
  const id = useId();
  const [coin, setCoin] = useState<keyof typeof examples | "">("");
  const [method, setMethod] = useState<(typeof methods)[number]>("on-chain");
  const unavailable = en ? "Unavailable in this preview" : "Tidak tersedia dalam pratinjau";

  return <div className="withdraw-preview">
    <h1>{en ? "Withdrawal" : "Penarikan"}</h1>
    <div className="withdraw-notice" id={`${id}-notice`}>
      <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round"><path d="M12 3 2 21h20L12 3ZM12 9v5m0 2v1" /></svg>
      <p><strong>{en ? "UI preview. Do not send funds." : "Pratinjau UI. Jangan kirim dana."}</strong>{" "}
        {en ? "No withdrawals are processed here." : "Penarikan tidak diproses di sini."}</p>
    </div>

    <div className="withdraw-grid">
      <ol className="withdraw-steps" role="list">
        <li>
          <h2><label htmlFor={`${id}-coin`}>{en ? "Select coin" : "Pilih koin"}</label></h2>
          <div className="withdraw-select">
            {coin && <span className="funding-picker-coin" aria-hidden="true"><AssetCoin unit={coin} /></span>}
            <select className="funding-picker" id={`${id}-coin`} value={coin} onChange={event => {
              const value = event.currentTarget.value;
              setCoin(Object.hasOwn(examples, value) ? value as keyof typeof examples : "");
            }}>
              <option value="" disabled>{en ? "Select coin" : "Pilih koin"}</option>
              {Object.keys(examples).map(unit => <option key={unit} value={unit}>{unit}</option>)}
            </select>
          </div>
        </li>
        <li>
          <h2 id={`${id}-method`}>{en ? "Withdrawal method" : "Metode penarikan"}</h2>
          <div className="funding-tabs" role="tablist" aria-labelledby={`${id}-method`} onKeyDown={event => {
            const { key } = event;
            if (key !== "ArrowLeft" && key !== "ArrowRight" && key !== "Home" && key !== "End") return;
            event.preventDefault();
            const next = key === "Home" ? 0 : key === "End" ? 1 : method === "on-chain" ? 1 : 0;
            setMethod(methods[next]);
            event.currentTarget.querySelectorAll<HTMLButtonElement>('[role="tab"]')[next]?.focus();
          }}>
            {methods.map(value => <button key={value} id={`${id}-${value}-tab`} type="button" role="tab"
              aria-selected={method === value} aria-controls={`${id}-${value}`} tabIndex={method === value ? 0 : -1}
              onClick={() => setMethod(value)}>
              {value === "on-chain" ? "On-chain" : en ? "Internal transfer" : "Transfer internal"}
            </button>)}
          </div>
          <div id={`${id}-on-chain`} role="tabpanel" aria-labelledby={`${id}-on-chain-tab`} tabIndex={0} hidden={method !== "on-chain"}>
            <div className="funding-fields">
              <div>
                <label htmlFor={`${id}-network`}>{en ? "Select network" : "Pilih jaringan"}</label>
                <div className="withdraw-select">
                  <select className="funding-picker" key={coin} id={`${id}-network`} defaultValue="" disabled={!coin}>
                    <option value="" disabled>{en ? "Select network" : "Pilih jaringan"}</option>
                    {coin && examples[coin].map(network => <option key={network} value={network}>{network}</option>)}
                  </select>
                </div>
              </div>
              <label>{en ? "Withdrawal address" : "Alamat penarikan"}<input type="text" disabled placeholder={unavailable} /></label>
              <button type="button" disabled aria-describedby={`${id}-notice`}>{en ? "Confirm" : "Konfirmasi"}</button>
            </div>
          </div>
          <div id={`${id}-internal`} role="tabpanel" aria-labelledby={`${id}-internal-tab`} tabIndex={0} hidden={method !== "internal"}>
            <div className="funding-internal">
              <p>{en ? "Transfers to other users are unavailable. Use " : "Transfer ke pengguna lain tidak tersedia. Gunakan "}
                <LocalizedLink className="text-primary underline" href="/pro/id/asset/transfer">Transfer</LocalizedLink>
                {en ? " to move funds between your own Spot and Futures accounts." : " untuk memindahkan saldo antara akun Spot dan Futures milik Anda."}</p>
            </div>
          </div>
        </li>
      </ol>

      <aside className="withdraw-guide" aria-labelledby={`${id}-guide`}>
        <h2 id={`${id}-guide`}>{en ? "Withdrawal guide" : "Panduan penarikan"}</h2>
        <p>{en
          ? "Choose a coin and network to view the on-chain withdrawal form."
          : "Pilih koin dan jaringan untuk melihat tampilan form penarikan on-chain."}</p>
        <a href="#funding-preview-history">{en ? "View history" : "Lihat riwayat"}<span aria-hidden="true">›</span></a>
      </aside>
    </div>

    <section className="withdraw-history" id="funding-preview-history" aria-labelledby={`${id}-history`}>
      <h2 id={`${id}-history`}>{en ? "Withdrawal history" : "Riwayat penarikan"}</h2>
      <div className="withdraw-empty">
        <FundingEmptyIcon />
        <p>{en ? "No withdrawal history in this preview." : "Tidak ada data penarikan dalam pratinjau ini."}</p>
      </div>
    </section>
  </div>;
}
