// Solicitudes de películas y series + aviso «Ya está» (la campana).
// Se guardan en este navegador (localStorage "pelipe:pedidos2") y, con sesión iniciada, también en users/{uid}.pedidos
// (la app/TV usa el mismo formato). La campana solo aparece cuando algo que pediste ya está en el catálogo.
const KEY = 'pelipe:pedidos2';
let syncFn = null, syncT = 0;

const norm = s => String(s || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
const read = () => { try { const a = JSON.parse(localStorage.getItem(KEY) || '[]'); return Array.isArray(a) ? a : []; } catch { return []; } };
const write = a => { try { localStorage.setItem(KEY, JSON.stringify(a.slice(-40))); } catch { } };
const keyOf = r => (r.id ? 'tmdb:' + r.id : 'txt:' + norm(r.titulo));

function push() {
  if (!syncFn) return;
  clearTimeout(syncT);
  syncT = setTimeout(() => { try { Promise.resolve(syncFn(read())).catch(() => { }); } catch { } }, 800);
}

/** Guarda una solicitud recién enviada. r: { id (TMDB, '' si es texto libre), titulo, ot (título original), anio, tipo } */
export function add(r) {
  if (!r || !r.titulo) return;
  const a = read(), k = keyOf(r);
  const i = a.findIndex(x => x.k === k);
  const x = { k, id: r.id ? String(r.id) : '', titulo: String(r.titulo), ot: String(r.ot || ''), anio: String(r.anio || ''), tipo: String(r.tipo || ''), t: Date.now(), v: 0 };
  if (i >= 0) a[i] = x; else a.push(x);
  write(a);
  push();
}

/** Une lo que hay en la cuenta (users/{uid}.pedidos) con lo de este navegador. */
export function mergeCloud(c) {
  if (!Array.isArray(c)) return;
  const m = new Map(read().map(x => [x.k, x]));
  for (const x of c) {
    if (!x || !x.k) continue;
    const o = m.get(x.k);
    if (!o) m.set(x.k, { k: String(x.k), id: String(x.id || ''), titulo: String(x.titulo || ''), ot: String(x.ot || ''), anio: String(x.anio || ''), tipo: String(x.tipo || ''), t: Number(x.t) || 0, v: x.v ? 1 : 0 });
    else if ((Number(x.t) || 0) > (Number(o.t) || 0)) Object.assign(o, { anio: String(x.anio || ''), t: Number(x.t), v: x.v ? 1 : 0 }); // manda lo último que hizo la persona, en cualquier equipo
    else if (x.v && (Number(x.t) || 0) === (Number(o.t) || 0)) o.v = 1;
  }
  write([...m.values()].sort((a, b) => a.t - b.t));
  push();
}

export function setSync(fn) { syncFn = fn; if (fn) push(); }

export const hayPendientes = () => read().some(x => !x.v);

const esEp = x => String(x.k).startsWith('ep:');
const coincide = (x, p) => {
  if (esEp(x)) return false;
  if (x.id && p.tmdb && String(p.tmdb) === String(x.id)) return true;
  const y = Number(x.anio) || 0;
  const t = norm(p.titulo);
  return !!t && (t === norm(x.titulo) || (x.ot && t === norm(x.ot))) && (!y || !p.anio || Math.abs(Number(p.anio) - y) <= 1);
};

/** Solicitudes sin ver cuyo título ya está en el catálogo, y series seguidas con episodios nuevos: [{ x, p, ep }]. nEps(p) = episodios disponibles */
export function pendientes(all, nEps) {
  const out = [];
  for (const x of read()) {
    if (x.v) continue;
    if (esEp(x)) { // serie que sigue: hay más episodios que la última vez que la abrió
      const p = all.find(q => String(q.id) === x.k.slice(3)), n = p && nEps ? nEps(p) : 0;
      if (p && n > Number(x.anio)) out.push({ x, p, ep: n });
      continue;
    }
    const p = all.find(q => coincide(x, q));
    if (p) out.push({ x, p });
  }
  return out;
}

export function visto(k, n) {
  const a = read(), x = a.find(y => y.k === k);
  if (x && esEp(x)) { if (Number(n) > Number(x.anio)) { x.anio = String(n); x.t = Date.now(); write(a); push(); } return; }
  if (x && !x.v) { x.v = 1; write(a); push(); }
}

/** Abrir un título del catálogo (por cualquier camino) también cuenta como visto el aviso de esa solicitud. */
export function vistoPorTitulo(p, n) {
  const a = read(); let ch = false;
  for (const x of a) if (!x.v && x.k === 'ep:' + p.id && Number(n) > Number(x.anio)) { x.anio = String(n); x.t = Date.now(); ch = true; }
  for (const x of a) if (!x.v && coincide(x, p)) { x.v = 1; ch = true; }
  if (ch) { write(a); push(); }
}

/* ---------- «Avísame» ----------
   Un estreno se guarda igual que una solicitud (k = tmdb:<id>). Una serie en emisión se guarda como k = ep:<id de la serie>,
   con los episodios que ya había en `anio` y sin título (así las versiones viejas de la app no la confunden con una solicitud). */
export const sigue = k => read().some(x => x.k === k && !x.v);
export function seguirSerie(id, n) {
  const a = read().filter(x => x.k !== 'ep:' + id);
  a.push({ k: 'ep:' + id, id: '', titulo: '', ot: '', anio: String(n || 0), tipo: 'ep', t: Date.now(), v: 0 });
  write(a); push();
}
export function dejar(k) {
  const a = read(), x = a.find(y => y.k === k);
  if (x) { x.v = 1; x.t = Date.now(); write(a); push(); }
}
