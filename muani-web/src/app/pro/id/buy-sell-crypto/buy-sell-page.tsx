import QuoteForm, { type Locale } from './quote-form';
import './buy-sell.css';

const guides = [
  {
    image: 'phone',
    icon: 'M4 7h16m-4-4 4 4-4 4m4 6H4m4-4-4 4 4 4',
    id: ['Pilih arah dan aset', 'Tentukan jumlah bayar atau terima', 'Pilih Beli atau Jual, lalu pilih aset. Isi salah satu kolom; kalkulator akan menghitung kolom lainnya jika harga terkini tersedia.'],
    en: ['Choose direction and asset', 'Enter the amount to pay or receive', 'Select Buy or Sell, then choose an asset. Fill in either field and the calculator will fill in the other when a current quote is available.'],
  },
  {
    image: 'quote',
    icon: 'M5 3h14v18l-3-2-4 2-4-2-3 2V3zm4 5h6m-6 4h6',
    id: ['Tinjau estimasi', 'Baca kurs acuan', 'Estimasi memakai kurs pasar yang masih berlaku. Harga akhir bisa berbeda; kalkulator tidak membuat pesanan.'],
    en: ['Review the estimate', 'Check the reference rate', 'Estimates use a current market rate. The final price may differ; the calculator does not place an order.'],
  },
  {
    image: 'phone',
    icon: 'M4 5h16v14H4zM4 9h16m-12 4h5m-5 3h8',
    id: ['Bandingkan penawaran P2P', 'Pahami selisih harga pasar dan P2P', 'Harga dan limit P2P ditentukan oleh masing-masing pengiklan. Gunakan tautan P2P untuk membandingkan penawaran, bukan untuk mengirim dana dari kalkulator.'],
    en: ['Compare P2P offers', 'Compare market and P2P prices', 'Each P2P advertiser sets their own prices and limits. Use the P2P link to browse offers. The calculator cannot send money.'],
  },
] as const;

export default function BuySellPage({ locale = 'id' }: { locale?: Locale }) {
  const en = locale === 'en';
  return <main className="buy-crypto-page" lang={locale}>
    <QuoteForm locale={locale}/>
    <section className="buy-crypto-wrap buy-crypto-steps" aria-labelledby="buy-crypto-steps">
      <h2 id="buy-crypto-steps">{en ? 'How to estimate a buy or sell' : 'Cara menghitung estimasi beli atau jual'}</h2>
      <ol className="buy-crypto-grid" role="list">
        {guides.map(guide => <li key={guide.icon}>
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={guide.icon}/></svg>
          <span>{guide[locale][0]}</span>
        </li>)}
      </ol>
    </section>
    <section className="buy-crypto-wrap buy-crypto-guides" aria-labelledby="buy-crypto-guides">
      <h2 id="buy-crypto-guides">{en ? 'Guides' : 'Panduan'}</h2>
      <div className="buy-crypto-grid">
        {guides.map(guide => <details key={guide.icon}>
          <summary>
            <span className="buy-crypto-art"><img src={`/assets/p2p/guide-${guide.image}.svg`} width={720} height={384} alt="" loading="lazy"/><span aria-hidden="true"/></span>
            <strong>{guide[locale][1]}</strong>
          </summary>
          <p>{guide[locale][2]}</p>
        </details>)}
      </div>
    </section>
  </main>;
}
