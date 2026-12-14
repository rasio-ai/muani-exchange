const supported = { "1m": "1", "3m": "3", "5m": "5", "15m": "15", "30m": "30", "1H": "60", "2H": "120", "3H": "180", "4H": "240", "6H": "360", "12H": "720", "1D": "1D", "3D": "3D", "1W": "1W", "2W": "2W", "1M": "1M" } as const;
export type SpotResolution = (typeof supported)[keyof typeof supported];
export const intervalLabel = (value: SpotResolution) => Object.entries(supported).find(([, interval]) => interval === value)?.[0];

export default function SpotIntervals({ resolution, onChange, mobile = false, terminal = false }: { resolution: SpotResolution; onChange: (value: SpotResolution) => void; mobile?: boolean; terminal?: boolean }) {
  return (Object.entries(supported) as [string, SpotResolution][]).map(([label, value]) => {
    const active = value === resolution;
    return <button key={label} aria-pressed={active} className={`${terminal ? "inline-flex" : mobile ? "hidden max-lg:inline-flex" : "inline-flex max-lg:hidden"} py-2.5 px-3 justify-center items-center text-xs font-semibold leading-4 text-center cursor-pointer h-7 disabled:cursor-default disabled:opacity-50 ${active ? "text-primary" : ""}`} type="button" onClick={() => onChange(value)}>{label}</button>;
  });
}
