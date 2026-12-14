import type { Metadata } from "next";
import P2PPage from "./p2p-page";

export const metadata: Metadata = {
  title: "Perdagangan P2P | Muani Pro",
  description: "Lihat penawaran beli dan jual kripto dalam Rupiah di Muani.",
  alternates: { canonical: "/pro/id/p2p-trade" },
};

export default function Page() {
  return <P2PPage />;
}
