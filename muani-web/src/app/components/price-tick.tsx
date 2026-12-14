import { useLocale } from "./locale";

export default function PriceTick({ text, direction = 0 }: { text: string; direction?: number }) {
  const en = useLocale() === "en";
  if (text === "—" || !direction) return <>{text}</>;
  return <span className={`whitespace-nowrap ${direction > 0 ? "text-accent" : "text-color-004"}`}>
    {text} <span aria-hidden="true">{direction > 0 ? "↑" : "↓"}</span>
    <span className="sr-only">{direction > 0 ? (en ? " Price up" : " Harga naik") : (en ? " Price down" : " Harga turun")}</span>
  </span>;
}
