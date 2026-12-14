import type { Metadata } from "next";
import type { ReactNode } from "react";
import { spotTitle } from "./spot-title";

export const metadata: Metadata = {
  title: spotTitle,
  alternates: { canonical: "/pro/id/trade/BTC_IDR" },
};

export default function Layout({ children }: { children: ReactNode }) {
  return children;
}
