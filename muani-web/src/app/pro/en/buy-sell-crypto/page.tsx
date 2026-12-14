import type { Metadata } from 'next';
import BuySellPage from '../../id/buy-sell-crypto/buy-sell-page';

export const metadata: Metadata = {
  title: 'Buy and Sell Crypto | Muani Pro',
  description: 'Estimate rupiah and crypto amounts using market prices. No order or payment is made.',
  alternates: { canonical: '/pro/en/buy-sell-crypto' },
};

export default function Page() {
  return <BuySellPage locale="en"/>;
}
