import { LocalizedLink } from "../../../components/locale";
import P2PMarket from "./market";
import "./trade.css";

const steps = [
  ["Pilih penawaran", "Choose an offer", "Pilih Beli atau Jual, lalu saring aset, nominal IDR, dan metode pembayaran.", "Choose Buy or Sell, then filter by asset, IDR amount, and payment method.", "M4 5h16v14H4zM4 9h16m-12 4h5m-5 3h8"],
  ["Cek detail", "Review the details", "Bandingkan harga, aset yang tersedia, dan batas transaksi setiap penawaran.", "Compare the price, available crypto, and limits of each offer.", "m19 13-7 7a3 3 0 0 1-4-4l7-7a2 2 0 1 1 3 3l-7 7m0-3 4-4M7 10l4-4a5 5 0 0 1 7 7"],
  ["Buka rincian", "Open the details", "Periksa kembali limit serta metode pembayaran. Membuka rincian tidak membuat pesanan.", "Check the limits and payment methods again. Opening the details does not create an order.", "M5 12l4 4L19 6M5 20h14"],
] as const;
const resources = [
  ["Pahami harga dan limit", "Understand prices and limits", "Bandingkan harga per aset, stok, dan limit setiap pengiklan sebelum memilih.", "Compare the price per asset, available quantity, and limits before choosing an offer.", "quote"],
  ["Kenali info penawaran", "Read the offer details", "Jumlah transaksi yang ditampilkan berasal dari pengiklan. Itu bukan persentase keberhasilan atau jaminan pembayaran.", "The trade count comes from the advertiser. It is not a completion rate or a payment guarantee.", "phone"],
  ["Jaga data pribadi", "Protect your personal data", "Jangan bagikan kata sandi dana, kode OTP, atau bukti pembayaran di luar alur resmi Muani.", "Never share your fund password, verification code, or payment receipt outside Muani’s official flow.", "phone"],
] as const;
const faq = [
  ["Apa itu perdagangan P2P?", "What is P2P trading?", "P2P mempertemukan pembeli dan penjual kripto. Harga dan limit berasal dari penawaran masing-masing, bukan harga Spot.", "P2P connects crypto buyers and sellers. Each offer sets its own price and limits, separate from the Spot price."],
  ["Apa beda harga dan limit?", "How do price and limits differ?", "Harga adalah nominal IDR per satu aset. Limit adalah batas minimum dan maksimum nilai satu transaksi.", "The price is the IDR amount per unit of crypto. Limits are the minimum and maximum values for one trade."],
  ["Kenapa penawaran tidak terlihat?", "Why are offers missing?", "Cek sisi perdagangan, aset, dan filter di halaman ini. Penawaran tanpa denominasi IDR yang dikonfirmasi backend tidak ditampilkan.", "Check the trade side, asset, and filters on this page. Offers without backend-confirmed IDR denomination are hidden."],
  ["Bagaimana pembayaran dilakukan?", "How are payments made?", "Halaman ini belum membuat pesanan atau menerima pembayaran. Jangan mengirim dana berdasarkan rincian penawaran saja.", "This page does not place orders or accept payments. Do not send funds based on offer details alone."],
] as const;

function HeroArt() {
  return <svg className="p2p-trade-hero-art" viewBox="0 0 300 192" aria-hidden="true" fill="none">
    <defs>
      <linearGradient id="p2p-panel" x1="58" y1="12" x2="252" y2="161" gradientUnits="userSpaceOnUse"><stop stopColor="#254776"/><stop offset="1" stopColor="#101e37"/></linearGradient>
      <linearGradient id="p2p-coin" x2="1" y2="1"><stop stopColor="#a5d5ff"/><stop offset="1" stopColor="#327bfb"/></linearGradient>
    </defs>
    <ellipse cx="158" cy="168" rx="132" ry="19" fill="#123466" opacity=".32"/>
    <g transform="rotate(-11 152 94)">
      <rect x="75" y="33" width="156" height="112" rx="17" fill="#142441" stroke="#2e5692"/>
      <rect x="69" y="26" width="156" height="112" rx="16" fill="url(#p2p-panel)" stroke="#4575ac"/>
      <path d="M70 52h154" stroke="#4575ac"/>
      <path d="M81 39h4m5 0h4m5 0h4" stroke="#86baf9" strokeWidth="3" strokeLinecap="round"/>
      <rect x="86" y="69" width="77" height="9" rx="4" fill="#5477a4"/>
      <rect x="86" y="88" width="61" height="7" rx="3.5" fill="#35537c"/>
      <rect x="86" y="104" width="46" height="7" rx="3.5" fill="#35537c"/>
      <path d="M178 68h19m-5-5 5 5-5 5m-7 14h-18m5-6-5 6 5 5" stroke="#90c7ff" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"/>
    </g>
    <circle cx="208" cy="118" r="38" fill="#1a47a5"/>
    <circle cx="204" cy="113" r="38" fill="url(#p2p-coin)" stroke="#a5d3ff" strokeWidth="2"/>
    <circle cx="204" cy="113" r="29" stroke="#174584" strokeOpacity=".45"/>
    <path d="M188 106h31m-8-8 8 8-8 8m8 7h-31m8-8-8 8 8 8" stroke="#0b3264" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round"/>
    <path d="M45 100v15m-8-7h16m206-64v12m-6-6h12" stroke="#499af6" strokeWidth="2" strokeLinecap="round"/>
    <circle cx="47" cy="65" r="3" fill="#499af6"/>
  </svg>;
}

export default function P2PPage({ en = false }: { en?: boolean }) {
  const locale = en ? 1 : 0;
  return <div className="p2p-trade-page">
    <main className="p2p-trade-main" id="p2p-main">
      <section className="p2p-trade-hero" aria-labelledby="p2p-hero-title">
        <div>
          <h1 id="p2p-hero-title">{en ? <>Buy and sell crypto<br className="p2p-hero-break"/> with P2P</> : <>Gunakan P2P untuk membeli<br className="p2p-hero-break"/> dan menjual kripto</>}</h1>
          <p>{en ? "Compare offers in Indonesian Rupiah on the Muani P2P market." : "Bandingkan penawaran dalam Rupiah di pasar P2P Muani."}</p>
        </div>
        <a className="p2p-trade-hero-promo" href="#p2p-guide-title">
          <div><small>{en ? "MUANI GUIDE" : "PANDUAN MUANI"}</small><strong>{en ? "Get started with P2P" : "Mulai kenali P2P"}</strong><span>{en ? "View guide" : "Lihat panduan"} <b aria-hidden="true">›</b></span></div>
          <HeroArt />
        </a>
      </section>
      <P2PMarket en={en} />
      <section className="p2p-trade-guide" aria-labelledby="p2p-guide-title">
        <h2 id="p2p-guide-title">{en ? "How to browse the P2P market" : "Cara menggunakan pasar P2P"}</h2>
        <ol>{steps.map((step, index) => <li key={step[0]}>
          <div className="p2p-step-icon"><svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={step[4]}/></svg><span>{index + 1}</span></div>
          <h3>{step[locale]}</h3><p>{step[locale + 2]}</p>
        </li>)}</ol>
      </section>
      <section className="p2p-trade-resources mt-16 lg:mt-24" aria-labelledby="p2p-resources-title">
        <h2 id="p2p-resources-title" className="text-[clamp(22px,2.3vw,28px)] leading-tight font-bold">{en ? "P2P guides" : "Panduan P2P"}</h2>
        <div className="mt-6 grid items-start gap-4 md:grid-cols-3">{resources.map(item => <details key={item[0]} className="group min-w-0">
          <summary className="cursor-pointer list-none rounded-lg font-semibold hover:underline [&::-webkit-details-marker]:hidden">
            <img className="mb-2 block h-auto w-full rounded-xl" src={`/assets/p2p/guide-${item[4]}.svg`} width={720} height={384} alt="" loading="lazy"/>
            <strong>{item[locale]}</strong><span className="ml-2 inline-block group-open:rotate-45" aria-hidden="true">＋</span>
          </summary>
          <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{item[locale + 2]}</p>
        </details>)}</div>
      </section>
      <section className="p2p-trade-faq" aria-labelledby="p2p-faq-title">
        <h2 id="p2p-faq-title">FAQ</h2>
        {faq.map(item => <details key={item[0]}><summary>{item[locale]}<span aria-hidden="true"/></summary><p>{item[locale + 2]}</p></details>)}
      </section>
      <section className="p2p-trade-method-info" aria-labelledby="p2p-method-title">
        <h2 id="p2p-method-title">{en ? "Payment methods" : "Metode pembayaran"}</h2>
        <ul>
          <li><b>{en ? "Bank transfer" : "Transfer bank"}</b><span>{en ? "Shown only on offers that support local bank transfer in IDR." : "Hanya ditampilkan pada penawaran yang mendukung transfer bank lokal dalam IDR."}</span></li>
          <li><b>GoPay</b><span>{en ? "Shown only when the offer includes GoPay. Muani does not process payments on this page." : "Hanya ditampilkan jika tersedia pada penawaran. Muani tidak memproses pembayaran di halaman ini."}</span></li>
        </ul>
      </section>
      <nav className="p2p-trade-crumb" aria-label={en ? "Breadcrumb" : "Jejak navigasi"}><LocalizedLink href="/pro/id/markets">Muani Pro</LocalizedLink><span aria-hidden="true">›</span><span aria-current="page">P2P</span></nav>
    </main>
  </div>;
}
