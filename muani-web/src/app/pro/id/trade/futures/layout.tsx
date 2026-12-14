import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Muani Futures",
  alternates: { canonical: "/pro/id/trade/futures" },
};

export default function Layout({ children }: { children: ReactNode }) {
  return children;
}
