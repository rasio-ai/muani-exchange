"use client";

import { useId, useState } from "react";
import { AssetCoin } from "./asset-ui";
import FundingEmptyIcon from "./funding-empty-icon";
import { LocalizedLink } from "./locale";
import "./deposit-preview.css";

// ponytail: display examples only. Use verified capabilities if deposits ever go live.
const exampleNetworks = {
  USDT: ["TRC20", "ERC20", "BEP20", "Solana"], BTC: ["Bitcoin"], ETH: ["ERC20", "Arbitrum One"],
  SOL: ["Solana"], XRP: ["XRP Ledger"], DOGE: ["Dogecoin"],
} as const;
type Coin = keyof typeof exampleNetworks;
const coins = Object.keys(exampleNetworks);
const isCoin = (value: string): value is Coin => Object.hasOwn(exampleNetworks, value);
const historyId = "funding-preview-history";

export default function DepositPreviewBody({ en }: { en: boolean }) {
  const id = useId();
  const [coin, setCoin] = useState<Coin>("USDT");
  const [network, setNetwork] = useState("");
  const [filter, setFilter] = useState<Coin | "">("");
  const noAddress = en ? "No deposit address or QR code is available in this preview." : "Alamat deposit dan kode QR tidak tersedia dalam pratinjau ini.";
  const history = en ? "Deposit history" : "Riwayat deposit";
  const columns = en ? ["Currency", "Amount", "Network", "Time", "Status"] : ["Mata uang", "Jumlah", "Jaringan", "Waktu", "Status"];

  return <div className="deposit-preview">
    <div className="deposit-preview-warning">
      <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round"><path d="M12 3 2 21h20L12 3ZM12 9v5m0 2v1" /></svg>
      <p><strong>{en ? "UI preview only — do not send funds." : "Hanya pratinjau UI — jangan kirim dana."}</strong><br />{noAddress}</p>
    </div>
    <h1 className="deposit-preview-title">Deposit</h1>
    <div className="deposit-preview-grid">
      <ol className="deposit-preview-steps" role="list">
        <li>
          <h2><label htmlFor={`${id}-coin`}>{en ? "Select coin" : "Pilih koin"}</label></h2>
          <div className="deposit-preview-picker deposit-preview-coin-picker">
            <span className="funding-picker-coin" aria-hidden="true"><AssetCoin unit={coin} /></span>
            <select className="funding-picker" id={`${id}-coin`} value={coin} onChange={event => {
              const value = event.currentTarget.value;
              if (!isCoin(value) || value === coin) return;
              setCoin(value);
              setNetwork("");
            }}>
              {coins.map(value => <option key={value}>{value}</option>)}
            </select>
          </div>
        </li>
        <li>
          <h2><label htmlFor={`${id}-network`}>{en ? "Select network" : "Pilih jaringan"}</label></h2>
          <div className="deposit-preview-picker" data-placeholder={!network}>
            <select className="funding-picker" id={`${id}-network`} value={network} onChange={event => {
              const value = event.currentTarget.value;
              if (exampleNetworks[coin].some(option => option === value)) setNetwork(value);
            }}>
              <option value="" disabled>{en ? "Select network" : "Pilih jaringan"}</option>
              {exampleNetworks[coin].map(value => <option key={value} value={value}>{value}</option>)}
            </select>
          </div>
        </li>
        <li data-pending={!network}>
          <h2>{en ? "Deposit address" : "Alamat deposit"}</h2>
          {network && <div className="deposit-preview-details">
            <dl>
              <div><dt>{en ? "Coin" : "Koin"}</dt><dd>{coin}</dd></div>
              <div><dt>{en ? "Network" : "Jaringan"}</dt><dd>{network}</dd></div>
              <div><dt>{en ? "Deposit to" : "Deposit ke"}</dt><dd>{en ? "Unavailable" : "Tidak tersedia"}</dd></div>
            </dl>
            <p>{noAddress}</p>
          </div>}
        </li>
      </ol>
      <aside className="deposit-preview-faq" aria-labelledby={`${id}-faq`}>
        <div className="deposit-preview-faq-heading">
          <h2 id={`${id}-faq`}>FAQ</h2>
          <LocalizedLink href={`#${historyId}`} className="deposit-preview-history-link">{en ? "View history" : "Lihat riwayat"} <span aria-hidden="true">›</span></LocalizedLink>
        </div>
        <details>
          <summary>{en ? "How do I choose a deposit network?" : "Bagaimana cara memilih jaringan deposit?"}</summary>
          <p>{en ? "Select a coin to see network examples, not a list of supported networks. This page does not accept deposits." : "Pilih koin untuk melihat contoh jaringan, bukan daftar jaringan yang didukung. Halaman ini tidak menerima deposit."}</p>
        </details>
        <LocalizedLink href="/pro/id/asset/transfer">{en ? "Transfer between accounts" : "Transfer antarakun"} <span aria-hidden="true">›</span></LocalizedLink>
      </aside>
    </div>
    <section className="deposit-preview-history" id={historyId} aria-labelledby={`${id}-history`} tabIndex={-1}>
      <h2 id={`${id}-history`}>{history}</h2>
      <div className="deposit-preview-picker deposit-preview-filter">
        <select className="funding-picker" aria-label={en ? "Filter deposit history by coin" : "Filter riwayat deposit berdasarkan koin"} value={filter} onChange={event => {
          const value = event.currentTarget.value;
          setFilter(isCoin(value) ? value : "");
        }}>
          <option value="">{en ? "All coins" : "Semua koin"}</option>
          {coins.map(value => <option key={value}>{value}</option>)}
        </select>
      </div>
      <table aria-labelledby={`${id}-history`}>
        <thead><tr>{columns.map(label => <th scope="col" key={label}>{label}</th>)}</tr></thead>
        <tbody><tr><td colSpan={columns.length}>
          <div className="deposit-preview-empty">
            <FundingEmptyIcon />
            <p role="status">{filter
              ? (en ? `No ${filter} history in this preview.` : `Tidak ada riwayat ${filter} dalam pratinjau ini.`)
              : (en ? "No data in this preview." : "Tidak ada data dalam pratinjau ini.")}</p>
          </div>
        </td></tr></tbody>
      </table>
    </section>
  </div>;
}
