import type { Metadata } from "next";
import P2PPage from "../../id/p2p-trade/p2p-page";

export const metadata: Metadata = {
  title: "P2P Trading | Muani Pro",
  description: "Browse Muani crypto buy and sell offers denominated in Indonesian Rupiah.",
  alternates: { canonical: "/pro/en/p2p-trade" },
};

export default function Page() {
  return <P2PPage en />;
}
