export const labPageSize = 24;
export type LabProject = { id: number; name: string; token: string; asset: string | null; type: number; step: number; start: string | null; end: string | null; supply: number | null };
const object = (value: unknown) => value && typeof value === "object" && !Array.isArray(value) ? value as Record<string, unknown> : null;
const clean = (value: unknown) => typeof value === "string" ? value.trim() : "";
const unit = (value: unknown) => /^[A-Z0-9]{1,20}$/.test(clean(value)) ? clean(value) : null;
const readDate = (value: unknown) => {
  const text = clean(value);
  const date = /^\d{4}-\d{2}-\d{2}(?=[ T]|$)/.exec(text)?.[0];
  const midnight = date ? Date.parse(`${date}T00:00:00Z`) : NaN;
  return date && Number.isFinite(midnight) && new Date(midnight).toISOString().slice(0, 10) === date ? date : null;
};

export function parseLabPage(payload: unknown, page: number): { projects: LabProject[]; more: boolean } {
  const obj = object(payload), data = object(obj?.data), rows = data?.content;
  const totalPages = data?.totalPages;
  if (obj?.code !== 0 || !Array.isArray(rows) || rows.length > labPageSize || !Number.isSafeInteger(totalPages) || (totalPages as number) < 0 || data?.number !== page - 1) throw new Error("lab_unavailable");
  const projects = rows.flatMap(row => {
    const item = object(row);
    if (!item || item.status !== 1 || !Number.isSafeInteger(item.id) || (item.id as number) < 1 || ![0, 1, 2, 3].includes(item.step as number) || ![1, 2, 3, 4, 5, 6].includes(item.type as number)) return [];
    // Local catalogue includes seeded demo entries. Don't display them as Muani campaigns.
    const text = [item.title, item.titleEN, item.detail, item.detailEN, item.content, item.contentEN].map(clean);
    if (item.unit === "TMK" || text.some(value => /\b(?:demo|tickmark|simulasi|fixture)\b|no real tokens/i.test(value))) return [];
    const token = unit(item.unit);
    if (!token) return [];
    const title = text[1] || text[0];
    const amount = item.totalSupply;
    return [{ id: item.id as number, name: title.slice(0, 100) || token, token, asset: unit(item.type === 6 ? item.lockedUnit : item.acceptUnit),
      type: item.type as number, step: item.step as number, start: readDate(item.startTime), end: readDate(item.endTime),
      supply: typeof amount === "number" && Number.isFinite(amount) && amount > 0 ? amount : null }];
  });
  return { projects, more: (totalPages as number) > page };
}

export function labStatus(project: LabProject, now = Date.now()) {
  if (project.step === 3) return "ended";
  if (project.step === 2) return "settling";
  // No zone in the legacy feed. Classify only dates already past in every time zone; never advertise a countdown.
  if (!project.start || !project.end || project.start > project.end) return "unknown";
  if (now >= Date.parse(`${project.end}T00:00:00Z`) + 40 * 3_600_000) return "ended";
  const start = Date.parse(`${project.start}T00:00:00Z`), end = Date.parse(`${project.end}T00:00:00Z`);
  if (project.step === 0 || now < start - 14 * 3_600_000) return "upcoming";
  return now >= start + 40 * 3_600_000 && now < end - 14 * 3_600_000 ? "ongoing" : "unknown";
}
