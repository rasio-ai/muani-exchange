'use client';

import { useEffect, useId, useRef, useState, type CSSProperties, type KeyboardEvent } from 'react';
import { marketIcon } from '../../../../lib/market-icon';
import './picker.css';

type Kind = 'asset' | 'payment';
type Props<T extends string> = {
  kind: Kind;
  className?: string;
  label: string;
  value: T;
  options: readonly { value: T; label: string }[];
  onChange: (value: NoInfer<T>) => void;
  describedBy?: string;
};

const bank = 'M3 9 12 4l9 5H3Zm2 11h14M7 12v5m5-5v5m5-5v5';
const wallet = 'M20 9V6H5a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h15v-4m1 0h-6a3 3 0 0 1 0-6h6v6Zm-5-3h.01';
const all = 'M4 6h16M4 12h16M4 18h16';

function Glyph({ path }: { path: string }) {
  return <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={path}/></svg>;
}

function OptionIcon({ kind, value }: { kind: Kind; value: string }) {
  if (kind === 'payment') return <Glyph path={value === 'BANK' ? bank : value === 'GOPAY' ? wallet : all}/>;
  return <img className="p2p-picker-coin" src={marketIcon(value)} width={20} height={20} alt=""/>;
}

export function P2PPicker<T extends string>({ kind, className, label, value, options, onChange, describedBy }: Props<T>) {
  const id = useId();
  const anchorName = `--p2p-picker-${id.replace(/[^a-zA-Z0-9_-]/g, '-')}`;
  const trigger = useRef<HTMLButtonElement>(null);
  const panel = useRef<HTMLDivElement>(null);
  const initialFocus = useRef<number | null>(null);
  const outsidePointer = useRef(false);
  const [open, setOpen] = useState(false);
  const selected = options.findIndex(option => option.value === value);
  const current = options[selected];
  const last = options.length - 1;

  useEffect(() => {
    if (last < 0 && panel.current?.matches(':popover-open')) panel.current.hidePopover();
  }, [last]);

  useEffect(() => {
    if (!open) return;
    function trackClick(event: PointerEvent) {
      const root = trigger.current?.parentElement;
      outsidePointer.current = !!root && !event.composedPath().includes(root);
    }
    document.addEventListener('pointerdown', trackClick, true);
    return () => document.removeEventListener('pointerdown', trackClick, true);
  }, [open]);

  const focusOption = (index: number) => (panel.current?.children[index] as HTMLButtonElement | undefined)?.focus();
  const close = () => {
    panel.current?.hidePopover();
    trigger.current?.focus({ preventScroll: true });
  };
  function navigate(event: KeyboardEvent<HTMLDivElement>) {
    if (!panel.current || last < 0 || event.altKey && event.key !== 'ArrowDown' || event.ctrlKey || event.metaKey) return;
    const popup = panel.current.matches(':popover-open');
    const focused = Array.from(panel.current.children).findIndex(option => option === event.target);
    let next: number;
    switch (event.key) {
      case 'ArrowDown': next = focused < 0 ? Math.max(0, selected) : Math.min(last, focused + 1); break;
      case 'ArrowUp': next = focused < 0 ? (selected < 0 ? last : selected) : Math.max(0, focused - 1); break;
      case 'Home': next = 0; break;
      case 'End': next = last; break;
      case 'Tab': if (popup) close(); return;
      default: return;
    }
    event.preventDefault();
    if (popup) focusOption(next);
    else {
      initialFocus.current = next;
      trigger.current?.click();
    }
  }

  return <div className={className ? `p2p-picker ${className}` : 'p2p-picker'} data-kind={kind} style={{ '--p2p-anchor': anchorName } as CSSProperties} onKeyDown={navigate} onBlur={event => {
    if (event.relatedTarget && !event.currentTarget.contains(event.relatedTarget) && panel.current?.matches(':popover-open')) panel.current.hidePopover();
  }}>
    <button className="p2p-picker-trigger" ref={trigger} type="button" disabled={last < 0}
      aria-label={current ? `${label}: ${current.label}` : label} aria-describedby={describedBy}
      aria-haspopup="listbox" aria-controls={id} aria-expanded={open} popoverTarget={id}
      onClick={event => event.currentTarget.focus({ preventScroll: true })}>
      {current && <OptionIcon kind={kind} value={value}/>}
      <span className="p2p-picker-label">{current?.label ?? label}</span>
      <Glyph path="m6 9 6 6 6-6"/>
    </button>
    <div className="p2p-picker-options" ref={panel} id={id} popover="auto" role="listbox" aria-label={label} onToggle={event => {
      const shown = event.newState === 'open';
      setOpen(shown);
      if (shown) focusOption(initialFocus.current ?? Math.max(0, selected));
      else if (outsidePointer.current && document.activeElement === document.body) trigger.current?.focus({ preventScroll: true });
      initialFocus.current = null;
      outsidePointer.current = false;
    }}>
      {options.map(option => <button key={option.value} className="p2p-picker-option" type="button" role="option" aria-selected={option.value === value} tabIndex={-1} onClick={() => {
        close();
        if (option.value !== value) onChange(option.value);
      }}>
        <OptionIcon kind={kind} value={option.value}/>
        <span className="p2p-picker-label">{option.label}</span>
        {option.value === value && <Glyph path="m5 12 4 4L19 6"/>}
      </button>)}
    </div>
  </div>;
}
