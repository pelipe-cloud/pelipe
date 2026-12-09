// Logros por visualización (web): suma el tiempo realmente reproducido, sube de nivel y desbloquea medallas.
// Mismas reglas, niveles y medallas que la app. Los datos se guardan en este navegador (localStorage "pelipe:logros").
// Para sincronizar con la cuenta están listos cloudOut() y mergeCloud() (mismo formato que la app: users/{uid}.logros).
const KEY = 'pelipe:logros';
const LV_H = [0, 1, 3, 6, 12, 25, 50, 100, 175, 250, 400, 600];
const LV_N = ['Espectador', 'Curioso', 'Aficionado', 'Habitual', 'Fanático', 'Cinéfilo', 'Maratonista', 'Veterano', 'Leyenda', 'Maestro', 'Titán', 'Inmortal'];
// id, emoji, nombre, descripción, tipo, meta  (h horas · s racha · n noctámbulo · e madrugador · d horas en un día · m películas · p episodios · c series completas)
export const DEFS = [
  ['h1', '🎟', 'Primera función', 'Ve 1 hora en total', 'h', 1],
  ['h10', '🍿', 'Diez horas', 'Ve 10 horas en total', 'h', 10],
  ['h50', '📺', 'Media centena', 'Ve 50 horas en total', 'h', 50],
  ['h100', '🕓', '100 horas', 'Ve 100 horas en total', 'h', 100],
  ['h250', '⭐', '250 horas', 'Ve 250 horas en total', 'h', 250],
  ['h500', '👑', '500 horas', 'Ve 500 horas en total', 'h', 500],
  ['s3', '🔥', 'Racha de 3', 'Ve al menos 10 min durante 3 días seguidos', 's', 3],
  ['s7', '🔥', 'Racha de 7', 'Ve al menos 10 min durante 7 días seguidos', 's', 7],
  ['s30', '🌋', 'Racha de 30', 'Ve al menos 10 min durante 30 días seguidos', 's', 30],
  ['n10', '🌙', 'Noctámbulo', 'Ve 10 min pasada la 1 a. m.', 'n', 10],
  ['e10', '🌅', 'Madrugador', 'Ve 10 min entre las 5 y las 7 a. m.', 'e', 10],
  ['d6', '🛋', 'Maratón', 'Ve 6 horas en un solo día', 'd', 6],
  ['m1', '🎬', 'Primera película', 'Termina 1 película', 'm', 1],
  ['m10', '🎞', 'Diez películas', 'Termina 10 películas', 'm', 10],
  ['m50', '🏆', 'Cincuenta películas', 'Termina 50 películas', 'm', 50],
  ['p10', '📼', 'Diez episodios', 'Termina 10 episodios', 'p', 10],
  ['p50', '📚', 'Cincuenta episodios', 'Termina 50 episodios', 'p', 50],
  ['p200', '🗂', 'Doscientos episodios', 'Termina 200 episodios', 'p', 200],
  ['c1', '✅', 'Serie completa', 'Termina una serie hasta su último episodio (se cuenta desde la app)', 'c', 1],
];
const SUM = ['ms', 'nightMs', 'earlyMs', 'mv', 'ep', 'sd'];
const DEV = 'web';

const load = () => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } };
const store = s => { try { localStorage.setItem(KEY, JSON.stringify(s)); } catch { } };
const dayNum = () => Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 86400000);
const sum = (s, k) => (Number(s[k]) || 0) + (Number(s.oth && s.oth[k]) || 0);

function value(s, t) {
  switch (t) {
    case 'h': return sum(s, 'ms') / 3600000;
    case 's': return Number(s.best) || 0;
    case 'n': return sum(s, 'nightMs') / 60000;
    case 'e': return sum(s, 'earlyMs') / 60000;
    case 'd': return (Number(s.maxDayMs) || 0) / 3600000;
    case 'm': return sum(s, 'mv');
    case 'p': return sum(s, 'ep');
    case 'c': return sum(s, 'sd');
  }
  return 0;
}

function streak(days, today) {
  const set = new Set(days || []);
  let d = today, n = 0;
  if (!set.has(d)) d--;
  while (set.has(d)) { n++; d--; }
  return n;
}

function check(s) {
  const nuevas = [];
  s.un = s.un || {};
  for (const d of DEFS) if (!s.un[d[0]] && value(s, d[4]) >= d[5]) { s.un[d[0]] = Date.now(); nuevas.push(d); }
  return nuevas;
}

/* ---------- subida a la cuenta ---------- */
let syncFn = null, syncT = null;
function schedule() {
  if (!syncFn) return;
  clearTimeout(syncT);
  syncT = setTimeout(() => { try { Promise.resolve(syncFn(cloudOut())).catch(() => { }); } catch { } }, 15000);
}
// fn(obj) guarda obj en users/{uid}.logros; null al cerrar sesión. Si falla (reglas de Firestore), los logros siguen guardados en el navegador.
export function setSync(fn) { syncFn = fn; if (fn) schedule(); else clearTimeout(syncT); }

/* ---------- aviso ---------- */
let toastQ = [], toastOn = false;
function showToast(d) {
  toastQ.push(d);
  if (toastOn) return;
  toastOn = true;
  const next = () => {
    const x = toastQ.shift();
    if (!x) { toastOn = false; return; }
    let el = document.getElementById('lgtoast');
    if (!el) { el = document.createElement('div'); el.id = 'lgtoast'; document.body.appendChild(el); }
    el.innerHTML = `<small>LOGRO DESBLOQUEADO</small><b></b><span></span>`;
    el.querySelector('b').textContent = x[1] + '  ' + x[2];
    el.querySelector('span').textContent = x[3];
    el.classList.add('show');
    setTimeout(() => { el.classList.remove('show'); setTimeout(next, 400); }, 5000);
  };
  next();
}

/* ---------- registro del tiempo ---------- */
function add(ms) {
  const s = load();
  s.ms = (Number(s.ms) || 0) + ms;
  const today = dayNum();
  if (s.dn !== today) { s.dn = today; s.dayMs = 0; }
  s.dayMs = (Number(s.dayMs) || 0) + ms;
  if (s.dayMs > (Number(s.maxDayMs) || 0)) s.maxDayMs = s.dayMs;
  const hr = new Date().getHours();
  if (hr >= 1 && hr < 5) s.nightMs = (Number(s.nightMs) || 0) + ms;
  if (hr >= 5 && hr < 7) s.earlyMs = (Number(s.earlyMs) || 0) + ms;
  if (s.dayMs >= 600000) {
    s.days = Array.isArray(s.days) ? s.days : [];
    if (!s.days.includes(today)) s.days = [...s.days, today].slice(-120);
    s.best = Math.max(Number(s.best) || 0, streak(s.days, today));
  }
  const n = check(s);
  store(s);
  n.forEach(showToast);
  schedule();
}

function finished(key, serie) {
  const s = load();
  s.done = Array.isArray(s.done) ? s.done : [];
  if (s.done.includes(key)) return;
  s.done.push(key);
  if (s.done.length > 3000) s.done = s.done.slice(500);
  if (serie) s.ep = (Number(s.ep) || 0) + 1; else s.mv = (Number(s.mv) || 0) + 1;
  const n = check(s);
  store(s);
  n.forEach(showToast);
  schedule();
}

let pending = 0;
const seen = new WeakMap();
function tick(v) {
  if (v.paused || v.seeking || !isFinite(v.duration)) { seen.set(v, v.currentTime); return; }
  const last = seen.get(v);
  seen.set(v, v.currentTime);
  if (last == null) return;
  const dt = v.currentTime - last;
  if (dt > 0 && dt < 2.5) pending += dt * 1000 / (v.playbackRate || 1);
  if (pending >= 5000) { const p = pending; pending = 0; add(Math.round(p)); }
  const src = v.currentSrc || v.src || '';
  if (v.duration > 90 && v.currentTime / v.duration > 0.94) finished(src.split('?')[0], /\/MiSerie\//i.test(src));
}
function flush() { if (pending > 0) { const p = pending; pending = 0; add(Math.round(p)); } }
document.addEventListener('timeupdate', e => { if (e.target && e.target.tagName === 'VIDEO') tick(e.target); }, true);
document.addEventListener('ended', e => { if (e.target && e.target.tagName === 'VIDEO') { const src = e.target.currentSrc || ''; flush(); if (e.target.duration > 90) finished(src.split('?')[0], /\/MiSerie\//i.test(src)); } }, true);
document.addEventListener('pause', e => { if (e.target && e.target.tagName === 'VIDEO') flush(); }, true);
window.addEventListener('pagehide', flush);

/* ---------- sincronización con la cuenta (lista para conectar) ---------- */
export function cloudOut() {
  const s = load();
  const mine = { ts: Date.now() };
  for (const k of SUM) mine[k] = Math.round(Number(s[k]) || 0);
  return { dev: { [DEV]: mine }, days: s.days || [], maxDayMs: Math.round(Number(s.maxDayMs) || 0), un: s.un || {} };
}
export function mergeCloud(c) {
  if (!c || typeof c !== 'object') return;
  const s = load();
  const oth = {};
  for (const [id, d] of Object.entries(c.dev || {})) if (id !== DEV && d) for (const k of SUM) oth[k] = (oth[k] || 0) + (Number(d[k]) || 0);
  s.oth = oth;
  s.maxDayMs = Math.max(Number(s.maxDayMs) || 0, Number(c.maxDayMs) || 0);
  s.days = [...new Set([...(s.days || []), ...(c.days || []).map(Number)])].sort((a, b) => a - b).slice(-120);
  s.best = Math.max(Number(s.best) || 0, streak(s.days, dayNum()));
  s.un = s.un || {};
  for (const [k, t] of Object.entries(c.un || {})) if (!s.un[k] || (t && t < s.un[k])) s.un[k] = t;
  const n = check(s);
  store(s);
  n.forEach(showToast);
  schedule();
}

/* ---------- datos para mostrar ---------- */
const fmtH = h => h < 1 ? Math.round(h * 60) + ' min' : (h < 10 ? h.toFixed(1) : String(Math.round(h))) + ' h';
const fmtVal = (t, v) => (t === 'h' || t === 'd') ? fmtH(v) : (t === 'n' || t === 'e') ? Math.round(v) + ' min' : t === 's' ? Math.round(v) + ' días' : String(Math.round(v));
const esc = x => String(x).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

export function resumen() {
  flush();
  const s = load();
  const h = sum(s, 'ms') / 3600000;
  let lv = 0;
  LV_H.forEach((x, i) => { if (h >= x) lv = i; });
  const max = lv >= LV_H.length - 1;
  return {
    nivel: lv + 1, nombre: LV_N[lv], horas: h,
    pct: max ? 1 : (h - LV_H[lv]) / (LV_H[lv + 1] - LV_H[lv]),
    sig: max ? 'Nivel máximo' : `${fmtH(h)} de ${LV_H[lv + 1]} h para ${LV_N[lv + 1]}`,
    desbloqueados: Object.keys(s.un || {}).length
  };
}

export function render(box) {
  flush();
  const s = load(), r = resumen(), un = s.un || {};
  const racha = streak(s.days, dayNum());
  const cells = DEFS.map(d => {
    const ok = !!un[d[0]], v = value(s, d[4]), pct = Math.max(2, Math.min(100, v / d[5] * 100));
    const info = `${ok ? d[1] : '🔒'} ${d[2]} — ${d[3]}\n${ok ? 'Desbloqueada' : 'Progreso: ' + fmtVal(d[4], v) + ' de ' + fmtVal(d[4], d[5])}`;
    return `<button type="button" class="lgm${ok ? ' ok' : ''}" data-info="${esc(info)}"><i>${ok ? d[1] : '🔒'}</i><b>${esc(d[2])}</b>${ok ? '' : `<u><s style="width:${pct}%"></s></u>`}</button>`;
  }).join('');
  box.innerHTML = `<div class="wrap lg">
    <h1>🏆 Logros</h1>
    <div class="lg-head"><span class="lg-pill">Nivel ${r.nivel} · ${esc(r.nombre)}</span><div class="lg-bar"><s style="width:${Math.max(3, Math.round(r.pct * 100))}%"></s></div><small class="muted">${esc(r.sig)} · ${r.desbloqueados} de ${DEFS.length} logros</small></div>
    <div class="lg-stats">
      <div><b>${fmtH(r.horas)}</b><small>tiempo visto</small></div>
      <div><b>${sum(s, 'mv')}</b><small>películas</small></div>
      <div><b>${sum(s, 'ep')}</b><small>episodios</small></div>
      <div><b>${racha}</b><small>días de racha</small></div>
    </div>
    <div class="lg-grid">${cells}</div>
    <p class="lg-detail muted" id="lgd">Toca una medalla para ver cómo se gana.</p>
  </div>`;
  const d = box.querySelector('#lgd');
  box.querySelectorAll('.lgm').forEach(b => {
    const show = () => { d.textContent = b.dataset.info; };
    b.addEventListener('click', show); b.addEventListener('focus', show);
  });
}
