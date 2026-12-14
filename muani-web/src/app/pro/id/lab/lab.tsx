"use client";

import { useEffect, useRef, useState } from "react";
import FundingEmptyIcon from "../../../components/funding-empty-icon";
import { AssetCoin } from "../../../components/asset-ui";
import { useLocale } from "../../../components/locale";
import { labPageSize, labStatus, parseLabPage, type LabProject } from "./lab-feed";
import "../../../components/asset-view.css";
import "../../../components/funding-picker.css";
import "./lab.css";

const groups = ["ongoing", "upcoming", "ended"] as const;
const typeNames = {
  id: ["Peluncuran cepat", "Alokasi peluncuran", "Alokasi pemegang", "Pemesanan token", "Cloud mining", "Penguncian & pelepasan"],
  en: ["First launch", "Launch allocation", "Holder allocation", "Token subscription", "Cloud mining", "Lock & release"],
};
const icons = {
  history: "M4 12a8 8 0 1 1 2 5.3M4 6v6h6m2-4v5l3 1",
  help: "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18Zm-3 6a3 3 0 1 1 4 2.8c-.7.3-1 .7-1 2M12 17h.01",
  chevron: "m9 6 6 6-6 6",
  filter: "M4 5h16l-6 7v6l-4 1v-7z",
  close: "m6 6 12 12M18 6 6 18",
  rules: "M6 3h9l3 3v15H6zM9 10h6m-6 4h6m-6 4h4",
  layers: "m12 3 9 5-9 5-9-5zm-9 9 9 5 9-5m-18 4 9 5 9-5",
};

function Icon({ name, size = 18 }: { name: keyof typeof icons; size?: number }) {
  return <svg aria-hidden="true" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d={icons[name]} /></svg>;
}

const defaultFilters = { type: "", order: "catalogue" };

export default function Lab() {
  const locale = useLocale();
  const en = locale === "en";
  const [tab, setTab] = useState<(typeof groups)[number]>("ongoing");
  const [filters, setFilters] = useState(defaultFilters);
  const [draft, setDraft] = useState(defaultFilters);
  const [state, setState] = useState<{ page: number; projects: LabProject[]; more: boolean }>();
  const [busy, setBusy] = useState(true);
  const [failed, setFailed] = useState(false);
  const [request, setRequest] = useState({ page: 1 });
  const [selected, setSelected] = useState<LabProject>();
  const detail = useRef<HTMLDialogElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const sheet = useRef<HTMLDialogElement>(null);
  const tabs = useRef<HTMLDivElement>(null);
  const labels = en ? ["Ongoing", "Upcoming", "Ended"] : ["Sedang berlangsung", "Segera hadir", "Berakhir"];
  const numbers = new Intl.NumberFormat(en ? "en-US" : "id-ID", { maximumFractionDigits: 8 });
  const notice = en ? "Browse only. Subscriptions, asset locks, and claims are unavailable on this page." : "Hanya lihat. Pemesanan, penguncian aset, dan klaim tidak tersedia di halaman ini.";

  useEffect(() => {
    const controller = new AbortController();
    const page = request.page;
    const query = new URLSearchParams({ pageNo: String(page), pageSize: String(labPageSize), step: "-1" });
    fetch("/uc/activity/page-query", { method: "POST", body: query, cache: "no-store", credentials: "omit", redirect: "error", signal: AbortSignal.any([controller.signal, AbortSignal.timeout(8000)]) })
      .then(response => { if (!response.ok) throw new Error("lab_unavailable"); return response.json(); })
      .then(payload => parseLabPage(payload, page))
      .then(({ projects, more }) => {
        if (controller.signal.aborted) return;
        setState(previous => ({ page, more, projects: page === 1 ? projects : [...new Map([...(previous?.projects ?? []), ...projects].map(item => [item.id, item])).values()] }));
        setFailed(false);
      }).catch(() => { if (!controller.signal.aborted) setFailed(true); })
      .finally(() => { if (!controller.signal.aborted) setBusy(false); });
    return () => controller.abort();
  }, [request]);
  useEffect(() => { if (selected && !detail.current?.open) detail.current?.showModal(); }, [selected]);
  useEffect(() => {
    const strip = tabs.current;
    const active = strip?.querySelector('[aria-selected="true"]');
    if (!strip || !active) return;
    const { left, right } = strip.getBoundingClientRect(), item = active.getBoundingClientRect();
    strip.scrollLeft += item.right > right ? item.right - right : Math.min(0, item.left - left);
  }, [tab, busy]);

  const now = Date.now();
  const projects = (state?.projects ?? []).map(project => ({ project, status: labStatus(project, now) } as const));
  const results = projects.filter(({ project, status }) => (!filters.type || String(project.type) === filters.type) && (status === tab || (tab === "ended" && status === "settling")));
  if (filters.order === "end") results.sort((a, b) => (b.project.end ?? "").localeCompare(a.project.end ?? ""));
  const complete = state && !state.more && !failed && !busy;
  const filtered = !!filters.type || filters.order !== "catalogue";
  const error = en ? "Lab catalogue unavailable." : "Katalog Lab belum tersedia.";
  const archive = () => setTab("ended");
  function load(page: number) {
    if (busy) return;
    setBusy(true); setFailed(false); setRequest({ page });
  }
  function statusText(status: ReturnType<typeof labStatus>) {
    return status === "settling" ? (en ? "Distribution" : "Distribusi") : labels[groups.indexOf(status as typeof tab)] ?? "—";
  }
  const typeName = (project: LabProject) => typeNames[locale][project.type - 1];
  const assetLabel = (project: LabProject) => project.type === 4 ? (en ? "Payment asset" : "Aset pembayaran")
    : project.type === 6 ? (en ? "Release asset" : "Aset pelepasan") : (en ? "Campaign asset" : "Aset program");
  // The public supply for lock/release or mining is not a token reward or locked volume.
  const allocation = (project: LabProject) => project.type <= 4 && project.supply !== null ? `${numbers.format(project.supply)} ${project.token}` : "—";
  const projectAsset = (project: LabProject) => <>
    <div><dt>{en ? "Project type" : "Jenis proyek"}</dt><dd>{typeName(project)}</dd></div>
    <div><dt>{assetLabel(project)}</dt><dd>{project.asset ?? "—"}</dd></div>
  </>;
  const projectDates = (project: LabProject) => <>
    <div><dt>{en ? "Token allocation" : "Alokasi token"}</dt><dd>{allocation(project)}</dd></div>
    <div className="lab-start"><dt>{en ? "Start date" : "Tanggal mulai"}</dt><dd>{project.start ?? "—"}</dd></div>
    <div><dt>{en ? "End date" : "Tanggal berakhir"}</dt><dd>{project.end ?? "—"}</dd></div>
  </>;
  const fields = (value: typeof defaultFilters, change: (value: typeof defaultFilters) => void) => <>
    <label><span>{en ? "Project type" : "Jenis proyek"}</span>
      <select className="funding-picker" value={value.type} onChange={event => change({ ...value, type: event.target.value })}>
        <option value="">{en ? "All projects" : "Semua proyek"}</option>
        {typeNames[locale].map((label, index) => <option key={label} value={String(index + 1)}>{label}</option>)}
      </select>
    </label>
    <label><span>{en ? "Sort by" : "Urut berdasarkan"}</span>
      <select className="funding-picker" value={value.order} onChange={event => change({ ...value, order: event.target.value })}>
        <option value="catalogue">{en ? "Catalogue order" : "Urutan katalog"}</option>
        <option value="end">{en ? "Latest end date" : "Terbaru berakhir"}</option>
      </select>
    </label>
  </>;
  const faq = en ? [
    ["What is Lab?", "Lab is the catalogue for token launches and other Muani exchange programmes. Terms vary by project."],
    ["Who can join a project?", "Eligibility depends on the project. This catalogue does not check eligibility or accept applications."],
    ["Are locked assets released automatically?", "Release rules depend on the specific programme. No assets are locked or released from this page."],
    ["Where can I see the project allocation?", "Open a project to see its public terms. A dash means the catalogue does not provide that value."],
    ["When are tokens distributed?", "Distribution follows the project's own rules. A catalogue status is not proof of a payment or a claim."],
    ["Does Lab show estimated returns?", "No. Public project terms do not establish a return or a personal allocation."],
    ["Can I withdraw an asset early?", "Early release depends on the project terms. This page does not accept release requests."],
    ["What risks should I check?", "Check the terms, dates, restrictions and price risk. Archived projects are not current offers."],
  ] : [
    ["Apa itu Lab?", "Lab adalah katalog peluncuran token dan program bursa Muani. Ketentuan berbeda pada setiap proyek."],
    ["Siapa saja yang bisa berpartisipasi?", "Syarat mengikuti ketentuan masing-masing proyek. Katalog ini tidak memeriksa kelayakan atau menerima pendaftaran."],
    ["Apakah aset yang dikunci akan dibuka otomatis?", "Cara pelepasan mengikuti aturan proyek. Halaman ini tidak mengunci atau melepaskan aset."],
    ["Di mana jumlah alokasi proyek ditampilkan?", "Buka detail proyek untuk melihat ketentuan publik. Tanda — berarti nilai tidak tersedia di katalog."],
    ["Kapan token didistribusikan?", "Jadwal mengikuti aturan proyek. Status katalog bukan bukti pembayaran atau klaim."],
    ["Apakah Lab menampilkan estimasi imbal hasil?", "Tidak. Ketentuan publik tidak menunjukkan imbal hasil atau alokasi pribadi."],
    ["Bisakah saya membuka aset sebelum waktunya?", "Pelepasan lebih awal bergantung pada aturan proyek. Halaman ini tidak menerima permintaan pelepasan."],
    ["Apa saja risiko yang perlu diperhatikan?", "Periksa ketentuan, periode, batasan, dan risiko harga. Arsip bukan penawaran yang masih berlaku."],
  ];
  return <main className="muani-lab" data-tab={tab}>
    <div className="lab-mobile-banner"><Icon name="layers" size={24} /><span><strong>Lab</strong><small>Launchpad Muani</small></span><a className="lab-button lab-button-invert" href="#lab-projects">{en ? "Browse" : "Lihat"}</a></div>
    <section className="lab-hero" aria-labelledby="lab-title"><div className="lab-wrap lab-hero-inner">
      <div className="lab-hero-copy"><h1 id="lab-title">Lab</h1>
        <p>{en ? "Explore token launches and project schedules." : "Jelajahi peluncuran token dan jadwal proyek."}</p>
        <div className="lab-hero-actions">
          <a className="lab-button lab-history" href="#lab-projects" onClick={archive}><Icon name="history" size={16} />{en ? "Project history" : "Lihat riwayat proyek"}</a>
          <a className="lab-button lab-help" href="#lab-faq" aria-label={en ? "Lab guide" : "Panduan Lab"}><Icon name="help" size={17} /></a>
        </div>
      </div>
      <img className="lab-hero-art" src="/assets/rasio/svg/lab-launchpool.svg" width={300} height={300} alt="" />
    </div></section>
    <div className="lab-wrap lab-content">
      <section className="lab-projects" id="lab-projects" tabIndex={-1} aria-label={en ? "Lab projects" : "Proyek Lab"}>
        <div className="lab-tabs-row">
          <div className="lab-tabs" ref={tabs} role="tablist" aria-label={en ? "Project status" : "Status proyek"}>
            {groups.map((group, index) => <button key={group} type="button" role="tab" id={`lab-tab-${group}`} aria-selected={tab === group} aria-controls="lab-project-panel" tabIndex={tab === group ? 0 : -1}
              onClick={() => setTab(group)} onKeyDown={event => {
                const next = event.key === "Home" ? 0 : event.key === "End" ? 2 : event.key === "ArrowRight" ? (index + 1) % groups.length : event.key === "ArrowLeft" ? (index + groups.length - 1) % groups.length : -1;
                if (next < 0) return;
                event.preventDefault(); setTab(groups[next]); document.getElementById(`lab-tab-${groups[next]}`)?.focus();
              }}>{labels[index]}{complete && index < 2 ? ` (${projects.filter(row => row.status === group).length})` : ""}</button>)}
          </div>
          <button type="button" className="lab-filter-open" aria-label={en ? (filtered ? "Project filters active" : "Filter projects") : (filtered ? "Filter proyek aktif" : "Filter proyek")} aria-haspopup="dialog" aria-controls="lab-filters" data-filtered={filtered} onClick={() => { setDraft(filters); sheet.current?.showModal(); }}><Icon name="filter" /></button>
          <span className="lab-notice">{en ? "Browse only" : "Katalog baca-saja"}</span>
        </div>
        <div className="lab-desktop-filters">{fields(filters, setFilters)}</div>
        <div id="lab-project-panel" role="tabpanel" aria-labelledby={`lab-tab-${tab}`} aria-busy={busy} tabIndex={0}>
          {results.length ? <div className="lab-project-list">{results.map(({ project, status }) => <article className="lab-card" key={project.id}>
            <div className="lab-overview">
              <div className="lab-card-title"><AssetCoin unit={project.token} />
                <h3><button type="button" aria-label={`${en ? "Project details" : "Detail proyek"} · ${project.token}`} aria-haspopup="dialog" onClick={event => { trigger.current = event.currentTarget; setSelected(project); }}>{project.token}</button></h3>
                <span className="lab-pill">{statusText(status)}</span>
              </div>
              <span className="lab-project-kind"><Icon name="rules" size={12} />{typeName(project)}</span>
              <dl className="lab-project-stats">{projectDates(project)}</dl>
            </div>
            <div className="lab-card-pool">
              <div className="lab-pool-head">{project.asset && <AssetCoin unit={project.asset} />}<div><h4>{en ? `${project.token} programme` : `Program ${project.token}`}</h4><p>{project.name}</p></div></div>
              <div className="lab-medal" aria-hidden="true"><AssetCoin unit={project.token} />{project.asset && <AssetCoin unit={project.asset} />}</div>
              <dl className="lab-pool-stats">{projectAsset(project)}</dl>
            </div>
          </article>)}</div> : <div className="lab-empty" role="status"><FundingEmptyIcon /><p>{busy ? (en ? "Loading projects…" : "Memuat proyek…")
            : failed ? error : state?.more ? (en ? "No matching projects on the loaded pages." : "Tidak ada proyek yang cocok di halaman yang dimuat.")
              : (en ? "No projects in this section." : "Belum ada proyek di bagian ini.")}</p></div>}
          {failed && results.length > 0 && <p className="lab-list-message" role="status">{error}</p>}
          {failed && <button className="lab-button lab-more" type="button" onClick={() => load(request.page)}>{en ? "Retry" : "Coba lagi"}</button>}
          {state?.more && !failed && <button className="lab-button lab-more" type="button" disabled={busy} onClick={() => load(state.page + 1)}>{busy ? (en ? "Loading…" : "Memuat…") : (en ? "More" : "Lainnya")}<Icon name="chevron" size={14} /></button>}
        </div>
      </section>
      {tab !== "ended" && <section className="lab-guides" aria-labelledby="lab-guides-title">
        <h2 id="lab-guides-title">{en ? "Explore Lab" : "Jelajahi Lab"}</h2>
        <div className="lab-guide-grid">
          <article><h3>{en ? "Lab guide" : "Panduan Lab"}</h3><p>{en ? "Learn how to read the terms and dates of each project." : "Kenali jenis proyek, periode, dan ketentuan di katalog."}</p>
            <a href="#lab-faq">{en ? "Read the guide" : "Lihat panduan"}<Icon name="chevron" size={12} /></a><span className="lab-guide-art"><Icon name="rules" size={50} /></span>
          </article>
          <article><h3>{en ? "Project archive" : "Arsip proyek"}</h3><p>{en ? "Browse programmes that have already ended." : "Lihat kembali program yang sudah berakhir."}</p>
            <a href="#lab-projects" onClick={archive}>{en ? "View archive" : "Lihat arsip"}<Icon name="chevron" size={12} /></a><span className="lab-guide-art"><Icon name="layers" size={52} /></span>
          </article>
        </div>
      </section>}
      <section id="lab-faq" className="lab-faq" aria-labelledby="lab-faq-title" tabIndex={-1}>
        <h2 id="lab-faq-title">FAQ</h2>
        {faq.map(([question, answer], index) => <details id={`lab-faq-${index + 1}`} key={question}>
          <summary><span>{index + 1}. {question}</span><Icon name="chevron" /></summary><p>{answer}</p>
        </details>)}
        <p className="mt-4 text-muted-foreground">{notice}</p>
      </section>
    </div>
    <dialog ref={detail} className="asset-transfer-review lab-dialog lab-detail" aria-labelledby="lab-detail-title" onClose={() => { setSelected(undefined); trigger.current?.focus(); }}>
      {selected && <><h2 id="lab-detail-title">{selected.name}</h2><span className="lab-pill">{statusText(labStatus(selected, now))}</span>
        <dl>{projectAsset(selected)}{projectDates(selected)}</dl><p>{notice}</p><button type="button" className="lab-button" onClick={() => detail.current?.close()}>{en ? "Close" : "Tutup"}</button></>}
    </dialog>
    <dialog ref={sheet} id="lab-filters" className="asset-transfer-review lab-dialog lab-filter-sheet" aria-labelledby="lab-filter-title">
      <form method="dialog" onSubmit={() => setFilters(draft)}>
        <div className="lab-sheet-grip" aria-hidden="true" />
        <div className="lab-sheet-head"><h2 id="lab-filter-title">Filter</h2><button type="button" className="lab-icon-button" aria-label={en ? "Close filters" : "Tutup filter"} onClick={() => sheet.current?.close()}><Icon name="close" /></button></div>
        <div className="lab-sheet-fields">{fields(draft, setDraft)}</div>
        <div className="lab-sheet-actions"><button className="lab-button" type="button" onClick={() => sheet.current?.close()}>{en ? "Cancel" : "Batal"}</button>
          <button className="lab-button lab-button-invert" type="submit">{en ? "Apply" : "Oke"}</button></div>
      </form>
    </dialog>
  </main>;
}
