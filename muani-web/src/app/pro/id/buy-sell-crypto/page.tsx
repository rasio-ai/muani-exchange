import type { Metadata } from 'next';
import BuySellPage from './buy-sell-page';

export const metadata: Metadata = {
  title: 'Beli dan Jual Kripto | Muani Pro',
  description: 'Perkirakan jumlah rupiah dan kripto berdasarkan harga pasar. Tidak ada pesanan atau pembayaran.',
  alternates: { canonical: '/pro/id/buy-sell-crypto' },
};

export default function Page() {
  return <BuySellPage/>;
}
