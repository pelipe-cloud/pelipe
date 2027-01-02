import { Cloud } from './auth.js';
import * as Lg from './logros.js';
import * as Pd from './pedidos.js';
import { saludPage } from './admin-salud.js';
import { vistasPage } from './admin-vistas.js';
import { cierre } from './cierre.js';
import { ic } from './iconos.js';
import * as Sala from './sala.js';
import { respaldoPage, respaldoAviso } from './admin-respaldo.js';

(() => {
  const C = window.CONFIG || {};
  const app = document.getElementById('app');
  const modal = document.getElementById('modal');
  const acct = document.getElementById('acct');

  /* ---------- utilidades ---------- */
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const httpsUrl = u => /^https:\/\//i.test(u || '') ? u : '';
  const norm = s => String(s || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  const gensOf = p => String(p.generos || '').split(',').map(s => s.trim()).filter(Boolean);
  const cap = s => s.charAt(0).toUpperCase() + s.slice(1);
  const hasTmdb = () => !!(C.TMDB_API_KEY && C.TMDB_API_KEY.trim());
  const ms = t => (t && typeof t.toMillis === 'function') ? t.toMillis() : Number(t) || 0;
  const fmtDur = m => { m = Number(m); if (!m) return ''; const h = Math.floor(m / 60), r = m % 60; return h ? `${h} h${r ? ' ' + r + ' min' : ''}` : `${r} min`; };
  const fmtT = s => { s = Math.floor(s); const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60; return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(x).padStart(2, '0'); };
  // Marcas de tiempo (intro / inicio de créditos): "1:30", "1:02:30" o segundos → segundos
  const parseT = x => { x = String(x == null ? '' : x).trim(); if (!x) return NaN; const a = x.split(':').map(Number); if (a.length > 3 || a.some(n => !isFinite(n) || n < 0)) return NaN; return a.reduce((t, n) => t * 60 + n, 0); };
  const parseIntro = x => { const m = String(x || '').split(/\s*[-–]\s*/); if (m.length !== 2) return null; const a = parseT(m[0]), b = parseT(m[1]); return isFinite(a) && isFinite(b) && b > a ? [a, b] : null; };
  const okIntro = v => Array.isArray(v) && v.length === 2 && isFinite(Number(v[0])) && isFinite(Number(v[1])) && Number(v[1]) > Number(v[0]) ? [Number(v[0]), Number(v[1])] : null;
  const okFin = v => { v = Number(v); return isFinite(v) && v > 0 ? v : null; };
  const fmtIntro = v => { v = okIntro(v); return v ? fmtT(v[0]) + '-' + fmtT(v[1]) : ''; };
  const G_SVG ='<svg width="18" height="18" viewBox="0 0 48 48" aria-hidden="true"><path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"/><path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"/><path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"/><path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"/></svg>';

  let toastT;
  function toast(msg) {
    let t = document.getElementById('toast');
    if (!t) { t = document.createElement('div'); t.id = 'toast'; document.body.appendChild(t); }
    t.textContent = msg;
    t.classList.add('show');
    clearTimeout(toastT);
    toastT = setTimeout(() => t.classList.remove('show'), 3800);
  }

  /* ---------- favoritas y listas del usuario ---------- */
  // Con sesión iniciada se guardan en la nube (Firestore); sin sesión, en el navegador.
  const LS_KEY = 'pelipe:v1';
  const LS_REC = 'pelipe:recientes';
  const LS_CAT = 'pelipe:catalogo';
  const LS_SUB = 'pelipe:subtitulo';
  const LS_RANK = 'pelipe:ranking3';
  const LS_BK = 'pelipe:copia';
  const lsGet = k => { try { return localStorage.getItem(k); } catch { return null; } };
  const lsSet = (k, v) => { try { localStorage.setItem(k, v); } catch { } };
  const blank = () => ({ favoritos: [], progreso: [], listas: [{ id: 'ver-despues', nombre: 'Ver más tarde', items: [] }] });
  const mini = p => ({ id: p.id, titulo: p.titulo || '', poster: p.poster || '', anio: p.anio || '', calidad: p.calidad || '', calidades: Array.isArray(p.calidades) ? p.calidades : [], generos: p.generos || '' });
  function normalize(d) {
    const b = blank();
    if (!d || typeof d !== 'object') return b;
    const ok = a => (Array.isArray(a) ? a : []).filter(m => m && m.titulo);
    const out = {
      favoritos: ok(d.favoritos),
      progreso: ok(d.progreso).filter(m => m.d > 0 || m.sig || m.del).map(m => m.ep ? { ...m, ep: { t: Number(m.ep.t) || 1, e: Number(m.ep.e) || 1 } } : m).slice(0, 20),
      listas: Array.isArray(d.listas) ? d.listas.map(l => ({ id: String(l.id), nombre: String(l.nombre || 'Lista'), items: ok(l.items) })) : []
    };
    if (!out.listas.some(l => l.id === 'ver-despues')) out.listas.unshift(b.listas[0]);
    return out;
  }
  const readLocal = () => { try { return normalize(JSON.parse(localStorage.getItem(LS_KEY))); } catch { return blank(); } };
  const writeLocal = d => { try { localStorage.setItem(LS_KEY, JSON.stringify(d)); } catch { } };
  const clearLocal = () => { try { localStorage.removeItem(LS_KEY); } catch { } };
  const isEmpty = d => !d.favoritos.length && !d.progreso.length && d.listas.every(l => !l.items.length) && d.listas.length <= 1;
  function merge(a, b) {
    const out = normalize(a);
    for (const m of b.favoritos) if (!out.favoritos.some(x => String(x.id) === String(m.id))) out.favoritos.push(m);
    for (const m of b.progreso) {
      const x = out.progreso.find(y => String(y.id) === String(m.id));
      if (!x) out.progreso.push(m);
      else if ((m.ts || 0) > (x.ts || 0)) Object.assign(x, m);
    }
    out.progreso = out.progreso.sort((p, q) => (q.ts || 0) - (p.ts || 0)).slice(0, 20);
    for (const l of b.listas) {
      const t = out.listas.find(x => x.id === l.id);
      if (!t) out.listas.push(l);
      else for (const m of l.items) if (!t.items.some(x => String(x.id) === String(m.id))) t.items.push(m);
    }
    return out;
  }
  const terminadas = () => { try { const a = JSON.parse(lsGet('pelipe:terminadas')); return Array.isArray(a) ? a.filter(x => x && x.id) : []; } catch { return []; } };
  const recents = {
    get() { try { return JSON.parse(localStorage.getItem(LS_REC)) || []; } catch { return []; } },
    push(p) { try { localStorage.setItem(LS_REC, JSON.stringify([p.id, ...this.get().filter(x => x !== p.id)].slice(0, 20))); } catch { } }
  };

  let user = null, data = readLocal(), cloudReady = true, saveTimer, warned = false;
  let leave = null, pager = null, lastWatched = null;

  // quiet = guardado automático (progreso de reproducción): sin avisos
  function persist(quiet) {
    if (user) {
      if (!cloudReady) { if (!quiet) toast('No hay conexión con tu cuenta; los cambios no se guardarán. Recarga la página.'); return; }
      clearTimeout(saveTimer);
      saveTimer = setTimeout(() => Cloud.save(user.uid, data).catch(() => toast('No se pudo guardar en la nube. Revisa tu conexión.')), 500);
    } else {
      writeLocal(data);
      if (!quiet && Cloud.enabled && !warned) { warned = true; toast('Guardado en este navegador. Inicia sesión para conservarlo en la nube.'); }
    }
  }
  const same = (a, b) => String(a) === String(b);
  const isFav = id => data.favoritos.some(m => same(m.id, id));
  function toggleFav(p) {
    data.favoritos = isFav(p.id) ? data.favoritos.filter(x => !same(x.id, p.id)) : [mini(p), ...data.favoritos];
    persist();
  }
  function toggleInList(lid, p) {
    const l = data.listas.find(x => x.id === lid);
    if (!l) return;
    l.items = l.items.some(x => same(x.id, p.id)) ? l.items.filter(x => !same(x.id, p.id)) : [mini(p), ...l.items];
    persist();
  }
  // Progreso de reproducción ("Continuar viendo"): solo para videos propios (.mp4/.webm/HLS), donde se puede medir
  const progOf = id => data.progreso.find(m => !m.del && same(m.id, id));
  // Idioma elegido en cada título: se recuerda en este navegador y viaja con «Continuar viendo» (campo `lg`, el mismo de la app)
  const idiomas = () => { try { return JSON.parse(lsGet('pelipe:idiomas')) || {}; } catch { return {}; } };
  const guardarIdioma = (id, s) => { const m = idiomas(); delete m[id]; const e = Object.entries(m).slice(-99); lsSet('pelipe:idiomas', JSON.stringify({ ...Object.fromEntries(e), [id]: { i: s.i || '', n: s.n || '', q: s.q || '' } })); };
  function srvElegido(id, srvs) {
    const m = idiomas()[id], pr = data.progreso.find(x => same(x.id, id)), i = m ? m.i : pr && pr.lg;
    if (i == null) return 0;
    const k = [x => m && x.i === i && (x.n || '') === m.n && x.q === m.q, x => m && x.i === i && x.q === m.q, x => (x.i || '') === i].map(f => srvs.findIndex(f)).find(x => x >= 0);
    return k == null ? 0 : k;
  }
  const lgDe = id => { const m = idiomas()[id], pr = data.progreso.find(x => same(x.id, id)), l = m ? m.i : pr && pr.lg; return l ? { lg: l } : {}; };
  // Visto en una sala («Ver juntos»): se anota el código para volver a ella desde «Continuar viendo» (etiqueta «EN SALA») mientras siga abierta
  const salaDe = id => { const s = Sala.estado(); return s && same(s.peli, id) ? { sala: { c: s.code, t: s.creada } } : {}; };
  const enSala = m => m && m.sala && /^\d{6}$/.test(m.sala.c) && Date.now() - (m.sala.t || 0) < 12 * 36e5 ? m.sala.c : '';
  function putProgress(p, t, d, ep) {
    const m = { ...mini(p), ...lgDe(p.id), ...salaDe(p.id), t: Math.floor(t), d: Math.floor(d), ts: Date.now() };
    if (ep) m.ep = { t: Number(ep.t) || 1, e: Number(ep.e) || 1 };
    data.progreso = [m, ...data.progreso.filter(x => !same(x.id, p.id))].slice(0, 20);
  }
  // Al quitar un título se deja una marca {del:1} para que la app/TV vinculada también lo quite (y no lo "reviva")
  const dropProgress = id => { const t = data.progreso.filter(x => x.del && !same(x.id, id)).slice(0, 9); data.progreso = [{ id: String(id), del: 1, ts: Date.now() }, ...t, ...data.progreso.filter(x => !x.del && !same(x.id, id))].slice(0, 20); };
  function createList(nombre) {
    const l = { id: 'l' + Date.now().toString(36), nombre: nombre.trim().slice(0, 40), items: [] };
    data.listas.push(l);
    persist();
    return l;
  }

  /* ---------- cuenta y roles ---------- */
  // Administrador: correos en config.js. Editores: los que el administrador agrega desde el panel.
  const isAdmin = () => !!(user && user.email && (C.ADMIN_EMAILS || []).some(e => String(e).toLowerCase() === user.email.toLowerCase()));
  let editor = false;
  const canPublish = () => isAdmin() || editor;

  function renderAcct() {
    document.getElementById('navadmin').hidden = !canPublish() || kidsOn();
    if (!Cloud.enabled) { acct.innerHTML = ''; return; }
    const pf = Lg.perfil();
    const nom = esc(pf.apodo || (user ? (user.displayName || user.email || '').split(/[\s@]/)[0] : ''));
    const foto = user && user.photoURL ? `<img class="avatar" src="${esc(user.photoURL)}" alt="" referrerpolicy="no-referrer">` : '';
    const av32 = pf.avatar ? Lg.avatarHtml(32) : (foto || `<span class="avemo" style="--px:32px">${ic('persona')}</span>`);
    acct.innerHTML = user
      ? `<button type="button" class="avbtn acctmore" title="Tu cuenta" aria-haspopup="menu" aria-expanded="false" aria-label="Menú de tu cuenta: perfil, logros, vincular App/TV y cerrar sesión">${av32}<span class="uname">${nom}</span><span class="car" aria-hidden="true">▾</span></button><div class="acctmenu" role="menu"><button type="button" class="mi mpers" role="menuitem"><span class="ic">${av32}</span><span class="mt"><b>${nom}</b>${pf.titulo ? `<small class="utitle">${esc(pf.titulo)}</small>` : ''}<small>Personalizar perfil</small></span></button><a class="mi" role="menuitem" href="#/logros"><span class="ic">${ic('trofeo')}</span><span class="mt">Logros</span></a><a class="mi" role="menuitem" href="#/ninos"><span class="ic">${ic('nino')}</span><span class="mt">Modo infantil</span></a><a class="mi" role="menuitem" href="#/vincular"><span class="ic">${ic('tv')}</span><span class="mt">Vincular App / TV</span></a><hr><button type="button" class="mi logout" role="menuitem"><span class="ic">${ic('salir')}</span><span class="mt">Cerrar sesión en Pelipe</span></button></div>`
      : `<span class="lgstack"><a class="btn ghost sm lgbtn" href="#/logros" title="Logros" aria-label="Logros">${ic('trofeo')}</a><a class="btn ghost sm lgbtn" href="#/ninos" title="Modo infantil" aria-label="Modo infantil">${ic('nino')}</a></span><span class="loginstack"><button class="gbtn login" type="button" aria-label="Iniciar sesión con Google">${G_SVG}<span>Iniciar sesión con Google</span></button><button class="btn ghost sm maillogin" type="button">${ic('correo')} Con correo</button></span>`;
    pintaCampana();
  }

  /* ---------- campana: solo aparece cuando algo que pediste ya está en el catálogo ---------- */
  async function pintaCampana() {
    const viejo = document.getElementById('campana');
    if (!Cloud.enabled || !Pd.hayPendientes()) { if (viejo) viejo.remove(); return; }
    let todo = [];
    try { todo = (await catalogRaw()).filter(visible); } catch { return; }
    const pend = Pd.pendientes(todo, countEps);
    const cur = document.getElementById('campana');
    if (!pend.length) { if (cur) cur.remove(); return; }
    const abierto = !!(cur && cur.classList.contains('open'));
    if (cur) cur.remove();
    const items = pend.map(({ x, p, ep }) => {
      const fl = ep ? epsOf(p).flatMap(t => t.episodios.map(e => ({ t: t.n, e: e.n }))) : [], nv = ep ? fl[Number(x.anio)] || fl[fl.length - 1] : null;
      const href = p.href ? esc(p.href) : '#/ver/' + encodeURIComponent(p.id) + (nv ? `?t=${nv.t}&e=${nv.e}` : '');
      return `<div class="campit"><a href="${href}" data-k="${esc(x.k)}" data-n="${ep || ''}">${httpsUrl(p.poster) ? `<img src="${esc(tmdbImg(p.poster, 92))}" alt="" loading="lazy">` : ''}<span>${nv ? 'Episodio nuevo' : 'Ya está'}: <b>${esc(p.titulo)}</b>${nv ? ` T${nv.t} · E${nv.e}` : p.anio ? ' (' + esc(p.anio) + ')' : ''}<small>Toca para verla</small></span></a><button type="button" class="campx" data-k="${esc(x.k)}" data-n="${ep || ''}" aria-label="Descartar este aviso">✕</button></div>`;
    }).join('');
    acct.insertAdjacentHTML('afterbegin', `<div class="campana${abierto ? ' open' : ''}" id="campana"><button type="button" class="btn ghost sm campbtn" aria-label="Avisos: ${pend.length} novedad(es) de lo que pediste" aria-expanded="${abierto}">${ic('campana')}<b class="campn">${pend.length}</b></button><div class="camppanel" role="region" aria-label="Lo que pediste ya está">${items}</div></div>`);
  }
  function note() {
    if (Cloud.enabled && !user) return `<div class="notice slim"><p>Inicia sesión con Google o con tu correo para guardar tus favoritas y listas en la nube y verlas desde cualquier dispositivo.</p><p class="entrar"><button class="gbtn login" type="button" aria-label="Iniciar sesión con Google">${G_SVG}<span>Iniciar sesión con Google</span></button> <button class="btn ghost sm maillogin" type="button">${ic('correo')} Con correo</button></p></div>`;
    if (!Cloud.enabled) return '<p class="muted">Tus favoritas y listas se guardan solo en este navegador.</p>';
    return '';
  }

  /* ---------- catálogo ---------- */
  const LICENCIAS = { propia: 'Obra propia', publico: 'Dominio público', cc: 'Creative Commons', permiso: 'Con permiso del titular' };
  const REPORTES = { no_carga: 'El video no carga', se_traba: 'Se corta, se traba o va lento', sin_audio: 'No se escucha / sin audio', audio_mal: 'Audio incorrecto o desfasado', subs_mal: 'Subtítulos mal, desfasados o no aparecen', imagen: 'Mala calidad de imagen', otro: 'Otro problema con la película' };
  const QORD = ['HD']; // una sola calidad: HD (las calidades antiguas —4K, 1080p, 720p…— pasan a HD)
  const nq = () => 'HD';
  const IDIOMAS = { lat: 'Latino (México)', es: 'Castellano (España)', en: 'English', ensub: 'English (sub. español)', fr: 'Francés (sub. español)', it: 'Italiano (sub. español)', de: 'Alemán (sub. español)', pl: 'Polaco (sub. español)', pt: 'Portugués (sub. español)', ja: 'Japonés (sub. español)', zh: 'Chino (sub. español)', th: 'Tailandés (sub. español)', ko: 'Coreano (sub. español)' };
  const qRank = q => { const i = QORD.indexOf(q); return i < 0 ? 9 : i; };
  // Toda película se muestra como HD (las antiguas con otra calidad guardada siguen funcionando)
  const qualsOf = () => ['HD'];
  // Servidores de video, con su idioma. Sin servidores guardados, se usa el enlace único de siempre.
  function serversOf(p) {
    const has = Array.isArray(p.servidores) && p.servidores.some(x => x && x.u);
    const raw = has ? p.servidores.filter(x => x && x.u) : p.url ? [{ q: nq(p.calidad), i: '', n: '', u: p.url }] : [];
    // Un MP4 con dos audios (#a=1...): si el navegador no puede cambiar de pista (Chrome/Firefox), esa opción no se ofrece en la web (en la app sí)
    const puedePista = typeof HTMLMediaElement !== 'undefined' && 'audioTracks' in HTMLMediaElement.prototype;
    const util = raw.filter(x => puedePista || !/#(?:.*&)?a=[1-9]/.test(String(x.u || '')) || /[#&]x=[\w.\-]+\.(?:m4a|aac|mp3)/.test(String(x.u || '')));
    return (util.length ? util : raw).map((x, k) => ({ q: nq(x.q), i: IDIOMAS[x.i] ? x.i : '', n: String(x.n || ''), u: x.u, k })).sort((a, b) => qRank(a.q) - qRank(b.q) || (a.i === 'lat' ? 0 : 1) - (b.i === 'lat' ? 0 : 1) || a.k - b.k); // a igual calidad, el latino siempre primero
  }
  // Banderas en SVG (los emojis de bandera no se ven en Windows)
  const FLAGS = (() => {
    const dots = []; for (let y = 0; y < 4; y++) for (let x = 0; x < 4; x++) dots.push(`<circle cx="${1.8 + x * 2.2}" cy="${1.5 + y * 1.8}" r=".45"/>`);
    const stripes = [0, 2.46, 4.92, 7.38, 9.85, 12.31, 14.77].map(y => `<rect y="${y}" width="24" height="1.23" fill="#b22234"/>`).join('');
    return {
      en: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="English"><rect width="24" height="16" fill="#fff"/>${stripes}<rect width="10.4" height="8.6" fill="#3c3b6e"/><g fill="#fff">${dots.join('')}</g></svg>`,
      fr: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Francia"><rect width="8" height="16" fill="#0055a4"/><rect x="8" width="8" height="16" fill="#fff"/><rect x="16" width="8" height="16" fill="#ef4135"/></svg>`,
      it: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Italia"><rect width="8" height="16" fill="#009246"/><rect x="8" width="8" height="16" fill="#fff"/><rect x="16" width="8" height="16" fill="#ce2b37"/></svg>`,
      de: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Alemania"><rect width="24" height="5.34" fill="#000"/><rect y="5.33" width="24" height="5.34" fill="#dd0000"/><rect y="10.66" width="24" height="5.34" fill="#ffce00"/></svg>`,
      pl: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Polonia"><rect width="24" height="8" fill="#fff"/><rect y="8" width="24" height="8" fill="#dc143c"/></svg>`,
      pt: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Portugal"><rect width="9.6" height="16" fill="#006600"/><rect x="9.6" width="14.4" height="16" fill="#ff0000"/><circle cx="9.6" cy="8" r="2.7" fill="#ffd700"/><circle cx="9.6" cy="8" r="1.5" fill="#fff"/></svg>`,
      ja: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Japón"><rect width="24" height="16" fill="#fff"/><circle cx="12" cy="8" r="4.8" fill="#bc002d"/></svg>`,
      zh: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="China"><rect width="24" height="16" fill="#de2910"/><polygon fill="#ffde00" points="4.40,1.70 4.96,3.43 6.78,3.43 5.31,4.50 5.87,6.22 4.40,5.16 2.93,6.22 3.49,4.50 2.02,3.43 3.84,3.43"/><polygon fill="#ffde00" points="9.03,1.06 8.90,1.67 9.43,1.98 8.82,2.04 8.69,2.65 8.44,2.08 7.82,2.15 8.28,1.73 8.03,1.17 8.57,1.48"/><polygon fill="#ffde00" points="10.94,3.38 10.52,3.83 10.83,4.37 10.27,4.12 9.85,4.58 9.92,3.96 9.35,3.71 9.96,3.58 10.02,2.97 10.33,3.50"/><polygon fill="#ffde00" points="11.04,6.15 10.49,6.44 10.60,7.05 10.15,6.62 9.61,6.91 9.88,6.36 9.44,5.93 10.05,6.01 10.32,5.46 10.43,6.07"/><polygon fill="#ffde00" points="9.44,8.35 8.83,8.43 8.72,9.04 8.45,8.49 7.84,8.57 8.28,8.14 8.01,7.59 8.55,7.88 9.00,7.45 8.89,8.06"/></svg>`,
      th: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Tailandia"><rect width="24" height="16" fill="#a51931"/><rect y="2.67" width="24" height="10.66" fill="#f4f5f8"/><rect y="5.33" width="24" height="5.34" fill="#2d2a4a"/></svg>`,
      ko: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Corea"><rect width="24" height="16" fill="#fff"/><path d="M8.8 8a3.2 3.2 0 0 1 6.4 0z" fill="#cd2e3a"/><path d="M15.2 8a3.2 3.2 0 0 1-6.4 0z" fill="#0047a0"/><circle cx="10.4" cy="8" r="1.6" fill="#cd2e3a"/><circle cx="13.6" cy="8" r="1.6" fill="#0047a0"/><g transform="translate(4.6 3.4) rotate(-58)" fill="#000"><rect x="-2" y="-1.45" width="4" height=".6"/><rect x="-2" y="-0.3" width="4" height=".6"/><rect x="-2" y="0.8499999999999999" width="4" height=".6"/></g><g transform="translate(19.4 3.4) rotate(58)" fill="#000"><rect x="-2" y="-1.45" width="1.7" height=".6"/><rect x=".3" y="-1.45" width="1.7" height=".6"/><rect x="-2" y="-0.3" width="4" height=".6"/><rect x="-2" y="0.8499999999999999" width="1.7" height=".6"/><rect x=".3" y="0.8499999999999999" width="1.7" height=".6"/></g><g transform="translate(4.6 12.6) rotate(58)" fill="#000"><rect x="-2" y="-1.45" width="4" height=".6"/><rect x="-2" y="-0.3" width="1.7" height=".6"/><rect x=".3" y="-0.3" width="1.7" height=".6"/><rect x="-2" y="0.8499999999999999" width="4" height=".6"/></g><g transform="translate(19.4 12.6) rotate(-58)" fill="#000"><rect x="-2" y="-1.45" width="1.7" height=".6"/><rect x=".3" y="-1.45" width="1.7" height=".6"/><rect x="-2" y="-0.3" width="1.7" height=".6"/><rect x=".3" y="-0.3" width="1.7" height=".6"/><rect x="-2" y="0.8499999999999999" width="1.7" height=".6"/><rect x=".3" y="0.8499999999999999" width="1.7" height=".6"/></g></svg>`,
      es: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="España"><rect width="24" height="16" fill="#aa151b"/><rect y="4" width="24" height="8" fill="#f1bf00"/></svg>`,
      lat: `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="México"><rect width="8" height="16" fill="#006847"/><rect x="8" width="8" height="16" fill="#fff"/><rect x="16" width="8" height="16" fill="#ce1126"/><circle cx="12" cy="8" r="2.1" fill="#9b7a3a" opacity=".85"/></svg>`
    };
  })();
  FLAGS.ensub = FLAGS.en;
  const flagOf = i => FLAGS[i] || '';
  // «Video plus+»: «Escenas eliminadas» (campo `escenas` de la película) y «Escenas extras» (campo `extras`): un enlace aparte. Se reproducen en el mismo reproductor, como otra opción
  // junto a los idiomas, y cada uno se maneja como un título aparte (id de la película + sufijo, igual que en la app): guarda su propio avance en «Continuar viendo» sin tocar el de la película
  const TIJERA = `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Escenas eliminadas"><rect width="24" height="16" fill="#14141f"/><rect x="1.2" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="1.2" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="4.4" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="4.4" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="7.6" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="7.6" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="10.8" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="10.8" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="14" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="14" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="17.2" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="17.2" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="20.6" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="20.6" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><g fill="none" stroke="#2ec4b6" stroke-width="1.25"><circle cx="5.4" cy="5.7" r="1.55"/><circle cx="5.4" cy="10.3" r="1.55"/></g><path d="M6.7 6.5L17.4 11.2M6.7 9.5L17.4 4.8" stroke="#2ec4b6" stroke-width="1.35" stroke-linecap="round"/><path d="M18.9 8h3.9" stroke="#f4f5f8" stroke-width="1" stroke-dasharray="1.3 1"/></svg>`;
  const EXTRA = `<svg class="flag" viewBox="0 0 24 16" role="img" aria-label="Escenas extras"><rect width="24" height="16" fill="#14141f"/><rect x="1.2" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="1.2" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="4.4" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="4.4" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="7.6" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="7.6" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="10.8" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="10.8" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="14" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="14" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="17.2" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="17.2" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="20.6" y="1.2" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="20.6" y="12.9" width="2" height="1.9" rx=".4" fill="#f4f5f8"/><rect x="1.8" y="4.5" width="11.6" height="7" rx="1" fill="#f4f5f8"/><path d="M6.2 6.200v3.600L9.600 8z" fill="#14141f"/><path d="M18.300 5.100v5.800M15.400 8h5.800" stroke="#2ec4b6" stroke-width="1.9" stroke-linecap="round"/></svg>`;
  const PLUS = [{ k: 'escenas', suf: '__esc', n: 'Escenas eliminadas', ico: TIJERA }, { k: 'extras', suf: '__ext', n: 'Escenas extras', ico: EXTRA }];
  const plusDe = (p, x) => p && !isSerie(p) && parseSource(p[x.k]) ? { ...p, id: p.id + x.suf, titulo: p.titulo + ' · ' + x.n, url: p[x.k], servidores: [], subtitulos: [], versiones: [], intro: null, finalDesde: 0, duracion: '' } : null;
  const plusId = id => PLUS.find(x => String(id).endsWith(x.suf)) || null;
  const qBadges = (p, cls = 'badge q') => qualsOf(p).map(q => `<span class="${cls}">${esc(q)}</span>`).join('');
  let cat = null, catT = 0, catS = '';
  // Modo infantil (2.90): solo en este navegador. Solo deja ver títulos aptos; para salir hace falta el PIN.
  const kidsOn = () => lsGet('pelipe:ninos') === '1';
  const aptoNinos = p => {
    if (!kidsOn()) return true;
    if (p && typeof p.ninos === 'boolean') return p.ninos;
    const cl = String((p && p.clasificacion) || '').trim().toUpperCase();
    if (cl) return ['G', 'PG', 'TV-Y', 'TV-Y7', 'TV-G', 'TV-PG'].includes(cl);
    let inf = false;
    for (const g of gensOf(p || {})) {
      const x = norm(g);
      if (/terror|crimen|suspens|thriller|belic|guerra|erotic/.test(x)) return false;
      if (/animaci|familia|infantil|kids/.test(x)) inf = true;
    }
    return inf;
  };
  const visible = p => (!p.publicarEn || p.publicarEn <= Date.now()) && aptoNinos(p); // programadas: ocultas hasta su hora
  // Las series se guardan junto a las películas (tipo:'serie'); aquí se separan: catalog() = solo películas, seriesCat() = solo series
  const isSerie = p => !!p && p.tipo === 'serie';
  // Reparto y dirección (`rep`, lo pone build.mjs): el equipo lee los datos en vivo, que no lo traen, así que se toma de catalogo.json
  let repM = null;
  async function conRep(list) {
    if (!canPublish()) return list;
    if (!repM) repM = new Map(((await staticCat()) || []).map(p => [p.id, { rep: p.rep, fic: p.fic, saga: p.saga }]));
    return list.map(p => p.rep || !repM.get(p.id) ? p : { ...p, ...repM.get(p.id) });
  }
  // Episodios por estrenar que build.mjs agrega solo a catalogo.json (`auto`): el equipo, que lee los datos en vivo, los toma de ahí
  let autoM = null;
  async function conAuto(list) {
    if (!canPublish()) return list;
    if (!autoM) autoM = new Map(((await staticCat()) || []).filter(isSerie).map(p => [p.id, (p.temporadas || []).flatMap((t, i) => (t.episodios || []).filter(e => e && e.auto).map(e => ({ t: Number(t.n) || i + 1, e })))]).filter(x => x[1].length));
    return list.map(p => {
      const l = p && autoM.get(p.id); if (!l) return p;
      const ts = (Array.isArray(p.temporadas) ? p.temporadas : []).map((t, i) => ({ ...t, n: Number(t.n) || i + 1, episodios: [...(t.episodios || [])] }));
      for (const { t, e } of l) { let T = ts.find(y => y.n === t); if (!T) ts.push(T = { n: t, episodios: [] }); if (!T.episodios.some((y, k) => (Number(y.n) || k + 1) === e.n)) T.episodios.push(e); }
      return { ...p, temporadas: ts };
    });
  }
  // Búsqueda sin resultado: se anota (anónima) para las estadísticas del administrador. Una vez por texto en cada visita.
  const buscNo = new Set();
  function anotarBusqueda(txt) {
    const q = String(txt || '').trim().replace(/\s+/g, ' ').slice(0, 60), k = norm(q);
    if (k.length < 3 || canPublish() || kidsOn() || !Cloud.enabled || buscNo.has(k) || buscNo.size > 14) return;
    buscNo.add(k);
    Cloud.ensureUid().then(() => Cloud.sendBusqueda({ busca: q, equipo: 'Web', t: Date.now() })).catch(() => { });
  }
  async function catalog(force) { return (await catalogRaw(force)).filter(visible).filter(p => !isSerie(p)); }
  async function seriesCat(force) { if (canPublish()) try { await conAuto([]); } catch { } return (await catalogRaw(force)).filter(visible).filter(isSerie); }
  // Temporadas y episodios de una serie, ordenados y sin vacíos
  const epsOf = p => (Array.isArray(p && p.temporadas) ? p.temporadas : [])
    .map((t, i) => ({ n: Number(t.n) || i + 1, episodios: (Array.isArray(t.episodios) ? t.episodios : []).map((e, j) => ({ n: Number(e.n) || j + 1, titulo: String(e.titulo || ''), sinopsis: String(e.sinopsis || ''), servidores: e.servidores, intro: e.intro, finalDesde: e.finalDesde, img: e.img, miniatura: e.miniatura })).filter(e => serversOf(e).length).sort((a, b) => a.n - b.n), intro: t.intro, finalDesde: t.finalDesde }))
    .filter(t => t.episodios.length).sort((a, b) => a.n - b.n);
  // Episodios anunciados desde el panel que aún no tienen video («1x11 | En espera…»): solo se muestran en la lista de su temporada
  const esperaOf = p => (Array.isArray(p && p.temporadas) ? p.temporadas : [])
    .flatMap((t, i) => (Array.isArray(t.episodios) ? t.episodios : []).filter(e => e && e.espera && !serversOf(e).length).map(e => ({ t: Number(t.n) || i + 1, n: Number(e.n), titulo: String(e.titulo || ''), estreno: /^\d{4}-\d{2}-\d{2}$/.test(e.estreno || '') ? e.estreno : '', auto: !!e.auto })));
  // Series en emisión: las que tienen episodios anunciados. Uno con fecha vencida hace más de 30 días ya no cuenta.
  const isoDia = (d = 0) => { const x = new Date(Date.now() + d * 864e5); return `${x.getFullYear()}-${String(x.getMonth() + 1).padStart(2, '0')}-${String(x.getDate()).padStart(2, '0')}`; };
  const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];
  const estrenoCorto = f => f && f >= isoDia() ? Number(f.slice(8)) + ' ' + MESES[Number(f.slice(5, 7)) - 1].slice(0, 3) : '';
  const estrenoTxt = f => !f ? '' : f < isoDia() ? 'Muy pronto' : f === isoDia() ? 'Se estrena hoy' : f === isoDia(1) ? 'Se estrena mañana' : `Se estrena el ${Number(f.slice(8))} de ${MESES[Number(f.slice(5, 7)) - 1]}${f.slice(0, 4) !== isoDia().slice(0, 4) ? ' de ' + f.slice(0, 4) : ''}`;
  const proxEp = p => esperaOf(p).filter(e => !e.estreno || e.estreno >= isoDia(-30)).sort((a, b) => a.t - b.t || a.n - b.n)[0] || null;
  // ¿Ese episodio ya tiene enlace? (p. ej. se subió antes de su fecha): entonces deja de contar como «por estrenar»
  const conEnlace = (p, t, n) => epsOf(p).some(y => y.n === t && y.episodios.some(e => e.n === n));
  // Etiqueta «EN EMISIÓN» en lugar de «SERIE»: mientras le queden episodios con fecha de hoy en adelante
  const enEmision = p => isSerie(p) && [...esperaOf(p), ...((autoM && autoM.get(p.id)) || []).filter(x => !conEnlace(p, x.t, x.e.n)).map(x => x.e)].some(e => e.estreno && e.estreno >= isoDia());
  // Fila de temporada: sale y se va sola según la fecha. Qué títulos entran lo calcula build.mjs (campo `temas` de catalogo.json).
  // Para verla fuera de fecha: ?especial=navidad, ?especial=halloween o ?especial=amor
  const TEMPORADA = (() => {
    const T = { navidad: 'Especial de Navidad', halloween: 'Especial de Halloween', amor: 'Amor y amistad' };
    const f = ((location.search + location.hash).match(/especial=([a-z]+)/) || [])[1];
    const d = new Date(), x = (d.getMonth() + 1) * 100 + d.getDate();
    const k = T[f] ? f : x >= 1120 ? 'navidad' : x >= 1001 && x <= 1102 ? 'halloween' : (x >= 901 && x <= 930) || (x >= 207 && x <= 214) ? 'amor' : '';
    return k ? { k, titulo: k === 'amor' && x < 300 ? 'San Valentín' : T[k] } : null;
  })();
  const countEps = p => epsOf(p).reduce((a, t) => a + t.episodios.length, 0);
  // El público lee catalogo.json (archivo estático que genera build.mjs): cero lecturas de Firestore por visita.
  // Si no existe o está vacío, se usa Firestore como respaldo. Quien puede publicar siempre ve los datos en vivo.
  async function staticCat() {
    try {
      const r = await fetch('catalogo.json');
      if (!r.ok) return null;
      const j = await r.json();
      return j && Array.isArray(j.peliculas) && j.peliculas.length ? j.peliculas : null;
    } catch { return null; }
  }
  async function catalogRaw(force) {
    const live = canPublish(); // equipo: nunca usar la copia estática
    const okSrc = s => !(live && s === 'json');
    if (!force && cat && Date.now() - catT < 60000 && okSrc(catS)) return cat;
    // Caché de 5 min en el navegador: abrir el sitio de nuevo no vuelve a pedir todo el catálogo
    if (!force) { try { const c = JSON.parse(lsGet(LS_CAT)); if (c && Array.isArray(c.l) && Date.now() - c.t < 300000 && okSrc(c.s)) { cat = c.l; catS = c.s || 'cloud'; catT = Date.now(); return cat; } } catch { } }
    let l = null, s = 'cloud';
    if (!force && !live) { l = await staticCat(); if (l) s = 'json'; }
    if (!l) l = await Cloud.listPeliculas();
    cat = l.sort((a, b) => (b.creado || 0) - (a.creado || 0));
    catS = s; catT = Date.now();
    lsSet(LS_CAT, JSON.stringify({ t: catT, s, l: cat }));
    return cat;
  }
  const fijadoDe = l => l.filter(p => p.fijado > 0).sort((a, b) => b.fijado - a.fijado)[0] || null; // solo puede haber uno: el último que se fijó
  const bust = () => { cat = null; try { localStorage.removeItem(LS_CAT); } catch { } };
  function genreMap(list) {
    const m = new Map();
    for (const p of list) for (const g of gensOf(p).slice(0, 1)) { // solo el primer género: cada película va en una sola categoría
      const k = norm(g);
      if (!m.has(k)) m.set(k, { name: cap(g), items: [] });
      m.get(k).items.push(p);
    }
    return m;
  }
  const needCloud = () => '<div class="notice"><h2>Falta activar la nube</h2><p>Las películas se guardan en Firebase. Configura <code>FIREBASE</code> en <code>config.js</code> (pasos en el README).</p></div>';
  const failCloud = e => { app.innerHTML = `<div class="notice"><h2>No se pudo cargar el catálogo</h2><p>${esc(e.code || e.message)}</p></div>`; };

  // Imágenes de TMDB al tamaño que se necesita (en el celular, más pequeñas = carga más rápida)
  const SMALL = !!(window.matchMedia && matchMedia('(max-width: 900px)').matches);
  const tmdbImg = (u, w) => /^https:\/\/image\.tmdb\.org\/t\/p\/w\d+\//.test(u || '') ? u.replace(/\/t\/p\/w\d+\//, `/t/p/w${w}/`) : u;
  const cardWide = p => {
    const img = httpsUrl(p.fondo) ? tmdbImg(p.fondo, SMALL ? 500 : 780) : (httpsUrl(p.poster) ? tmdbImg(p.poster, 500) : '');
    return `<a class="cwc" href="${p.href ? esc(p.href) : '#/ver/' + encodeURIComponent(p.id)}"><div class="cwi">${img ? `<img loading="lazy" src="${esc(img)}" alt="${esc(p.titulo)}">` : ''}<i class="pl" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M8.5 5.6v12.8a.8.8 0 0 0 1.2.7l10.2-6.4a.8.8 0 0 0 0-1.4L9.7 4.9a.8.8 0 0 0-1.2.7z"/></svg></i>${p.pct ? `<div class="prog"><i style="width:${Math.max(4, Math.min(100, Math.round(p.pct)))}%"></i></div>` : ''}${p.sala ? `<em class="cwsala">${ic('grupo')} EN SALA</em>` : ''}</div><b>${esc(p.titulo)}</b><span>${esc(p.lbl || '')}</span></a>`;
  };
  const cardLocal = p => `<a class="card" href="${p.href ? esc(p.href) : '#/ver/' + encodeURIComponent(p.id)}"><div class="poster">${httpsUrl(p.poster) ? `<img loading="lazy" src="${esc(tmdbImg(p.poster, SMALL ? 342 : 500))}" alt="${esc(p.titulo)}">` : ''}<i class="pl" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M8.5 5.6v12.8a.8.8 0 0 0 1.2.7l10.2-6.4a.8.8 0 0 0 0-1.4L9.7 4.9a.8.8 0 0 0-1.2.7z"/></svg></i>${gensOf(p)[0] ? `<div class="badge${isSerie(p) ? '' : ' az'}">${esc(cap(gensOf(p)[0]))}</div>` : ''}${isSerie(p) ? `<div class="qs"><span class="badge q${p.tag ? ' tx' : ''}${enEmision(p) ? ' emi' : ' ser'}">${p.tag ? esc(p.tag) : enEmision(p) ? 'EN EMISIÓN' : 'SERIE'}</span>${p.tag ? '' : qBadges(p) || '<span class="badge q">HD</span>'}</div>` : qualsOf(p).length ? `<div class="qs">${qBadges(p)}</div>` : ''}${p.pct ? `<div class="prog"><i style="width:${Math.max(4, Math.min(100, Math.round(p.pct)))}%"></i></div>` : ''}${p.rank ? `<div class="rank">${p.rank}</div>` : ''}</div><b>${esc(p.titulo)}</b><span>${esc(p.anio || '')}${p.votos ? ` · ${ic('corazonL')} ${p.votos}` : ''}</span></a>`;
  const rowLocal = (title, items, link, txt, fin) => items.length ? `<section class="row"><div class="row-h"><h2>${esc(title)}</h2>${link ? `<a href="${link}">${txt || 'Ver todo'} →</a>` : ''}</div><div class="scroller">${items.map(cardLocal).join('')}${fin || ''}</div></section>` : ''; // fin: botón al final de la tira
  // Botón «Avísame». x: { serie: id, n: episodios que ya hay } o { id: TMDB, titulo, anio, tipo }
  const avisTxt = on => ic('campana') + (on ? ' Te avisaremos' : ' Avísame');
  const avisPinta = b => { const on = Pd.sigue(b.dataset.serie ? 'ep:' + b.dataset.serie : 'tmdb:' + b.dataset.id); b.innerHTML = avisTxt(on); b.classList.toggle('on', on); b.setAttribute('aria-pressed', on); };
  const avisBtn = x => { const on = Pd.sigue(x.serie ? 'ep:' + x.serie : 'tmdb:' + x.id); return `<button type="button" class="btn ghost sm avis ${on ? 'on' : ''}" aria-pressed="${on}" ${x.serie ? `data-serie="${esc(x.serie)}" data-n="${x.n}"` : `data-id="${esc(x.id)}" data-titulo="${esc(x.titulo)}" data-anio="${esc(x.anio)}" data-tipo="${esc(x.tipo)}"`}>${avisTxt(on)}</button>`; };
  // Continuar viendo: cada póster lleva una ✕ para quitarlo de la lista
  const rowCont = (title, items) => items.length ? `<section class="row" id="rcont"><div class="row-h"><h2>${esc(title)}</h2></div><div class="scroller">${items.map(p => `<div class="cw cwide">${cardWide(p)}<button class="cx" type="button" data-cx="${esc(p.id)}" aria-label="Quitar de Continuar viendo" title="Quitar de Continuar viendo">✕</button></div>`).join('')}</div></section>` : '';
  const gridLocal = items => `<div class="grid">${items.map(cardLocal).join('')}</div>`;
  const gridRm = (items, attrs) => `<div class="grid">${items.map(p => `<div class="rm-wrap">${cardLocal(p)}<button class="rm" data-id="${esc(p.id)}" ${attrs}>Quitar</button></div>`).join('')}</div>`;
  // En el inicio, el primer banner ya viene escrito en el HTML (lo genera build.mjs): no se tapa con el esqueleto de carga
  const loading = () => { if (app.querySelector('[data-pre]') && /^#?\/?$/.test(location.hash)) return; app.innerHTML = '<div class="wrap"><div class="skel"></div></div>'; };
  const setNav = r => document.querySelectorAll('#nav a').forEach(a => a.classList.toggle('on', a.dataset.r === r));

  function openModal(html) {
    modal.querySelector('.modal-body').innerHTML = html;
    modal.hidden = false;
    wireVideo(modal);
  }
  function closeModal() {
    modal.hidden = true;
    modal.querySelector('.modal-body').innerHTML = '';
  }
  modal.addEventListener('click', e => { if (e.target === modal || e.target.closest('.modal-x')) cierraToque(); });
  document.addEventListener('keydown', e => { if (e.key === 'Escape') cierraToque(); });
  const cierraToque = () => { if (Sala.enApp && !Sala.activa()) return; closeModal(); }; // en la app, antes de entrar a la sala no hay nada detrás: se sale con la flecha

  /* ---------- reproductor ---------- */
  // Reconoce el enlace pegado y devuelve cómo reproducirlo. Solo https y proveedores conocidos.
  function parseSource(raw) {
    let u; try { u = new URL(String(raw).trim()); } catch { return null; }
    if (u.protocol !== 'https:') return null;
    const h = u.hostname.replace(/^www\./, '');
    const ytId = id => /^[\w-]{6,20}$/.test(id || '') ? { tipo: 'youtube', id } : null;
    if (h === 'youtu.be') return ytId(u.pathname.slice(1));
    if (h === 'youtube.com' || h === 'm.youtube.com') {
      if (u.pathname === '/watch') return ytId(u.searchParams.get('v'));
      const m = u.pathname.match(/^\/(embed|shorts|live)\/([\w-]+)/);
      if (m) return ytId(m[2]);
    }
    if (h === 'vimeo.com' || h === 'player.vimeo.com') {
      const m = u.pathname.match(/\/(?:video\/)?(\d+)(?:\/([a-z0-9]+))?/i);
      if (m) return { tipo: 'vimeo', id: m[1], hash: (m[2] || u.searchParams.get('h') || '').replace(/[^a-z0-9]/gi, '') };
    }
    if (h === 'archive.org') {
      const m = u.pathname.match(/^\/(?:details|embed)\/([^/?#]+)/);
      if (m) return { tipo: 'archive', id: m[1] };
    }
    // Otras plataformas de video con reproductor para incrustar (se convierte el enlace normal al de incrustación)
    const emb = src => ({ tipo: 'embed', src, host: new URL(src).hostname });
    let m;
    if (h === 'dailymotion.com' || h === 'dai.ly') {
      m = h === 'dai.ly' ? u.pathname.match(/^\/([a-z0-9]+)/i) : u.pathname.match(/^\/(?:embed\/)?video\/([a-z0-9]+)/i);
      if (m) return emb(`https://www.dailymotion.com/embed/video/${m[1]}`);
    }
    if (h === 'drive.google.com' && (m = u.pathname.match(/^\/file\/d\/([\w-]+)/))) return emb(`https://drive.google.com/file/d/${m[1]}/preview`);
    if (h === 'streamable.com' && (m = u.pathname.match(/^\/(?:e\/)?([a-z0-9]+)$/i))) return emb(`https://streamable.com/e/${m[1]}`);
    if (h === 'rumble.com' && (m = u.pathname.match(/^\/embed\/(v[a-z0-9]+)/i))) return emb(`https://rumble.com/embed/${m[1]}/`);
    if (h === 'odysee.com') {
      m = u.pathname.match(/^\/\$\/embed\/([\w%.-]+)\/([a-f0-9]+)/i);
      if (!m) { const k = (u.pathname.split('/').filter(Boolean).pop() || '').match(/^([\w%.-]+):([a-f0-9]+)$/i); if (k) m = [0, k[1], k[2]]; }
      if (m) return emb(`https://odysee.com/$/embed/${m[1]}/${m[2]}`);
    }
    if (h === 'iframe.mediadelivery.net' && (m = u.pathname.match(/^\/(?:embed|play)\/(\d+)\/([\w-]+)/))) return emb(`https://iframe.mediadelivery.net/embed/${m[1]}/${m[2]}`);
    if (h === 'iframe.videodelivery.net' && (m = u.pathname.match(/^\/([a-f0-9]{32})/i))) return emb(`https://iframe.videodelivery.net/${m[1]}`);
    if (/^[a-z0-9-]+\.cloudflarestream\.com$/.test(h) && (m = u.pathname.match(/^\/([a-f0-9]{32})\/(?:iframe|watch)/i))) return emb(`https://${h}/${m[1]}/iframe`);
    if (/\.m3u8$/i.test(u.pathname)) return { tipo: 'hls', url: u.href };
    if (/\.(mp4|webm|ogv|m4v)$/i.test(u.pathname)) return { tipo: 'file', url: u.href };
    // Sitios que tú autorizas expresamente en config.js (EMBED_HOSTS): se incrustan con permisos reducidos (sandbox)
    const extra = (C.EMBED_HOSTS || []).map(x => String(x).toLowerCase().replace(/^https?:\/\//, '').replace(/^www\./, '').replace(/[/?#].*$/, '')).filter(Boolean);
    if (extra.some(x => h === x || h.endsWith('.' + x))) return { tipo: 'embed', src: u.href, host: h, sandbox: true };
    return null;
  }
  // Imagen del reproductor en pausa: la imagen horizontal de fondo (cubre el reproductor); si no hay, el póster
  const coverOf = p => httpsUrl(p.fondo) ? tmdbImg(p.fondo, SMALL ? 780 : 1280) : p.poster;
  function playerHtml(s, poster) {
    if (!s) return '<p class="empty">El enlace de este video no es válido.</p>';
    const frame = (u, sb) => `<div class="player${/^https:\/\/drive\.google\.com\//.test(u) ? ' tall' : ''}"><iframe src="${esc(u)}" allow="autoplay; fullscreen; picture-in-picture; encrypted-media" allowfullscreen ${sb ? 'sandbox="allow-scripts allow-same-origin allow-presentation allow-forms"' : ''} referrerpolicy="strict-origin-when-cross-origin" title="Reproductor"></iframe></div>`;
    if (s.tipo === 'embed') return frame(s.src, s.sandbox);
    if (s.tipo === 'youtube') return frame(`https://www.youtube-nocookie.com/embed/${s.id}?rel=0`);
    if (s.tipo === 'vimeo') return frame(`https://player.vimeo.com/video/${s.id}${s.hash ? '?h=' + s.hash : ''}`);
    if (s.tipo === 'archive') return frame(`https://archive.org/embed/${encodeURIComponent(s.id)}`);
    const p = httpsUrl(poster) ? ` poster="${esc(poster)}"` : '';
    return `<div class="player"><video controls controlslist="nodownload" playsinline preload="metadata"${p} ${s.tipo === 'hls' ? `data-hls="${esc(s.url)}"` : `src="${esc(s.url)}"`}></video></div>`;
  }
  // Enlaces auxiliares (subtítulos): https o ruta relativa del propio sitio, p. ej. subs/es.srt
  const safeAsset = u => {
    u = String(u || '').trim();
    if (/^https:\/\//i.test(u)) return u;
    if (/^\w[\w\-./ %]*$/.test(u) && !u.includes('..') && !u.includes('//')) { try { return new URL(u, location.href).href; } catch { } }
    return '';
  };
  // Líneas "Nombre | enlace" del panel de publicar
  function parseLines(txt, valid) {
    const out = [];
    let bad = 0;
    for (const l of String(txt || '').split('\n').map(s => s.trim()).filter(Boolean)) {
      const i = l.indexOf('|');
      const n = i < 0 ? '' : l.slice(0, i).trim().slice(0, 40), u = i < 0 ? '' : l.slice(i + 1).trim();
      if (n && valid(u)) out.push({ n, u }); else bad++;
    }
    return { ok: out.slice(0, 8), bad };
  }
  const linesOf = arr => (Array.isArray(arr) ? arr : []).map(x => `${x.n} | ${x.u}`).join('\n');
  // .srt → WebVTT (el navegador solo entiende VTT)
  function srtToVtt(txt) {
    txt = txt.replace(/^﻿/, '').replace(/\r\n?/g, '\n').trim();
    if (/^WEBVTT/.test(txt)) return txt + '\n';
    txt = txt.replace(/(\d{1,2}:\d{2}:\d{2}),(\d{1,3})/g, (m, a, b) => (a.length < 8 ? '0' : '') + a + '.' + b.padEnd(3, '0')).replace(/\{\\an?\d\}/g, '');
    return 'WEBVTT\n\n' + txt + '\n';
  }
  async function fetchSub(u) {
    const r = await fetch(u, { cache: 'reload' }); // sin caché: una respuesta antigua sin permiso CORS no debe quedarse guardada
    if (!r.ok) throw new Error('HTTP ' + r.status);
    const buf = await r.arrayBuffer();
    let t = new TextDecoder('utf-8').decode(buf);
    if (t.includes('�')) t = new TextDecoder('windows-1252').decode(buf); // .srt antiguos suelen venir en Latin-1
    return srtToVtt(t);
  }
  let hlsP = null;
  const loadHls = () => hlsP || (hlsP = new Promise((res, rej) => {
    if (window.Hls) return res(window.Hls);
    const s = document.createElement('script');
    s.src = 'https://cdn.jsdelivr.net/npm/hls.js@1.5.17';
    s.onload = () => res(window.Hls);
    s.onerror = () => { hlsP = null; rej(new Error('hls')); };
    document.head.appendChild(s);
  }));
  async function mountSource(v, s, st) {
    if (st.hls) { st.hls.destroy(); st.hls = null; }
    if (s.tipo === 'file') { v.src = s.url; return; }
    if (v.canPlayType('application/vnd.apple.mpegurl')) { v.src = s.url; return; }
    const Hls = await loadHls();
    if (!Hls || !Hls.isSupported()) throw new Error('hls');
    const h = new Hls();
    st.hls = h;
    h.loadSource(s.url);
    h.attachMedia(v);
  }

  // Progreso: se guarda cada ~20 s, al pausar y al salir de la página; se borra al terminar la película
  function trackProgress(v, p, ep, next) {
    let lastFlush = 0;
    // Al terminar: película → se quita; episodio → "Continuar viendo" pasa al siguiente (si hay)
    const finish = () => {
      if (ep && next) data.progreso = [{ ...mini(p), ...lgDe(p.id), ...salaDe(p.id), t: 0, d: 1, sig: 1, ep: { t: next.t, e: next.e }, ts: Date.now() }, ...data.progreso.filter(x => !same(x.id, p.id))].slice(0, 20);
      else if (plusId(p.id)) dropProgress(p.id);
      else { dropProgress(p.id); lsSet('pelipe:terminadas', JSON.stringify([{ id: p.id, ts: Date.now() }, ...terminadas().filter(x => !same(x.id, p.id))].slice(0, 60))); } // para «Porque viste…»
    };
    const mem = () => {
      if (!v.isConnected) return false; // al salir de la ficha ya se guardó (`leave`); el video retirado aún avisa «pausa» y borraba la marca de la sala
      const d = v.duration, t = v.currentTime;
      if (!isFinite(d) || d < 120 || t < (salaDe(p.id).sala ? 3 : 15)) return false; // en una sala se guarda casi desde el principio
      if (d - t < 45) finish(); else putProgress(p, t, d, ep);
      return true;
    };
    const flush = () => {
      if (!mem()) return;
      persist(true); lastFlush = Date.now();
      try { if (window.PelipeSala) window.PelipeSala.progreso(String(p.id), Math.floor(v.currentTime), Math.floor(v.duration), ep ? Number(ep.t) : 0, ep ? Number(ep.e) : 0); } catch { } // sala abierta dentro de la app: pasa a su «Continuar viendo»
    };
    v.addEventListener('timeupdate', () => { if (!v.paused && Date.now() - lastFlush > 20000) flush(); });
    v.addEventListener('pause', flush);
    v.addEventListener('ended', () => { finish(); persist(true); });
    leave = flush;
  }

  // Video trabado: se congela el último cuadro, se vuelve a cargar por detrás y sigue en el mismo segundo, sin avisos.
  // A los 6 s si ya había video descargado (se colgó el navegador), a los 10 s si no llega nada y a los 40 s si va lento pero sigue bajando.
  // Al abrir o al adelantar se espera mientras lleguen datos: recargar ahí tira lo descargado y con internet lento no arrancaba nunca.
  function noTrabarse(v, vivo) {
    let pos = -1, desde = 0, veces = 0, ok = 0, fin = 0, finT = 0, abre = true, llega = Date.now();
    v.addEventListener('progress', () => { llega = Date.now(); });
    v.addEventListener('seeking', () => { abre = true; desde = Date.now(); });
    const congelar = () => {
      if (!v.videoWidth || !v.parentElement || v.parentElement.querySelector('.pfrio')) return;
      const c = document.createElement('canvas'), k = Math.min(1, 1280 / v.videoWidth);
      c.className = 'pfrio'; c.width = Math.round(v.videoWidth * k); c.height = Math.round(v.videoHeight * k);
      try { c.getContext('2d').drawImage(v, 0, 0, c.width, c.height); } catch { return; }
      v.after(c);
      const quitar = () => { c.remove(); v.removeEventListener('playing', quitar); };
      v.addEventListener('playing', quitar); setTimeout(quitar, 15000);
    };
    const recargar = () => {
      if (veces >= 5 || !vivo() || !v.isConnected) return;
      const t = v.currentTime || pos || 0, s = v.currentSrc || v.src;
      if (!s || s.startsWith('blob:')) return;
      veces++; desde = Date.now(); fin = 0;
      v._recarga = true;
      congelar();
      v.src = s; v.load();
      v.addEventListener('loadedmetadata', () => { try { if (t > 1) v.currentTime = t; } catch { } v.play().catch(() => { }); setTimeout(() => { v._recarga = false; }, 1500); }, { once: true });
      setTimeout(() => { v._recarga = false; }, 15000);
    };
    const hasta = t => { try { for (let i = 0; i < v.buffered.length; i++) if (v.buffered.start(i) <= t + 0.5 && v.buffered.end(i) >= t) return v.buffered.end(i); } catch { } return t; };
    const it = setInterval(() => {
      if (!vivo() || !v.isConnected) { clearInterval(it); return; }
      const t = v.currentTime, a = Date.now(), atras = document.hidden || v.paused || v.ended || v.seeking && v.readyState > 1, h = hasta(t);
      if (h !== fin) { fin = h; finT = a; }
      if (t !== pos && !atras && v.readyState > 2) abre = false;
      if (t !== pos || atras) { if (t !== pos && !v.paused && ++ok > 60) { veces = 0; ok = 0; } pos = t; desde = a; return; }
      const dt = a - desde, baja = a - Math.max(finT, llega) < 5000, hay = h - t;
      if (abre) { if ((hay > 8 && dt > 9000) || a - Math.max(llega, desde) > 12000 || dt > 90000) recargar(); return; }
      if (((hay > 8 || (hay > 4 && !baja)) && dt > 6000) || dt > (baja ? 40000 : 10000) + veces * 4000) recargar();
    }, 1000);
    v.addEventListener('error', () => { if (v.error && v.error.code === 2) setTimeout(recargar, 2500); }); // 2 = se cortó la conexión
  }

  // Portada cuadrada para la pantalla de bloqueo. Se arma por adelantado y se guarda como imagen ya lista: con el teléfono bloqueado Safari no alcanza a bajarla
  // y el recuadro salía vacío. Mientras llega (o si el título no tiene portada) va el logo de Pelipe a todo el cuadro, sin bordes.
  const ARTE = new Map();
  let logoArte = '';
  function arteLogo() {
    if (logoArte) return logoArte;
    try {
      const c = document.createElement('canvas'), g = c.getContext('2d'); c.width = c.height = 512;
      g.fillStyle = '#fff1e6'; g.fillRect(0, 0, 512, 512); // igual que el icono
      const k = 300 / 288; g.setTransform(k, 0, 0, k, 256 - 286 * k + 10, 256 - 256 * k);
      g.fillStyle = '#2ec4b6'; g.fill(new Path2D('M168 112H292A112 112 0 0 1 292 336H240V400H168ZM240 176V272H292A48 48 0 0 0 292 176Z'), 'evenodd');
      g.fillStyle = '#178a81'; g.fill(new Path2D('M404 224A112 112 0 0 1 292 336H240V272H292A48 48 0 0 0 340 224Z'));
      g.fillStyle = '#86e6dc'; g.fill(new Path2D('M240 112H292A112 112 0 0 1 404 224H340A48 48 0 0 0 292 176H240Z'));
      g.fillStyle = '#ff5a36'; g.fill(new Path2D('M269 197V251L313 224Z'));
      logoArte = c.toDataURL('image/png');
    } catch { logoArte = new URL('icon-512.png', location.href).href; }
    return logoArte;
  }
  function arteDe(p) {
    const k = String(p.id);
    if (ARTE.has(k)) return ARTE.get(k);
    const cargar = u => new Promise((ok, no) => {
      const i = new Image(); i.crossOrigin = 'anonymous';
      i.onload = () => {
        try {
          const c = document.createElement('canvas'), w = i.naturalWidth, h = i.naturalHeight, l = Math.min(w, h); c.width = c.height = 512;
          c.getContext('2d').drawImage(i, (w - l) / 2, (h - l) * (h > w ? 0.25 : 0.5), l, l, 0, 0, 512, 512); // del póster se toma la parte de arriba, donde van las caras
          ok(c.toDataURL('image/jpeg', 0.86));
        } catch (e) { no(e); }
      };
      i.onerror = no; i.src = u + (u.includes('?') ? '&' : '?') + 'arte=1'; // dirección aparte: la que ya usó la página puede estar guardada sin permiso para copiarla
    });
    const l = [[p.poster, 500], [p.fondo, 780]].filter(x => httpsUrl(x[0])).map(x => tmdbImg(x[0], x[1]));
    const r = l.reduce((a, u) => a.catch(() => cargar(u)), Promise.reject()).catch(() => '');
    if (ARTE.size > 6) ARTE.delete(ARTE.keys().next().value);
    ARTE.set(k, r); r.then(u => { if (!u) ARTE.delete(k); });
    return r;
  }

  // Pantalla de bloqueo / centro de control: título, portada y controles del video
  function mediaSesion(v, p, ep) {
    const ms = navigator.mediaSession;
    if (!ms || !p || !window.MediaMetadata) return;
    const e = ep && epsOf(p).filter(t => t.n === ep.t).flatMap(t => t.episodios).find(x => x.n === ep.e);
    let art = [{ src: arteLogo(), sizes: '512x512', type: 'image/png' }];
    arteDe(p).then(u => { if (!u) return; art = [{ src: u, sizes: '512x512', type: 'image/jpeg' }]; if (v._ms === poner) poner(); });
    const on = (k, f) => { try { ms.setActionHandler(k, f); } catch { } };
    const ir = t => { const d = isFinite(v.duration) ? v.duration : Infinity; v.currentTime = Math.max(0, Math.min(d - 0.2, t)); };
    const poner = () => {
      if (!v.isConnected) return;
      ms.metadata = new MediaMetadata({ title: p.titulo + (ep ? ` · T${ep.t} E${ep.e}` : ''), artist: (e && e.titulo) || (p.anio ? String(p.anio) : ''), album: 'Pelipe.online', artwork: art });
      v._ms = poner;
      on('play', () => { v.play().catch(() => { }); }); on('pause', () => v.pause());
      on('seekbackward', x => ir(v.currentTime - (x.seekOffset || 10))); on('seekforward', x => ir(v.currentTime + (x.seekOffset || 10)));
      on('seekto', x => ir(x.seekTime));
      pos();
    };
    const pos = () => { try { if (isFinite(v.duration) && v.duration > 0) ms.setPositionState({ duration: v.duration, playbackRate: v.playbackRate || 1, position: Math.min(v.currentTime, v.duration) }); } catch { } };
    v.addEventListener('play', poner);
    ['seeked', 'ratechange', 'durationchange'].forEach(x => v.addEventListener(x, () => { if (!v.paused) pos(); }));
  }

  // Conecta el <video>: HLS, retomar donde se quedó, subtítulos (.srt/.vtt), audio y progreso.
  // Chrome/Edge/Opera ponen un icono gris de «transmitir» encima del video al detectar una TV. Se apaga; «Ver en la TV» lo enciende solo mientras se usa.
  // En Safari no se toca: ahí apagaría AirPlay.
  const sinIconoTV = (v, no = true) => { if ('disableRemotePlayback' in v && !('webkitShowPlaybackTargetPicker' in v)) v.disableRemotePlayback = no; };
  async function wireVideo(root, p, opts = {}) {
    const v = root.querySelector('video');
    if (!v) return;
    if (!v.remote || v.remote.state === 'disconnected') sinIconoTV(v);
    const gen = v._gen = (v._gen || 0) + 1, vivo = () => v._gen === gen; // el mismo <video> puede servir para varios episodios
    const st = { hls: null };
    v._st = st; // para poder detener HLS al cambiar de servidor
    const fragOf = (() => { try { return new URLSearchParams(new URL(String((p && p.url) || '')).hash.slice(1)); } catch { return new URLSearchParams(); } })();
    let fragNow = fragOf; // #a/#s/#x del idioma activo (cambia sin recargar cuando dos idiomas comparten el mismo MP4)
    const main = p ? parseSource(p.url) : (v.dataset.hls ? { tipo: 'hls', url: v.dataset.hls } : null);
    const bar = root.querySelector('#pbar');
    const ui = { subs: [], audios: [], sub: -1, aud: 0 };


    const setSub = i => {
      ui.sub = i;
      ui.subs.forEach((s, k) => { s.track.mode = k === i ? 'showing' : 'disabled'; });
      lsSet(LS_SUB, i >= 0 ? ui.subs[i].n : 'off');
      const sel = bar && bar.querySelector('#selsub'); if (sel) sel.value = String(i);
    };
    async function switchTo(s) {
      if (!s) return;
      const t = v.currentTime, was = !v.paused;
      try { await mountSource(v, s, st); } catch { toast('No se pudo cambiar el audio.'); return; }
      v.addEventListener('loadedmetadata', () => { try { v.currentTime = t; } catch { } if (was) v.play().catch(() => { }); }, { once: true });
    }
    function renderBar() {
      if (!bar) return;
      const parts = [];
      const subSolo = ui.subs.length > 0 && ui.subs.every(x => x.frag); // subtítulos propios de las banderas (English · sub. español): sin selector aparte
      if (ui.subs.length && !subSolo) parts.push(`<label>Subtítulos <select id="selsub"><option value="-1">Desactivados</option>${ui.subs.map((s, i) => `<option value="${i}">${esc(s.n)}</option>`).join('')}</select></label>`);
      if (ui.audios.length > 1 && fragNow.get('a') === null) parts.push(`<label>Audio <select id="selaud">${ui.audios.map((a, i) => `<option value="${i}">${esc(a.n)}</option>`).join('')}</select></label>`);
      // Enviar a la TV: Chromecast (Chrome/Edge, Remote Playback API). Safari trae AirPlay propio. Solo para videos directos (.mp4/.webm), no HLS por MSE
      const castOk = !!v.remote && !v.webkitShowPlaybackTargetPicker && !(v.src || '').startsWith('blob:'); // Safari ya trae su icono de AirPlay en los controles
      if (castOk) parts.push('<button type="button" id="btncast" class="btn ghost" title="Ver en la TV">' + ic('tv') + ' Ver en la TV</button>');
      bar.hidden = !parts.length;
      bar.innerHTML = parts.join('');
      const bc = bar.querySelector('#btncast');
      if (bc) bc.onclick = () => {
        sinIconoTV(v, false);
        if (!v._tv) { v._tv = true; v.remote.addEventListener('disconnect', () => sinIconoTV(v)); }
        const pedir = otra => Promise.resolve().then(() => v.remote.prompt()).catch(e => {
          if (!otra && e && !['NotAllowedError', 'AbortError'].includes(e.name)) return new Promise(r => setTimeout(r, 900)).then(() => pedir(true)); // recién encendido: aún está buscando dispositivos
          if (v.remote.state === 'disconnected') sinIconoTV(v);
          if (e && e.name !== 'NotAllowedError' && e.name !== 'AbortError') toast('No se encontró ninguna TV o dispositivo cercano.');
        });
        pedir();
      };
      const ss = bar.querySelector('#selsub'), sa = bar.querySelector('#selaud');
      if (ss) { ss.value = String(ui.sub); ss.onchange = () => setSub(Number(ss.value)); }
      if (sa) { sa.value = String(ui.aud); sa.onchange = () => { ui.aud = Number(sa.value); ui.audios[ui.aud].apply(); }; }
    }

    // Audio: versiones que sube el administrador, o pistas incluidas en el propio video (HLS / navegador compatible)
    const vers = p && Array.isArray(p.versiones) ? p.versiones.map(x => ({ n: x.n, s: parseSource(x.u) })).filter(x => x.s && ['file', 'hls'].includes(x.s.tipo)) : [];
    if (vers.length) {
      ui.audios = [{ n: (p.audioNombre || '').trim() || 'Original', apply: () => switchTo(main) }, ...vers.map(x => ({ n: x.n, apply: () => switchTo(x.s) }))];
    }
    const nativeAudio = () => {
      if (vers.length) return;
      const at = v.audioTracks;
      if (!at || at.length < 2) return;
      if (fragNow.get('a') !== null && /^\d+$/.test(fragNow.get('a'))) { const w = Number(fragNow.get('a')); [...at].forEach((x, k) => { x.enabled = k === w; }); }
      ui.audios = [...at].map((t, i) => ({ n: t.label || t.language || 'Audio ' + (i + 1), apply: () => { [...at].forEach((x, k) => { x.enabled = k === i; }); } }));
      ui.aud = [...at].findIndex(t => t.enabled);
      renderBar();
    };
    v.addEventListener('loadedmetadata', nativeAudio);
    // Idiomas de UN solo MP4 (pelipe.ps1 «un archivo»): el enlace trae #a=pista, #s=subtítulos aparte y #x=audio original aparte.
    // Chrome/Firefox no cambian de pista dentro del MP4: el video queda mudo y suena el .m4a sincronizado (muted/volume pasan a ser virtuales para que los controles sigan igual).
    // Cambiar de bandera entre dos idiomas del mismo MP4 NO recarga el video (ver v._cambiar y playSrv).
    const okNom = (n, re) => !!n && re.test(n);
    const okAx = n => okNom(n, /^[\w.\-]+\.(m4a|aac|mp3)$/), okSubN = n => okNom(n, /^[\w.\-]+\.(vtt|srt)$/);
    const puedeAx = !('audioTracks' in HTMLMediaElement.prototype);
    const dmut = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'muted'), dvol = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'volume');
    let virt = false, um = false, uv = 1;
    const AX = () => v._ax || null;
    const virtualizar = () => {
      if (virt) return;
      um = v.muted; uv = v.volume; dmut.set.call(v, true);
      Object.defineProperty(v, 'muted', { configurable: true, get: () => um, set: x => { um = !!x; const a = AX(); if (a) a.muted = um; v.dispatchEvent(new Event('volumechange')); } });
      Object.defineProperty(v, 'volume', { configurable: true, get: () => uv, set: x => { uv = Math.max(0, Math.min(1, Number(x) || 0)); const a = AX(); if (a) a.volume = uv; v.dispatchEvent(new Event('volumechange')); } });
      virt = true;
    };
    const desvirtualizar = () => { if (!virt) return; delete v.muted; delete v.volume; dmut.set.call(v, um); dvol.set.call(v, uv); virt = false; };
    const axDrift = lim => { const a = AX(); if (a && isFinite(v.currentTime) && Math.abs(a.currentTime - v.currentTime) > lim) { try { a.currentTime = v.currentTime; } catch { } } };
    const axGo = () => { const a = AX(); if (!a) return; axDrift(0.2); a.playbackRate = v.playbackRate; if (!v.paused && !v.seeking && v.readyState > 2 && a.paused) a.play().catch(() => { }); };
    const axOff = keep => { const a = AX(); if (a) { try { a.pause(); a.removeAttribute('src'); a.load(); } catch { } } v._ax = null; v._axN = ''; if (!keep) desvirtualizar(); };
    const axOn = (nombre, base) => {
      if (AX() && v._axN === nombre) return;
      axOff(true);
      const a = new Audio(new URL(nombre, base).href);
      a.preload = 'auto';
      virtualizar();
      a.muted = um; a.volume = uv;
      v._ax = a; v._axN = nombre;
      a.addEventListener('canplay', axGo);
      try { a.currentTime = v.currentTime; } catch { }
      axGo();
    };
    v.addEventListener('play', axGo);
    v.addEventListener('playing', axGo);
    v.addEventListener('pause', () => { const a = AX(); if (a) a.pause(); });
    v.addEventListener('waiting', () => { const a = AX(); if (a) a.pause(); });
    v.addEventListener('seeking', () => { const a = AX(); if (a) { a.pause(); try { a.currentTime = v.currentTime; } catch { } } });
    v.addEventListener('seeked', axGo);
    v.addEventListener('ended', () => { const a = AX(); if (a) a.pause(); });
    v.addEventListener('ratechange', () => { const a = AX(); if (a) a.playbackRate = v.playbackRate; });
    v.addEventListener('timeupdate', () => { const a = AX(); if (!a) return; axDrift(0.35); if (!v.paused && a.paused && a.readyState > 2) axGo(); });
    {
      const guard = setInterval(() => { if (!v.isConnected) { clearInterval(guard); axOff(true); } }, 1000);
    }
    if (p && p.url && puedeAx && okAx(fragOf.get('x')) && /^[1-9]\d*$/.test(fragOf.get('a') || '')) { try { axOn(fragOf.get('x'), String(p.url).split('#')[0]); } catch { } }
    // Cambio de bandera sin recargar: mismo MP4, solo cambian audio y subtítulos
    v._cambiar = nuevo => {
      try {
        if (vers.length || v.error || v.readyState < 1) return false;
        const b0 = String(p.url).split('#')[0], b1 = String(nuevo).split('#')[0];
        if (b0 !== b1) return false;
        const f = new URLSearchParams(new URL(nuevo).hash.slice(1));
        fragNow = f;
        const a = f.get('a'), x = f.get('x'), sf = f.get('s');
        if (puedeAx && okAx(x) && /^[1-9]\d*$/.test(a || '')) axOn(x, b1); else axOff(false);
        const at = v.audioTracks;
        if (at && at.length > 1 && /^\d+$/.test(a || '')) [...at].forEach((t, k) => { t.enabled = k === Number(a); });
        if (okSubN(sf)) mostrarSubFrag(sf, b1);
        else { const i = ui.sub; if (i >= 0 && ui.subs[i] && ui.subs[i].frag) setSub(-1); }
        renderBar();
        return true;
      } catch { return false; }
    };
    renderBar();

    if (main && main.tipo === 'hls') {
      mountSource(v, main, st).then(() => {
        const h = st.hls;
        if (h && window.Hls && !vers.length) h.on(window.Hls.Events.AUDIO_TRACKS_UPDATED, () => {
          if (h.audioTracks.length < 2) return;
          ui.audios = h.audioTracks.map((t, i) => ({ n: t.name || t.lang || 'Audio ' + (i + 1), apply: () => { h.audioTrack = i; } }));
          ui.aud = Math.max(0, h.audioTrack);
          renderBar();
        });
      }).catch(() => toast('Tu navegador no puede reproducir este formato.'));
    }

    // Retomar donde se quedó
    // Al cambiar de calidad/servidor se sigue desde el mismo minuto (opts.startAt) en lugar del guardado
    if (opts.startAt > 0) {
      const go = () => { try { v.currentTime = opts.startAt; } catch { } if (opts.keepPlaying) v.play().catch(() => { }); };
      if (v.readyState >= 1) go(); else v.addEventListener('loadedmetadata', go, { once: true });
    }
    const saved0 = !(opts.startAt > 0) && p && opts.track !== false && progOf(p.id);
    const saved = saved0 && (!opts.ep || (saved0.ep && saved0.ep.t === opts.ep.t && saved0.ep.e === opts.ep.e)) ? saved0 : null;
    if (saved && saved.t > 15) {
      const go = () => {
        if (!isFinite(v.duration) || saved.t >= v.duration - 45) return;
        v.currentTime = saved.t;
        const r = root.querySelector('#resume');
        if (r) {
          r.hidden = false;
          r.innerHTML = `Retomando desde ${fmtT(saved.t)} · <button type="button" class="link">Empezar desde el principio</button>`;
          r.querySelector('button').onclick = () => { v.currentTime = 0; dropProgress(p.id); persist(true); r.hidden = true; };
        }
      };
      if (v.readyState >= 1) go(); else v.addEventListener('loadedmetadata', go, { once: true });
    }

    // Subtítulos opcionales: la persona decide si los activa (se recuerda su última elección)
    // Los de «un solo archivo» (#s=archivo.vtt en la misma carpeta) se activan con la bandera English (sub. español)
    const cargarSub = async (n, u, frag) => {
      const safe = safeAsset(u);
      if (!safe) return false;
      try {
        const vtt = await fetchSub(safe);
        const el = document.createElement('track');
        el.kind = 'subtitles';
        el.label = n;
        el.src = URL.createObjectURL(new Blob([vtt], { type: 'text/vtt' }));
        v.appendChild(el);
        el.track.mode = 'disabled';
        ui.subs.push({ n, track: el.track, frag: !!frag, u: safe });
        return true;
      } catch (e) { console.warn('Subtítulo no disponible:', e); return false; }
    };
    const mostrarSubFrag = (nombre, base) => {
      const url = new URL(nombre, base).href;
      const i = ui.subs.findIndex(x => x.frag && x.u === url);
      if (i >= 0) { setSub(i); renderBar(); return; }
      cargarSub('Español', url, true).then(ok => {
        if (!ok) return;
        renderBar();
        const j = ui.subs.findIndex(x => x.frag && x.u === url);
        if (j >= 0 && fragNow.get('s') === nombre) setSub(j);
      });
    };
    v.textTracks.addEventListener('change', () => {
      if (!vivo()) return;
      const i = ui.subs.findIndex(s => s.track.mode === 'showing');
      if (i !== ui.sub) { ui.sub = i; lsSet(LS_SUB, i >= 0 ? ui.subs[i].n : 'off'); const sel = bar && bar.querySelector('#selsub'); if (sel) sel.value = String(i); }
    });
    const subs0 = p && Array.isArray(p.subtitulos) ? p.subtitulos : [];
    const fs = fragOf.get('s');
    const fsOk = okSubN(fs) && !!p;
    if (subs0.length || fsOk) {
      Promise.all([...subs0.map(s => cargarSub(s.n, s.u, false)), fsOk ? cargarSub('Español', new URL(fs, String(p.url).split('#')[0]).href, true) : Promise.resolve(false)]).then(() => {
        renderBar();
        const pref = lsGet(LS_SUB), i = fsOk ? ui.subs.findIndex(s => s.frag) : ui.subs.findIndex(s => s.n === pref);
        if (i >= 0) setSub(i);
      });
    }
    renderBar();
    if (p && opts.track !== false) trackProgress(v, p, opts.ep, opts.next);
    mediaSesion(v, p, opts.ep);
    if (p && main && main.tipo === 'file') noTrabarse(v, vivo);
    if (opts.goNext) siguienteAuto(v, opts);
    if (opts.intro) saltarIntro(v, opts);
    if (autoplayNext) { autoplayNext = false; v.play().catch(() => { }); } // llegó aquí por "siguiente episodio" automático
  }
  // Siguiente episodio estilo Netflix: 40 s antes de terminar aparece la cuenta regresiva (miniatura + Reproducir ahora / Cancelar)
  let autoplayNext = false;
  function siguienteAuto(v, opts) {
    const pl = v.closest('.player');
    if (!pl || !opts.goNext) return;
    const AV0 = 40, AVC = 15; // sin marcas: 40 s antes del final. Con "créditos desde": cuenta de 15 s desde que empiezan los créditos
    let AV = AV0, fin = 0, marcado = false; // AV = duración de la cuenta, fin = segundo en que termina la cuenta
    let box = null, cancelado = false, ido = false;
    const quitar = () => { if (box) { box.remove(); box = null; } };
    const ir = () => { if (ido) return; if (window.__pelipeStop && window.__pelipeStop()) { ido = true; quitar(); return; } /* temporizador «al terminar el episodio» */ ido = true; quitar(); autoplayNext = true; if ('webkitEnterFullscreen' in v && !document.fullscreenEnabled) videoTocado = v; opts.goNext(); };
    const mostrar = () => {
      box = document.createElement('div');
      box.className = 'pnext';
      box.setAttribute('role', 'dialog');
      box.setAttribute('aria-label', 'Siguiente episodio');
      box.innerHTML = `<div class="pnext-r">${opts.nextThumb ? `<img src="${esc(opts.nextThumb)}" alt="">` : ''}<div class="pnext-t"><small>Siguiente episodio</small><b>${esc(opts.nextLabel || '')}</b><p>Empieza en <span class="pn-s">${AV}</span> s</p></div></div><div class="pnext-bar"><i></i></div><div class="pnext-b"><button type="button" class="btn sm" data-a="ya">${ic('play')} Reproducir ahora</button><button type="button" class="btn ghost sm" data-a="no">Cancelar</button></div>`;
      pl.appendChild(box);
      void box.offsetWidth; // fuerza el pintado inmediato
      box.addEventListener('click', e => {
        const b = e.target.closest('[data-a]');
        if (!b) return;
        if (b.dataset.a === 'ya') ir(); else { cancelado = true; quitar(); }
      });
      const ya = box.querySelector('[data-a="ya"]');
      if (!document.fullscreenElement) ya.focus({ preventScroll: true });
    };
    const gen = v._gen;
    const revisar = () => {
      if (v._gen !== gen) return;
      const d = v.duration, t = v.currentTime;
      if (!isFinite(d) || d < 90 || ido) return;
      // Con marca de créditos (y que quede tiempo): la cuenta empieza ahí y dura AVC s; si no, 40 s antes del final
      const cr = Number(opts.finalDesde);
      marcado = isFinite(cr) && cr > 30 && cr < d - 3;
      if (marcado) { fin = Math.min(d, cr + AVC); AV = fin - cr; } else { fin = d; AV = AV0; }
      const r = fin - t;
      if (r > AV + 1) { cancelado = false; quitar(); return; } // si vuelve atrás, se rearma
      if (cancelado) return;
      if (r <= 0.3) { if (marcado) ir(); return; } // sin marcas, al terminar avanza el evento 'ended'
      if (!box) mostrar();
      const n = Math.max(1, Math.ceil(r)), s = box.querySelector('.pn-s');
      if (s.textContent !== String(n)) s.textContent = n;
      box.querySelector('.pnext-bar i').style.width = Math.min(100, (1 - r / AV) * 100) + '%';
    };
    v.addEventListener('timeupdate', revisar);
    // refuerzo: en pantalla completa el navegador a veces no avisa/pinta sin mover el mouse; se revisa cada 0,5 s sin depender de eventos
    const tic = setInterval(() => { if (!document.contains(v) || v._gen !== gen) { clearInterval(tic); return; } if (!v.paused) revisar(); }, 500);
    v.addEventListener('ended', () => { if (cancelado) quitar(); else ir(); });
  }
  // "Saltar intro": aparece mientras el video está dentro de la franja marcada
  function saltarIntro(v, opts) {
    const pl = v.closest('.player');
    const [a, b] = opts.intro || [];
    if (!pl || !(b > a)) return;
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'pintro';
    btn.innerHTML = 'Saltar intro <span aria-hidden="true">›</span>';
    pl.appendChild(btn);
    btn.addEventListener('click', e => { e.preventDefault(); e.stopPropagation(); v.currentTime = b; v.play().catch(() => { }); btn.classList.remove('on'); });
    const rev = () => { const t = v.currentTime; btn.classList.toggle('on', t >= a - 0.2 && t < b - 1); };
    v.addEventListener('timeupdate', rev);
    v.addEventListener('seeked', rev);
    v.addEventListener('ended', () => btn.classList.remove('on'));
  }
  const openTrailer = url => { const s = parseSource(url); if (s) openModal(playerHtml(s)); };

  /* ---------- páginas ---------- */
  // Conteo de reacciones por película (total y últimos 7 días) para los rankings del inicio
  // Trabajo de segundo plano (conteos, presencia): se hace cuando la persona interactúa o pasan 20 s,
  // para no saturar la red mientras se pinta la portada
  const onActive = (() => {
    const q = []; let fired = false;
    const go = () => { if (fired) return; fired = true; q.splice(0).forEach(f => { try { f(); } catch { } }); };
    ['pointerdown', 'keydown', 'scroll', 'touchstart'].forEach(ev => addEventListener(ev, go, { once: true, passive: true }));
    setTimeout(go, 20000);
    return f => fired ? f() : q.push(f);
  })();
  let rkPending = null;
  const rankCached = () => { try { const c = JSON.parse(lsGet(LS_RANK)); return !!(c && c.tot && Date.now() - c.t < 1800000); } catch { return false; } };
  async function ranking(list) {
    try { const c = JSON.parse(lsGet(LS_RANK)); if (c && c.tot && Date.now() - c.t < 1800000) return c; } catch { }
    try {
      const since = Date.now() - 7 * 864e5, ids = list.slice(0, 200).map(p => p.id), tot = {}, sem = {};
      for (let i = 0; i < ids.length; i += 10) {
        await Promise.all(ids.slice(i, i + 10).map(async id => { [tot[id], sem[id]] = await Promise.all([Cloud.countAll(id), Cloud.countAll(id, since)]); }));
      }
      const r = { t: Date.now(), tot, sem };
      lsSet(LS_RANK, JSON.stringify(r));
      return r;
    } catch { return null; }
  }
  /* ---------- Solicita tu película: caja flotante bajo el banner. La petición llega por correo (FormSubmit) ---------- */
  const PEDIR_MAIL = 'pelipepubs@gmail.com';
  const pedirHtml = () => `<div class="pedir" id="pedir" data-nosnippet>
      <button type="button" class="pedir-btn" id="pd-abrir" aria-expanded="false" aria-controls="pd-caja">
        <svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="5" y="9" width="30" height="24" rx="3"/><path d="M5 15h30M12 9v6M20 9v6M28 9v6"/><circle cx="36" cy="34" r="9" fill="#14141c"/><path d="M36 29.5v9M31.5 34h9"/></svg>
        <span><b>¿No encuentras tu Película/Serie?</b><small>Solicítala y la buscamos</small></span>
      </button>
      ${resumenBanner()}
      <a class="apkbtn" href="/app/" target="_blank" rel="noopener" aria-label="Descargar la app de Pelipe para Android TV, Chromecast y celulares">
        <svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="8" width="30" height="20" rx="3"/><path d="M13 34h10M18 28v6"/><rect x="33" y="17" width="12" height="23" rx="3" fill="#14141c"/><path d="M37.5 36.5h3"/><path d="M14 14.5l8 3.5-8 3.5z" fill="currentColor" stroke="none"/></svg>
        <span><b>¡Ya somos APP!</b><small>Para Android TV · Chromecast · Celulares</small></span><span class="go">›</span>
      </a>
      <div class="pedir-box" id="pd-caja" hidden role="dialog" aria-label="Solicita tu película">
        <div id="pd-v1">
          <div class="pedir-top"><h3>Solicita tu película</h3><button type="button" class="pedir-x" id="pd-x" aria-label="Cerrar">✕</button></div>
          <p class="sub">Escribe el título y elige la correcta de la lista.</p>
          <div class="pedir-in"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/></svg><input id="pd-q" placeholder="Ej: Matrix, Coco, Gladiador…" autocomplete="off" maxlength="120" aria-label="Título de la película o serie"></div>
          <ul class="psug" id="pd-sug"></ul>
          <div class="pedir-mail"><label for="pd-mail">Tu correo (opcional, para avisarte cuando esté)</label><input id="pd-mail" type="email" placeholder="tucorreo@ejemplo.com" autocomplete="email" maxlength="120"><small class="pedir-nota" style="display:block;opacity:.7;margin-top:4px;font-size:.78rem">Si no dejas correo, te avisamos con una notificación en la web con la campana cuando esté.</small></div>
          <input type="text" id="pd-honey" tabindex="-1" autocomplete="off" aria-hidden="true" style="position:absolute;left:-9999px;width:1px;height:1px;opacity:0">
          <div class="pedir-send"><small>Máximo 5 solicitudes por día. Revisamos todas.</small><button type="button" class="pedir-go" id="pd-go" disabled>Enviar solicitud</button></div>
        </div>
        <div id="pd-v2" class="pedir-ok" hidden>
          <div class="chk">✓</div><h3>¡Solicitud enviada!</h3><p id="pd-okt"></p><button type="button" class="btn" id="pd-otra">Pedir otra</button>
        </div>
      </div>
    </div>`;

  function initPedir(all) {
    const $ = id => document.getElementById(id);
    const box = $('pd-caja');
    if (!box) return;
    const btn = $('pd-abrir'), q = $('pd-q'), ul = $('pd-sug'), go = $('pd-go'), mail = $('pd-mail');
    let sel = null, ult = [], timer = 0, seq = 0;
    const hoy = () => new Date().toISOString().slice(0, 10);
    const usados = () => { try { const o = JSON.parse(lsGet('pelipe:pedidos') || '{}'); return o.d === hoy() ? { d: o.d, n: o.n || 0, t: o.t || [] } : { d: hoy(), n: 0, t: [] }; } catch { return { d: hoy(), n: 0, t: [] }; } };
    const abrir = v => { box.hidden = !v; btn.setAttribute('aria-expanded', String(v)); if (v) setTimeout(() => q.focus(), 60); };
    btn.addEventListener('click', () => abrir(box.hidden));
    $('pd-x').addEventListener('click', () => { abrir(false); btn.focus(); });
    box.addEventListener('keydown', e => { if (e.key === 'Escape') { abrir(false); btn.focus(); } });
    const fuera = e => {
      if (!document.body.contains(box)) { document.removeEventListener('pointerdown', fuera); return; }
      if (!box.hidden && !$('pedir').contains(e.target)) abrir(false);
    };
    document.addEventListener('pointerdown', fuera);

    // ¿Ya está en el catálogo? Por id de TMDB o por título + año
    const enCat = r => {
      const t = norm(r.title || r.name), o = norm(r.original_title || r.original_name), y = (r.release_date || r.first_air_date || '').slice(0, 4);
      return all.find(p => (p.tmdb && String(p.tmdb) === String(r.id)) || ((norm(p.titulo) === t || norm(p.titulo) === o) && (!y || !p.anio || Math.abs(Number(p.anio) - Number(y)) <= 1)));
    };
    const pinta = () => {
      ul.innerHTML = ult.length ? ult.map((r, i) => {
        const nombre = r.title || r.name || '', y = (r.release_date || r.first_air_date || '').slice(0, 4), ya = enCat(r);
        const pst = r.poster_path ? `<img src="https://image.tmdb.org/t/p/w92${esc(r.poster_path)}" alt="" loading="lazy">` : `<div class="ppst" style="background:#2a2a38">${esc(nombre.slice(0, 2).toUpperCase())}</div>`;
        const lado = ya ? `<a class="pya" href="${esc(ya.href || '#/ver/' + encodeURIComponent(ya.id))}">Ya está en Pelipe · Ver</a>` : (sel && sel.id === r.id ? '<span class="sel-ok">✓</span>' : '');
        return `<li data-i="${i}" class="${ya ? 'ya' : ''}${sel && sel.id === r.id ? ' sel' : ''}">${pst}<div><div class="ptt">${esc(nombre)}</div><div class="pmt">${esc(y || 's. f.')} · ${r.media_type === 'tv' ? 'Serie' : 'Película'}</div></div>${lado}</li>`;
      }).join('') : '<li class="vacio">Sin resultados. Prueba con otro título.</li>';
    };
    const libre = v => { sel = v.length >= 2 ? { libre: true, title: v } : null; go.disabled = !sel; };
    q.addEventListener('input', () => {
      clearTimeout(timer);
      const v = q.value.trim();
      sel = null; go.disabled = true;
      if (!hasTmdb()) { libre(v); return; }
      if (v.length < 2) { ult = []; ul.innerHTML = ''; return; }
      timer = setTimeout(async () => {
        const mi = ++seq;
        try {
          const rs = ((await tmdb('/search/multi', { query: v, include_adult: 'false' })).results || []).filter(r => r.media_type === 'movie' || r.media_type === 'tv').slice(0, 8);
          if (mi !== seq) return;
          ult = rs; pinta();
        } catch {
          if (mi !== seq) return;
          ult = []; ul.innerHTML = '<li class="vacio">No se pudo buscar ahora. Escribe el título completo y envía igual.</li>';
          libre(v);
        }
      }, 350);
    });
    ul.addEventListener('click', e => {
      if (e.target.closest('a')) { abrir(false); return; }
      const li = e.target.closest('li[data-i]');
      if (!li || li.classList.contains('ya')) return;
      sel = ult[Number(li.dataset.i)] || null;
      go.disabled = !sel;
      pinta();
    });
    go.addEventListener('click', async () => {
      if (!sel || $('pd-honey').value) return;
      const u = usados();
      if (u.n >= 5) { toast('Ya enviaste 5 solicitudes hoy. Vuelve mañana.'); return; }
      const nombre = sel.libre ? sel.title : (sel.title || sel.name || ''), anio = sel.libre ? '' : (sel.release_date || sel.first_air_date || '').slice(0, 4);
      const clave = norm(nombre) + anio;
      if (u.t.includes(clave)) { toast('Ya pediste esta película hoy. ¡La revisaremos pronto!'); return; }
      const tipo = sel.libre ? 'Película o serie' : (sel.media_type === 'tv' ? 'Serie' : 'Película');
      const correo = mail.value.trim(), correoOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correo);
      const body = {
        _subject: 'Pelipe · Solicitud: ' + nombre + (anio ? ' (' + anio + ')' : ''), _template: 'table', _captcha: 'false', _honey: '',
        Título: nombre, Año: anio || '—', Tipo: tipo,
        'Enlace TMDB': sel.libre ? '(escrito a mano)' : 'https://www.themoviedb.org/' + (sel.media_type === 'tv' ? 'tv' : 'movie') + '/' + sel.id,
        'Correo para avisar': correoOk ? correo : '(no dejó correo)', Fecha: new Date().toLocaleString('es-CO')
      };
      if (correoOk) body.email = correo; // FormSubmit lo usa como "responder a"
      go.disabled = true; go.textContent = 'Enviando…';
      const porCorreo = async () => {
        const r = await fetch('https://formsubmit.co/ajax/' + PEDIR_MAIL, { method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json' }, body: JSON.stringify(body) });
        const j = await r.json().catch(() => ({}));
        if (!r.ok || String(j.success) === 'false') throw new Error(j.message || 'HTTP ' + r.status);
      };
      try {
        // Primero se guarda en Firebase (panel › Solicitudes). El correo es solo un aviso extra; si Firebase falla, queda como respaldo.
        let guardada = false;
        try {
          const d = { k: sel.libre ? 'txt-' + (norm(nombre).replace(/[^a-z0-9]+/g, '-').slice(0, 80) || 'x') : (sel.media_type === 'tv' ? 'tv-' : 'movie-') + sel.id, titulo: nombre.slice(0, 200), anio, tipo: sel.libre ? 'libre' : (sel.media_type === 'tv' ? 'tv' : 'movie'), tmdb: sel.libre ? '' : String(sel.id), correo: correoOk ? correo.slice(0, 120) : '', origen: 'Web' };
          await Promise.race([Cloud.ensureUid().then(uid => Cloud.sendSolicitud(uid, d)), new Promise((_, no) => setTimeout(() => no(new Error('Firebase no respondió')), 12000))]);
          guardada = true;
        } catch (e) { console.warn('Solicitud no guardada en Firebase, va solo por correo:', e && (e.code || e.message)); }
        if (guardada) porCorreo().catch(() => { }); else await porCorreo();
        u.n++; u.t.push(clave); lsSet('pelipe:pedidos', JSON.stringify(u));
        Pd.add({ id: sel.libre ? '' : sel.id, titulo: nombre, ot: sel.libre ? '' : (sel.original_title || sel.original_name || ''), anio, tipo: sel.libre ? 'libre' : sel.media_type });
        $('pd-okt').textContent = 'Recibimos tu solicitud de «' + nombre + (anio ? ' (' + anio + ')' : '') + '». La revisaremos pronto.';
        $('pd-v1').hidden = true; $('pd-v2').hidden = false;
      } catch (err) {
        const m = String((err && err.message) || '');
        console.warn('Solicitud no enviada:', m);
        toast(/activ/i.test(m) ? 'Falta activar el formulario: abre el correo de FormSubmit en pelipepubs@gmail.com y pulsa «Activate Form».' : 'No se pudo enviar la solicitud. Inténtalo de nuevo en un rato.');
      }
      go.textContent = 'Enviar solicitud'; go.disabled = !sel;
    });
    $('pd-otra').addEventListener('click', () => {
      sel = null; ult = []; q.value = ''; ul.innerHTML = ''; go.disabled = true;
      $('pd-v2').hidden = true; $('pd-v1').hidden = false; q.focus();
    });
  }

  /* ---------- «Porque viste…»: lo último que vio (al menos 10 min o un cuarto) y los títulos que más se le parecen ---------- */
  function porqueViste(todo) {
    const nada = { p: null, l: [] };
    const fin = terminadas(), m = [...data.progreso.filter(x => !x.del), ...fin.map(x => ({ ...x, fin: 1 }))].sort((a, b) => (b.ts || 0) - (a.ts || 0)).find(x => (x.fin || x.sig || x.t >= 600 || x.t / x.d > 0.25) && todo.some(p => same(p.id, x.id)));
    if (!m) return nada;
    const p = todo.find(x => same(x.id, m.id)), l = parecidos(p, todo);
    return l.length >= 4 ? { p, l } : nada;
  }
  // Los títulos que más se parecen a p entre `todo`, sin lo que ya vio
  function parecidos(p, todo) {
    const visto = new Set([...data.progreso, ...terminadas(), p].map(x => String(x.id)));
    const g = x => gensOf(x).map(norm), cu = new Map();
    todo.forEach(x => new Set(g(x)).forEach(k => cu.set(k, (cu.get(k) || 0) + 1)));
    const mios = g(p), peso = k => Math.log(1 + todo.length / (cu.get(k) || 1)) * (k === mios[0] ? 1.6 : 1); // un género raro dice más que «Acción»
    return todo.filter(x => !visto.has(String(x.id))).map(x => {
      const c = g(x).filter(k => mios.includes(k));
      const s = c.reduce((a, k) => a + peso(k), 0) + (x.saga && p.saga && x.saga.id === p.saga.id ? 6 : 0);
      return { x, s: s ? s + (isSerie(x) === isSerie(p) ? 0.6 : 0) + (Number(x.calificacion) || 0) / 12 - Math.min(1, Math.abs((Number(x.anio) || 0) - (Number(p.anio) || 0)) / 40) : 0 };
    }).filter(o => o.s > 0).sort((a, b) => b.s - a.s).slice(0, 12).map(o => o.x);
  }

  /* ---------- «Tu año en Pelipe»: del 15 de diciembre al 10 de enero ---------- */
  const enResumen = () => { const d = new Date(), x = (d.getMonth() + 1) * 100 + d.getDate(); return x >= 1215 || x <= 102 || /especial=resumen/.test(location.search + location.hash); };
  function resumenBanner() {
    if (kidsOn() || !enResumen()) return '';
    const a = Lg.anual();
    return a && a.horas >= 0.5 ? `<a class="resu" href="#/resumen"><span>${ic('trofeo')}</span><span><b>TU Pelipe ${a.y}</b><small>${esc(Lg.horasTxt(a.horas))} de pelis y series. Mira tu resumen</small></span><span class="go">›</span></a>` : '';
  }
  // Cono de confeti con la punta abajo a la izquierda (en cada esquina se gira para que apunte hacia adentro)
  const CONO = '<svg viewBox="0 0 24 24" fill="none" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M3 21L7.6 8.600l7.800 7.800z" fill="#ffd36b40" stroke="#ffd36b"/><path d="M6 13l5 5" stroke="#ffd36b" stroke-width="1.4"/><path d="M11.500 9.500c1.300-1.800-.8-3.500.7-5.800" stroke="#2ec4b6"/><path d="M14.500 12.500c1.800-1.300 3.500.8 5.800-.7" stroke="#ff5a36"/><path d="M14 10l4.300-4.300" stroke="#f2f2f7"/><g stroke="none"><circle cx="16.300" cy="3.300" r="1.100" fill="#ffd36b"/><circle cx="20.900" cy="8.200" r="1.100" fill="#2ec4b6"/><circle cx="20.900" cy="3" r=".9" fill="#ff5a36"/><circle cx="20" cy="16.500" r="1" fill="#c77dff"/></g></svg>';
  async function resumenPage() {
    setNav('');
    const a = Lg.anual();
    document.title = 'Tu año en Pelipe — Pelipe.online';
    if (!a || a.horas < 0.05) { app.innerHTML = '<div class="wrap"><h1>Tu año en Pelipe</h1><p class="empty">Todavía no hay suficiente para tu resumen. Ve algo y vuelve.</p></div>'; return; }
    if (!a.genero) { // sin tiempo por género todavía: el que más se repite en lo que vio y en sus favoritas
      let todo = []; try { todo = await catalogRaw(); } catch { }
      const c = {}; [...data.progreso, ...data.favoritos].forEach(x => { const p = todo.find(q => same(q.id, x.id)), g = p && gensOf(p)[0]; if (g) c[g] = (c[g] || 0) + 1; });
      a.genero = (Object.entries(c).sort((x, y) => y[1] - x[1])[0] || [''])[0];
    }
    const nom = Lg.perfil().apodo || (user ? (user.displayName || '').split(' ')[0] : ''), pl = (n, u, v) => n === 1 ? u : v;
    const L = [[a.mv, pl(a.mv, 'película terminada', 'películas terminadas')], [a.ep, pl(a.ep, 'episodio', 'episodios')], [a.dias, pl(a.dias, 'día viendo Pelipe', 'días viendo Pelipe')], [a.racha, pl(a.racha, 'día seguido, tu mejor racha', 'días seguidos, tu mejor racha')]].filter(x => x[0] > 0);
    const T = [a.genero && ['Tu género', cap(a.genero)], a.mes >= 0 && ['Tu mes', cap(MESES[a.mes])], a.maraton >= 1 && ['Tu maratón', Lg.horasTxt(a.maraton) + ' en un día'], ['Tu nivel', a.nivelNombre], a.medallas > 0 && ['Logros', a.medallas + ' ' + pl(a.medallas, 'desbloqueado', 'desbloqueados')]].filter(Boolean);
    app.innerHTML = `<div class="wrap"><section class="rsm">${['si', 'sd', 'ii', 'id'].map(k => `<i class="rsm-e ${k}" aria-hidden="true">${CONO}</i>`).join('')}<canvas class="rsm-c" aria-hidden="true"></canvas><p class="rsm-n">${nom ? esc(nom) + ', este' : 'Este'} fue tu ${a.y} en Pelipe</p><p class="rsm-h"><b>${esc(Lg.horasTxt(a.horas))}</b><span>frente a la pantalla</span></p>
      <div class="rsm-g">${L.map(([n, t]) => `<div><b>${n}</b><span>${t}</span></div>`).join('')}</div>
      <dl class="rsm-t">${T.map(([k, v]) => `<div><dt>${k}</dt><dd>${esc(v)}</dd></div>`).join('')}</dl></section>
      <div class="actions" style="justify-content:center"><button class="btn" id="rs-c" type="button">Compartir imagen</button><a class="btn ghost" href="#/logros">Ver mis logros</a></div></div>`;
    Lg.confeti(app.querySelector('.rsm-c')); // solo dentro de la tarjeta
    document.getElementById('rs-c').addEventListener('click', async e => {
      const b = e.currentTarget; b.disabled = true;
      try {
        try { await document.fonts.load('200px "Bebas Neue"'); } catch { }
        const c = document.createElement('canvas'); c.width = 1080; c.height = 1350;
        const x = c.getContext('2d'), F = (t, s, y, col, w, px = 540, al = 'center') => { x.font = `${w || 600} ${s}px ${w === 'B' ? '"Bebas Neue",Impact' : 'Inter,system-ui'},sans-serif`.replace(/^B /, '400 '); x.fillStyle = col; x.textAlign = al; x.fillText(t, px, y); };
        const gr = x.createLinearGradient(0, 0, 700, 1350); gr.addColorStop(0, '#2a1420'); gr.addColorStop(0.5, '#12121a'); gr.addColorStop(1, '#0c2624'); x.fillStyle = gr; x.fillRect(0, 0, 1080, 1350);
        F('PELIPE.ONLINE', 74, 130, '#ff5a36', 'B'); F(`${nom ? nom + ', este' : 'Este'} fue tu ${a.y}`, 46, 215, '#f2f2f7', 600);
        F(Lg.horasTxt(a.horas).toUpperCase(), 250, 465, '#ffffff', 'B'); F('frente a la pantalla', 38, 525, '#9a9ab0', 500);
        L.slice(0, 4).forEach(([n, t], i) => { const px = i % 2 ? 790 : 290, y = 690 + Math.floor(i / 2) * 170; F(String(n), 110, y, '#2ec4b6', 'B', px); F(t.split(',')[0], 32, y + 46, '#d6d6e2', 500, px); });
        T.slice(0, 4).forEach(([k, v], i) => { const y = 1050 + i * 62; F(k, 34, y, '#9a9ab0', 500, 150, 'left'); F(String(v), 34, y, '#ffffff', 700, 930, 'right'); });
        F('Películas y series libres', 28, 1312, '#9a9ab0', 500);
        const bl = await new Promise(ok => c.toBlob(ok, 'image/png')), f = new File([bl], `mi-${a.y}-en-pelipe.png`, { type: 'image/png' });
        if (navigator.canShare && navigator.canShare({ files: [f] }) && matchMedia('(pointer:coarse)').matches) await navigator.share({ files: [f], text: `Mi ${a.y} en Pelipe.online` });
        else { const l = document.createElement('a'); l.href = URL.createObjectURL(bl); l.download = f.name; l.click(); setTimeout(() => URL.revokeObjectURL(l.href), 5000); toast('Imagen descargada.'); }
      } catch (er) { if (!er || er.name !== 'AbortError') toast('No se pudo crear la imagen.'); }
      b.disabled = false;
    });
  }

  async function home() {
    setNav('inicio');
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    loading();
    let list;
    try { list = await catalog(); } catch (e) { return failCloud(e); }
    if (!list.length) {
      app.innerHTML = `<div class="notice"><h2>Todavía no hay películas</h2><p>Cuando se publique la primera, aparecerá aquí lista para reproducir.</p>${canPublish() ? '<p style="margin-top:12px"><a class="btn" href="#/admin">Publicar la primera</a></p>' : ''}</div>`;
      return;
    }
    let serAll = []; try { serAll = await seriesCat(); } catch { }
    const fijo = fijadoDe([...list, ...serAll]); // título fijado desde el panel: siempre va primero en el banner (solo ahí; las filas no cambian)
    const slides = [...(fijo ? [fijo] : []), ...[...list, ...serAll].filter(p => p !== fijo).sort((a, b) => (b.creado || 0) - (a.creado || 0))].slice(0, 10); // las publicadas más recientemente (películas y series)
    const byId = id => list.find(p => same(p.id, id));
    // Continuar viendo: solo aparece si la persona dejó algo a medias (videos propios, donde se puede medir)
    const recientes = [...list, ...serAll].sort((a, b) => (b.creado || 0) - (a.creado || 0)).slice(0, 12); // películas y series mezcladas, lo último subido primero
    const emision = (await conAuto(serAll)).map(s => ({ s, x: proxEp(s) })).filter(o => o.x)
      .sort((a, b) => (a.x.estreno || '9').localeCompare(b.x.estreno || '9') || (b.s.creado || 0) - (a.s.creado || 0)).slice(0, 20)
      .map(({ s, x }) => ({ ...s, generos: '', genero: '', tag: `T${x.t} · E${x.n}${estrenoCorto(x.estreno) ? ' · ' + estrenoCorto(x.estreno) : ''}` })) // la que estrena antes, primero; sin la etiqueta del género para que quepa la fecha
    const porque = porqueViste([...list, ...serAll]);
    let temporada = [];
    if (TEMPORADA) {
      let todo = [...list, ...serAll];
      if (canPublish()) { const m = new Map(((await staticCat()) || []).map(p => [p.id, p.temas])); todo = todo.map(p => ({ ...p, temas: m.get(p.id) })); } // el equipo lee los datos en vivo, que no traen `temas`
      const de = p => (p.temas && p.temas[TEMPORADA.k]) || null;
      temporada = todo.filter(de).sort((a, b) => de(b).p - de(a).p || (b.creado || 0) - (a.creado || 0)).slice(0, 40)
        .map(p => { const v = de(p); return v.e ? { ...p, generos: '', genero: '', tag: `T${v.t} · E${v.e}`, href: `#/ver/${encodeURIComponent(p.id)}?t=${v.t}&e=${v.e}` } : p; });
      if (temporada.length < 3) temporada = []; // con uno o dos títulos no vale la pena la fila
    }
    const cont = data.progreso.filter(m => !m.del).map(m => {
      const s = m.ep ? serAll.find(y => same(y.id, m.id)) : null, px = plusId(m.id), baseId = px ? String(m.id).slice(0, -px.suf.length) : '', esc0 = px ? plusDe(byId(baseId), px) : null;
      const x = s || (esc0 && { ...esc0, href: `#/ver/${encodeURIComponent(baseId)}?${px.k}=1` }) || byId(m.id);
      if (!x || !m.d) return null;
      const sc = enSala(m), en = sc ? { sala: 1, href: '#/sala/' + sc } : {};
      return s ? { ...s, pct: m.sig ? 0 : m.t / m.d * 100, href: `#/ver/${encodeURIComponent(s.id)}?t=${m.ep.t}&e=${m.ep.e}`, tag: `T${m.ep.t} · E${m.ep.e}${m.sig ? ' · siguiente' : ''}`, lbl: m.sig ? `Siguiente · T${m.ep.t} · E${m.ep.e}` : `T${m.ep.t} · E${m.ep.e} · ${fmtT(m.t)}`, ...en } : { ...x, pct: m.t / m.d * 100, lbl: `Minuto ${fmtT(m.t)}`, ...en };
    }).filter(Boolean);
    const shuffle = a => { const b = [...a]; for (let i = b.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [b[i], b[j]] = [b[j], b[i]]; } return b; };
    // LCP: el banner ya pintado por el HTML (#pre-slider) se conserva y se reutiliza en el carrusel real; si se creara un elemento nuevo con la misma imagen,
    // el navegador contaría como "más grande" el momento en que app.js termina de cargar y el LCP subiría varios segundos.
    const preBg = app.querySelector('#pre-slider .slide.on .hero-bg');
    const preUrl = preBg ? getComputedStyle(preBg).backgroundImage : '';
    app.innerHTML = `
      <section data-nosnippet class="hero slider" id="slider" aria-roledescription="carrusel" aria-label="Películas y series recientes">
        ${slides.map((f, i) => { const bg = httpsUrl(f.fondo) ? tmdbImg(f.fondo, SMALL ? 780 : 1280) : httpsUrl(f.poster); return `<article class="slide ${i === 0 ? 'on' : ''}" ${i ? 'inert' : ''}>
          ${bg ? `<div class="hero-bg ${httpsUrl(f.fondo) ? '' : 'blur'}" ${i === 0 ? `style="background-image:url('${esc(bg)}')"` : `data-bg="${esc(bg)}"`}></div>` : ''}
          <div class="hero-in">
            <span class="tag">${f === fijo ? 'Destacada' : i === (fijo ? 1 : 0) ? 'Lo más nuevo' : 'Recién publicada'}</span>
            <h1>${esc(f.titulo)}</h1>
            <div class="meta-line"><span>${esc(f.anio || '')}</span>${f.duracion ? `<span>${esc(fmtDur(f.duracion))}</span>` : ''}${isSerie(f) ? `<span>${epsOf(f).length} temporada${epsOf(f).length === 1 ? '' : 's'}</span>` : ''}${qBadges(f, 'chip q')}${gensOf(f)[0] ? `<span class="chip">${esc(cap(gensOf(f)[0]))}</span>` : ''}</div>
            <p>${esc(f.sinopsis || '')}</p>
            <div class="actions">
              <a class="btn" href="#/ver/${encodeURIComponent(f.id)}">${ic('play')} Ver ${isSerie(f) ? 'serie' : 'película'}</a>
              ${parseSource(f.trailer) ? `<button class="btn ghost htrailer" data-i="${i}">Ver tráiler</button>` : ''}
            </div>
          </div>
        </article>`; }).join('')}
        ${slides.length > 1 ? `<button class="arrow prev" aria-label="Anterior">‹</button><button class="arrow next" aria-label="Siguiente">›</button>
        <div class="dots">${slides.map((_, i) => `<button class="${i === 0 ? 'on' : ''}" aria-label="Película ${i + 1}"></button>`).join('')}</div>` : ''}
      </section>
      ${kidsOn() ? '' : pedirHtml()}
      <div class="wrap" data-nosnippet>
        ${rowCont('Continuar viendo', cont)}
        ${rowLocal('Subidas recientes', recientes)}
        ${rowLocal('Series en emisión', emision, '', '', `<a class="tira-fin" href="#/proximas?tipo=calendario&ver=pelipe">${ic('calendario')} Ver calendario</a>`)}
        ${TEMPORADA ? rowLocal(TEMPORADA.titulo, temporada) : ''}
        <div id="rk1"></div>
        <div id="rk2"></div>
        ${porque.l.length ? rowLocal(`Porque viste ${porque.p.titulo}`, porque.l) : rowLocal('Te recomendamos…', shuffle(list).slice(0, 10))}
      </div>`;
    if (preBg && preUrl && preUrl !== 'none') {
      const nb = app.querySelector('#slider .slide.on .hero-bg');
      if (nb && nb.style.backgroundImage && getComputedStyle(nb).backgroundImage === preUrl) {
        preBg.style.backgroundImage = nb.style.backgroundImage; // el <style> del HTML ya no existe: el fondo pasa a ir en línea
        preBg.className = nb.className;
        nb.replaceWith(preBg);
      }
    }
    if (!kidsOn()) initPedir([...list, ...serAll]);
    app.querySelectorAll('.cx').forEach(b => b.addEventListener('click', e => {
      e.preventDefault(); e.stopPropagation();
      dropProgress(b.dataset.cx); persist(true);
      const w = b.closest('.cw'); if (w) w.remove();
      const sec = document.getElementById('rcont'); if (sec && !sec.querySelector('.cw')) sec.remove();
      toast('Quitado de «Continuar viendo».');
    }));
    // Rankings por reacciones: se rellenan cuando llegan los conteos (en caché 30 min)
    // Se cuentan películas (100 más recientes) y series (50 más recientes) en la misma pasada
    const rankIn = [...list.slice(0, 120), ...serAll.slice(0, 60)];
    const fillRank = () => ranking(rankIn).then(rk => {
      const r1 = document.getElementById('rk1'), r2 = document.getElementById('rk2');
      if (!rk || !r1 || !r2) return;
      const n = (id, k) => (rk[k] && rk[k][id]) || 0;
      const top = (arr, extra) => arr.slice(0, 10).map((x, i) => ({ ...x, rank: i + 1, ...extra(x) }));
      const sem = top([...list, ...serAll].sort( // películas y series juntas; ordena por las reacciones de los últimos 7 días
        (a, b) => n(b.id, 'sem') - n(a.id, 'sem') || n(b.id, 'tot') - n(a.id, 'tot') || (b.creado || 0) - (a.creado || 0)), () => ({}));
      const votadas = top([...list, ...serAll].filter(x => n(x.id, 'tot') > 0).sort((a, b) => n(b.id, 'tot') - n(a.id, 'tot') || (b.creado || 0) - (a.creado || 0)), x => ({ votos: n(x.id, 'tot') }));
      r1.innerHTML = rowLocal('Top Pelipe', sem);
      r2.innerHTML = rowLocal('Las que más encantan', votadas);
    });
    rkPending = fillRank; // si la página se vuelve a dibujar antes de que se active, solo cuenta la última versión
    if (rankCached()) fillRank(); else onActive(() => { if (rkPending === fillRank) fillRank(); });
    // Carrusel: rota solo cada 8 s; se pausa al pasar el mouse o con la pestaña oculta
    const sl = document.getElementById('slider'), sd = [...sl.querySelectorAll('.slide')], dt = [...sl.querySelectorAll('.dots button')];
    let cur = 0, tm, hold = false;
    // Las imágenes grandes de las demás diapositivas se piden solo cuando están por mostrarse (la página carga más rápido)
    const load = k => { const d = sd[(k + sd.length) % sd.length].querySelector('[data-bg]'); if (d) { d.style.backgroundImage = `url('${d.dataset.bg}')`; d.removeAttribute('data-bg'); } };
    const show = i => {
      cur = (i + sd.length) % sd.length;
      load(cur - 1); load(cur); load(cur + 1);
      sd.forEach((x, k) => { x.classList.toggle('on', k === cur); x.inert = k !== cur; });
      dt.forEach((x, k) => x.classList.toggle('on', k === cur));
    };
    const auto = () => { clearInterval(tm); if (sd.length > 1) tm = setInterval(() => { if (!document.body.contains(sl)) clearInterval(tm); else if (!hold && document.visibilityState === 'visible') show(cur + 1); }, 8000); };
    // Con ratón se pausa al pasar el cursor; con el dedo se pausa solo mientras se toca (en el celular el "mouseenter" se queda pegado)
    const fine = window.matchMedia && matchMedia('(hover:hover) and (pointer:fine)').matches;
    if (fine) { sl.addEventListener('mouseenter', () => { hold = true; }); sl.addEventListener('mouseleave', () => { hold = false; }); }
    // Deslizar con el dedo: izquierda = siguiente, derecha = anterior
    let tx = 0, ty = 0, tt = 0;
    sl.addEventListener('touchstart', e => { const t = e.touches[0]; tx = t.clientX; ty = t.clientY; tt = Date.now(); hold = true; }, { passive: true });
    sl.addEventListener('touchend', e => {
      hold = false;
      const t = e.changedTouches[0], dx = t.clientX - tx, dy = t.clientY - ty;
      if (Math.abs(dx) > 40 && Math.abs(dx) > Math.abs(dy) * 1.4 && Date.now() - tt < 800) { show(cur + (dx < 0 ? 1 : -1)); }
      auto();
    }, { passive: true });
    sl.addEventListener('touchcancel', () => { hold = false; }, { passive: true });
    const prev = sl.querySelector('.prev'), next = sl.querySelector('.next');
    if (prev) prev.onclick = () => { show(cur - 1); auto(); };
    if (next) next.onclick = () => { show(cur + 1); auto(); };
    dt.forEach((x, k) => { x.onclick = () => { show(k); auto(); }; });
    sl.querySelectorAll('.htrailer').forEach(b => { b.onclick = () => openTrailer(slides[Number(b.dataset.i)].trailer); });
    auto();
    setTimeout(() => { if (document.body.contains(sl)) load(1); }, 2500); // la 2.ª se adelanta un poco para que el primer cambio sea suave
  }

  function parseQuery() {
    const q = location.hash.split('?')[1] || '';
    return Object.fromEntries(new URLSearchParams(q));
  }

  async function catalogPage(kind) {
    const SER = kind === 'series', base = SER ? '#/series' : '#/catalogo';
    setNav(SER ? 'series' : 'catalogo');
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    loading();
    let list;
    const p = parseQuery();
    const mixto = !SER && !!p.q; // buscando desde el buscador: películas y series juntas
    try { list = SER ? await seriesCat() : await catalog(); if (mixto) list = await conRep([...list, ...await seriesCat()]); } catch (e) { return failCloud(e); }
    const gm = [...genreMap(list).values()].sort((a, b) => a.name.localeCompare(b.name, 'es'));
    const years = [...new Set(list.map(x => String(x.anio || '')).filter(Boolean))].sort().reverse();
    const orden = p.orden || 'recientes';
    const items = list.filter(x =>
      (!p.q || (h => norm(p.q).split(/\s+/).filter(Boolean).every(w => h.includes(w)))(norm([x.titulo, x.sinopsis, x.generos, x.rep || ''].join(' ')))) &&
      (!p.genero || norm(gensOf(x)[0] || '') === norm(p.genero)) &&
      (!p.anio || String(x.anio) === p.anio) &&
      (!p.hasta || (Number(x.anio) > 0 && Number(x.anio) <= Number(p.hasta))));
    if (mixto && !items.length && !p.genero && !p.anio) anotarBusqueda(p.q);
    if (orden === 'az') items.sort((a, b) => a.titulo.localeCompare(b.titulo, 'es'));
    else if (orden === 'anio') items.sort((a, b) => (Number(b.anio) || 0) - (Number(a.anio) || 0));
    const titulo = p.q ? `Resultados para “${esc(p.q)}”` : p.genero ? esc(cap(p.genero)) : p.hasta ? `Clásicos (hasta ${esc(p.hasta)})` : SER ? 'Cajón de Series' : 'Catálogo Películas';
    app.innerHTML = `<div class="wrap">
      <h1 style="margin-bottom:16px">${titulo}</h1>
      <form class="filters" id="f">
        <input type="hidden" name="q" value="${esc(p.q || '')}">
        <input type="hidden" name="hasta" value="${esc(p.hasta || '')}">
        <select name="genero"><option value="">Género</option>${gm.map(g => `<option value="${esc(g.name)}" ${norm(p.genero) === norm(g.name) ? 'selected' : ''}>${esc(g.name)}</option>`).join('')}</select>
        <select name="anio"><option value="">Año</option>${years.map(y => `<option ${p.anio === y ? 'selected' : ''}>${esc(y)}</option>`).join('')}</select>
        <input type="hidden" name="orden" value="${esc(orden === 'recientes' ? '' : orden)}">
        <div class="sorts" role="group" aria-label="Ordenar por">${[['recientes', SER ? 'Agregadas recientemente' : 'Publicadas recientemente'], ['az', 'Título A–Z']].map(([v, t]) => `<button type="button" class="sort ${orden === v ? 'on' : ''}" data-o="${v}" aria-pressed="${orden === v}">${t}</button>`).join('')}</div>
      </form>
      <p class="muted">${mixto ? `${items.length} resultado${items.length === 1 ? '' : 's'} (películas y series)` : `${items.length} ${SER ? 'serie' : 'película'}${items.length === 1 ? '' : 's'}`}</p>
      ${items.length ? '<div class="grid" id="g"></div><div class="more" id="more"></div>' : `<p class="empty">${SER ? (p.q || p.genero || p.anio ? 'No hay series con esos criterios.' : 'Aún no hay series publicadas. Vuelve pronto.') : 'No hay películas con esos criterios.'}</p>`}</div>`;
    // Carga progresiva: 24 a la vez; el resto aparece al acercarte al final (o con el botón)
    if (items.length) {
      const PAGE = 24, g = document.getElementById('g'), more = document.getElementById('more');
      let n = 0, io = null;
      const next = () => {
        const chunk = items.slice(n, n + PAGE);
        n += chunk.length;
        g.insertAdjacentHTML('beforeend', chunk.map(cardLocal).join(''));
        const left = items.length - n;
        if (left > 0) { more.innerHTML = `<button class="btn ghost" type="button">Cargar más (${left})</button>`; more.firstChild.onclick = next; }
        else { more.innerHTML = ''; if (io) io.disconnect(); }
      };
      next();
      if (items.length > PAGE && 'IntersectionObserver' in window) {
        io = pager = new IntersectionObserver(es => { if (es[0].isIntersecting) { next(); if (n < items.length) { io.unobserve(more); io.observe(more); } } }, { rootMargin: '700px' });
        io.observe(more);
      }
    }
    const sorts = app.querySelector('.sorts');
    if (sorts) sorts.addEventListener('click', e => {
      const bt = e.target.closest('.sort'); if (!bt) return;
      const f = document.getElementById('f'); f.elements.orden.value = bt.dataset.o === 'recientes' ? '' : bt.dataset.o;
      f.dispatchEvent(new Event('change', { bubbles: true }));
    });
    document.getElementById('f').addEventListener('change', e => {
      const n = new URLSearchParams();
      for (const [k, v] of new FormData(e.currentTarget)) if (v) n.set(k, v);
      location.hash = base + '?' + n.toString();
    });
  }

  /* ---------- próximas: estrenos populares que se acercan (datos de TMDB, los genera build.mjs) ---------- */
  // Calendario: por día, los episodios que faltan de las series en emisión y los estrenos de «Próximas»
  async function calendario(J) {
    let ser = []; try { ser = await conAuto(await seriesCat()); } catch { }
    const hoy = isoDia(), solo = parseQuery().ver === 'pelipe', it = [];
    for (const s of ser) for (const e of esperaOf(s)) if (e.estreno && e.estreno >= hoy) it.push({ f: e.estreno, a: 0, href: '#/ver/' + encodeURIComponent(s.id), poster: tmdbImg(s.poster, 92), t: s.titulo, d: `T${e.t} · E${e.n}${e.titulo && !/^en espera/i.test(e.titulo) ? ' · ' + e.titulo : ''}`, tag: 'En Pelipe', av: avisBtn({ serie: s.id, n: countEps(s) }) });
    if (!solo) for (const [l, tipo, d] of [[J.peliculas, 'movie', 'Película'], [J.series, 'tv', 'Serie nueva']]) for (const x of Array.isArray(l) ? l : []) if (x && x.titulo && /^\d{4}-\d{2}-\d{2}$/.test(x.fecha || '') && x.fecha >= hoy) it.push({ f: x.fecha, a: 1, poster: tmdbImg(x.poster, 92), t: x.titulo, d: d + (x.generos ? ' · ' + String(x.generos).split(',')[0] : ''), av: avisBtn({ id: x.id, titulo: x.titulo, anio: x.fecha.slice(0, 4), tipo }) });
    it.sort((x, y) => x.f.localeCompare(y.f) || x.a - y.a);
    const dias = new Map(); it.forEach(x => dias.set(x.f, [...(dias.get(x.f) || []), x]));
    const dia = f => { const d = new Date(f + 'T12:00:00'), t = cap(d.toLocaleDateString('es', { weekday: 'long', day: 'numeric', month: 'long', ...(f.slice(0, 4) !== hoy.slice(0, 4) ? { year: 'numeric' } : {}) })); return f === hoy ? 'Hoy · ' + t : f === isoDia(1) ? 'Mañana · ' + t : t; };
    const pill = (t, h, on) => `<a class="sort ${on ? 'on' : ''}" href="${h}" aria-current="${on}">${t}</a>`;
    app.innerHTML = `<div class="wrap"><h1 style="margin-bottom:6px">Calendario de estrenos</h1>
      <p class="muted" style="max-width:70ch;margin-bottom:16px">Los que dicen «En Pelipe» son episodios de series que ya puedes ver aquí. Los demás son estrenos de cine y plataformas; con «Avísame» te enteras si llegan a Pelipe.</p>
      <div class="filters prox-f"><div class="sorts" role="group" aria-label="Tipo">${pill('Películas', '#/proximas', false)}${pill('Series', '#/proximas?tipo=series', false)}${pill(ic('calendario') + ' Calendario', '#/proximas?tipo=calendario', true)}</div>
        <span class="prox-sep" aria-hidden="true"></span><div class="sorts" role="group" aria-label="Mostrar">${pill('Todo', '#/proximas?tipo=calendario', !solo)}${pill('Solo en Pelipe', '#/proximas?tipo=calendario&ver=pelipe', solo)}</div></div>
      ${dias.size ? [...dias].map(([f, l]) => `<section class="cal"><h2>${esc(dia(f))}</h2>${l.map(x => `<div class="cal-i">${httpsUrl(x.poster) ? `<img src="${esc(x.poster)}" alt="" loading="lazy">` : '<i></i>'}<div>${x.href ? `<a href="${x.href}"><b>${esc(x.t)}</b></a>` : `<b>${esc(x.t)}</b>`}<small>${esc(x.d)}</small>${x.tag ? `<em>${x.tag}</em>` : ''}</div>${x.av}</div>`).join('')}</section>`).join('') : `<p class="empty">${solo ? 'No hay episodios con fecha por ahora.' : 'Aún no hay estrenos cargados. Vuelve pronto.'}</p>`}
      <p class="muted" style="font-size:.8rem;margin-top:26px">Fechas de TMDB; pueden cambiar.</p></div>`;
  }
  async function proximas() {
    setNav('proximas');
    loading();
    let J = {};
    try { const r = await fetch('proximos.json'); if (r.ok) J = await r.json() || {}; } catch { }
    const q = parseQuery();
    if (q.tipo === 'calendario') return calendario(J);
    const SER = q.tipo === 'series', ORD = q.orden === 'fecha' ? 'fecha' : 'pop';
    const hoy = new Date(); hoy.setHours(0, 0, 0, 0);
    const day = x => new Date(x.fecha + 'T12:00:00');
    const clean = a => (Array.isArray(a) ? a : []).filter(x => x && x.titulo && /^\d{4}-\d{2}-\d{2}$/.test(x.fecha || '') && day(x) >= hoy); // el archivo puede tener unas horas de retraso
    const lists = { pelis: clean(J.peliculas), series: clean(J.series) };
    const l = SER ? lists.series : lists.pelis;
    const falta = x => Math.round((day(x) - hoy) / 864e5);
    const when = x => { const n = falta(x); return n <= 0 ? 'Estreno hoy' : n === 1 ? 'Estreno mañana' : `Faltan ${n} días`; };
    const fdate = (x, long) => day(x).toLocaleDateString('es', { day: 'numeric', month: long ? 'long' : 'short', ...(day(x).getFullYear() !== hoy.getFullYear() ? { year: 'numeric' } : {}) });
    const card = (x, i) => `<a class="card" href="#/proximas" data-i="${i}"><div class="poster">${httpsUrl(x.poster) ? `<img loading="lazy" src="${esc(x.poster)}" alt="${esc(x.titulo)}">` : ''}<div class="badge">${esc(fdate(x))}</div></div><b>${esc(x.titulo)}</b><span>${esc(when(x))}</span></a>`;
    const go = (t, o) => '#/proximas' + (t === 'series' || o === 'fecha' ? '?' + [t === 'series' ? 'tipo=series' : '', o === 'fecha' ? 'orden=fecha' : ''].filter(Boolean).join('&') : '');
    const pill = (txt, href, on) => `<a class="sort ${on ? 'on' : ''}" href="${href}" aria-current="${on ? 'true' : 'false'}">${txt}</a>`;
    app.innerHTML = `<div class="wrap">
      <h1 style="margin-bottom:6px">${SER ? 'Próximas Series' : 'Próximas en Cine'}</h1>
      <p class="muted" style="max-width:70ch;margin-bottom:16px">Los estrenos más populares que se acercan, en cines y plataformas. Aún no están disponibles para ver en Pelipe.online: es solo información.</p>
      <div class="filters prox-f">
        <div class="sorts" role="group" aria-label="Tipo">${pill('Películas', go('pelis', ORD), !SER)}${pill('Series', go('series', ORD), SER)}${pill(ic('calendario') + ' Calendario', '#/proximas?tipo=calendario', false)}</div>
        <span class="prox-sep" aria-hidden="true"></span>
        <div class="sorts" role="group" aria-label="Ordenar por">${pill('Populares', go(q.tipo, 'pop'), ORD === 'pop')}${pill('Fecha de estreno', go(q.tipo, 'fecha'), ORD === 'fecha')}</div>
      </div>
      ${l.length ? '<div class="grid" id="pg"></div>' : `<p class="empty" id="pg">${SER ? 'Aún no hay estrenos de series cargados. Vuelve pronto.' : 'Aún no hay estrenos cargados. Vuelve pronto.'}</p>`}
      <p class="muted" style="font-size:.8rem;margin-top:26px">Vía TMDB ¡Prepara tus Palomitas, Crispetas, Pochoclos!</p></div>`;
    const cur = ORD === 'fecha' ? [...l].sort((a, b) => a.fecha.localeCompare(b.fecha)) : l;
    if (l.length) document.getElementById('pg').innerHTML = cur.map(card).join('');
    if (!l.length) return;
    // En PC: al pasar el cursor sale una ventana flotante con la info y el botón del tráiler (no hace falta hacer clic)
    const desk = window.matchMedia && matchMedia('(hover:hover) and (pointer:fine)').matches && innerWidth > 760;
    const avisDe = x => avisBtn({ id: x.id, titulo: x.titulo, anio: x.fecha.slice(0, 4), tipo: SER ? 'tv' : 'movie' });
    const trUrl = x => /^[\w-]{6,20}$/.test(x.trailer || '') ? `https://www.youtube.com/watch?v=${x.trailer}` : '';
    if (desk) {
      let pk = document.getElementById('peekp');
      if (!pk) { pk = document.createElement('div'); pk.id = 'peekp'; pk.className = 'peek act'; pk.hidden = true; document.body.appendChild(pk); }
      let t1 = 0, t2 = 0, over = null;
      const hide = () => { clearTimeout(t1); clearTimeout(t2); over = null; pk.classList.remove('on'); pk.hidden = true; };
      const keep = () => clearTimeout(t2);
      const later = () => { clearTimeout(t1); clearTimeout(t2); t2 = setTimeout(hide, 220); };
      const show = a => {
        const x = cur[Number(a.dataset.i)]; if (!x) return;
        const tr = trUrl(x);
        pk.innerHTML = `<h4>${esc(x.titulo)}</h4><div class="peek-meta"><span>${esc(fdate(x, true))}</span><span class="peek-r" style="font-size:.85rem">${esc(when(x))}</span>${x.generos ? `<span class="chip">${esc(String(x.generos).split(',')[0].trim())}</span>` : ''}</div><p>${esc(x.sinopsis || 'Sin sinopsis disponible.')}</p><div class="avis-f">${tr ? '<button class="btn sm" id="pktr" type="button">' + ic('play') + ' Ver tráiler</button>' : ''}${avisDe(x)}</div><p class="peek-note">Solo información: ${SER ? 'esta serie' : 'esta película'} aún no está disponible para ver en Pelipe.online.</p>`;
        pk.hidden = false;
        const r = a.getBoundingClientRect(), w = pk.offsetWidth, h = pk.offsetHeight;
        let px = r.right + 6; if (px + w > innerWidth - 8) px = r.left - w - 6; if (px < 8) px = Math.max(8, Math.min(innerWidth - w - 8, r.left));
        let py = r.top + 8; if (py + h > innerHeight - 8) py = innerHeight - h - 8; if (py < 8) py = 8;
        pk.style.left = px + 'px'; pk.style.top = py + 'px';
        requestAnimationFrame(() => pk.classList.add('on'));
        const bt = document.getElementById('pktr'); if (bt) bt.onclick = () => openTrailer(tr);
      };
      const pg = document.getElementById('pg');
      pg.addEventListener('mouseover', e => {
        const a = e.target.closest('.card'); if (!a) return;
        keep(); if (a === over) return;
        clearTimeout(t1); over = a; pk.classList.remove('on'); t1 = setTimeout(() => show(a), 300);
      });
      pg.addEventListener('mouseleave', later);
      pk.onmouseenter = keep; pk.onmouseleave = later;
      addEventListener('hashchange', hide, { once: true });
      addEventListener('scroll', hide, { passive: true });
    }
    document.getElementById('pg').addEventListener('click', e => {
      const a = e.target.closest('.card'); if (!a) return;
      e.preventDefault();
      if (desk) return; // en PC la información sale al pasar el cursor
      const x = cur[Number(a.dataset.i)]; if (!x) return;
      const tr = /^[\w-]{6,20}$/.test(x.trailer || '') ? `https://www.youtube.com/watch?v=${x.trailer}` : '';
      openModal(`<div class="proximo"><h2>${esc(x.titulo)}</h2><p class="muted">${esc(fdate(x, true))} · ${esc(when(x))}${x.generos ? ' · ' + esc(x.generos) : ''}</p><p style="margin:12px 0">${esc(x.sinopsis || 'Sin sinopsis disponible.')}</p><div class="avis-f">${tr ? '<button class="btn sm" id="ptr" type="button">' + ic('play') + ' Ver tráiler</button>' : ''}${avisDe(x)}</div><p class="muted" style="font-size:.8rem;margin-top:12px">Solo información: ${SER ? 'esta serie' : 'esta película'} aún no está disponible para ver en Pelipe.online.</p></div>`);
      const b = document.getElementById('ptr'); if (b) b.onclick = () => openTrailer(tr);
    });
  }

  async function genresPage() {
    setNav('generos');
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    loading();
    try {
      const gm = [...genreMap(await catalog()).values()].sort((a, b) => b.items.length - a.items.length);
      app.innerHTML = `<div class="wrap"><h1 style="margin-bottom:16px">Géneros</h1>
        ${gm.length ? `<div class="genres">${gm.map(g => `<a class="genre" href="#/catalogo?genero=${encodeURIComponent(g.name)}">${esc(g.name)}<br><small class="muted">${g.items.length} película${g.items.length === 1 ? '' : 's'}</small></a>`).join('')}</div>` : '<p class="empty">Aún no hay géneros: se crean al publicar películas.</p>'}</div>`;
    } catch (e) { failCloud(e); }
  }

  /* ---------- vista previa al pasar el cursor por una película (solo con ratón) ---------- */
  (() => {
    if (!window.matchMedia || !matchMedia('(hover:hover) and (pointer:fine)').matches) return;
    const tip = document.createElement('div'); tip.className = 'peek'; tip.setAttribute('aria-hidden', 'true'); tip.hidden = true; document.body.appendChild(tip);
    let timer = 0, cur = null;
    const hide = () => { clearTimeout(timer); cur = null; tip.classList.remove('on'); tip.hidden = true; };
    const show = a => {
      const id = decodeURIComponent((a.getAttribute('href') || '').replace('#/ver/', ''));
      const p = (cat || []).find(x => String(x.id) === id);
      if (!p) return;
      const r = Number(p.calificacion), g = gensOf(p)[0];
      tip.innerHTML = `<h4>${esc(p.titulo)}</h4><div class="peek-meta">${r > 0 ? `<span class="peek-r">${r.toFixed(1)}<small>/10</small></span>` : ''}${p.anio ? `<span>${esc(p.anio)}</span>` : ''}${p.duracion ? `<span>${esc(fmtDur(p.duracion))}</span>` : ''}${g ? `<span class="chip">${esc(cap(g))}</span>` : ''}</div>${p.sinopsis ? `<p>${esc(p.sinopsis)}</p>` : ''}`;
      tip.hidden = false;
      const b = a.getBoundingClientRect(), w = tip.offsetWidth, h = tip.offsetHeight, vw = innerWidth, vh = innerHeight;
      let x = b.right + 10; if (x + w > vw - 8) x = b.left - w - 10; if (x < 8) x = Math.max(8, Math.min(vw - w - 8, b.left));
      let y = b.top + 8; if (y + h > vh - 8) y = vh - h - 8; if (y < 8) y = 8;
      tip.style.left = x + 'px'; tip.style.top = y + 'px';
      requestAnimationFrame(() => tip.classList.add('on'));
    };
    document.addEventListener('mouseover', e => {
      const a = e.target.closest && e.target.closest('a.card[href^="#/ver/"]');
      if (!a) { if (cur) hide(); return; }
      if (a === cur) return;
      hide(); cur = a; timer = setTimeout(() => show(a), 450);
    });
    document.addEventListener('mouseleave', hide);
    addEventListener('scroll', hide, { passive: true }); addEventListener('hashchange', hide); addEventListener('blur', hide);
    document.addEventListener('click', hide);
  })();

  /* ---------- reacciones tipo Facebook (sin necesidad de registro) ---------- */
  const REACCIONES = [
    ['like', ic('like', '#2ec4b6'), 'Me gusta', '#2ec4b6'], ['love', ic('corazonL', '#f33e58'), 'Me encanta', '#f33e58'], ['haha', ic('risa', '#2ec4b6'), 'Me divierte', '#2ec4b6'],
    ['wow', ic('wow', '#2ec4b6'), 'Me asombra', '#2ec4b6'], ['sad', ic('triste', '#2ec4b6'), 'Me entristece', '#2ec4b6'], ['angry', ic('enojo', '#ff5a36'), 'Me enoja', '#ff5a36']
  ];
  const reactHtml = () => `<div class="react" id="react">
      <div class="react-sum" id="rsum"><span class="muted">Cargando reacciones…</span></div>
      <button type="button" class="link-btn" id="report" title="Avísanos si el video, el audio o los subtítulos fallan">${ic('bandera')} Reportar un problema</button>
      <div class="react-act">
        <div class="react-pop" role="toolbar" aria-label="Reacciones">${REACCIONES.map(r => `<button type="button" data-t="${r[0]}" title="${r[2]}" aria-label="${r[2]}">${r[1]}</button>`).join('')}</div>
        <button type="button" class="btn ghost" id="rmain"><span>${ic('like')}</span> Me gusta</button>
      </div></div>`;

  async function setupReactions(pid) {
    const box = document.getElementById('react');
    if (!box) return;
    const tipos = REACCIONES.map(r => r[0]);
    const R = t => REACCIONES.find(r => r[0] === t);
    const pop = box.querySelector('.react-pop'), main = box.querySelector('#rmain'), sum = box.querySelector('#rsum'), act = box.querySelector('.react-act');
    let counts = Object.fromEntries(tipos.map(t => [t, 0])), mine = null, busy = false, openT, closeT, longPress = false;

    function paint() {
      const total = tipos.reduce((a, t) => a + counts[t], 0);
      const top = tipos.filter(t => counts[t] > 0).sort((a, b) => counts[b] - counts[a]).slice(0, 3);
      sum.innerHTML = total
        ? `<span class="stack">${top.map(t => `<span>${R(t)[1]}</span>`).join('')}</span><span class="muted">${total}</span>`
        : '<span class="muted">Sé la primera persona en reaccionar</span>';
      sum.title = tipos.filter(t => counts[t] > 0).map(t => `${R(t)[2]}: ${counts[t]}`).join('\n');
      const r = mine && R(mine);
      main.innerHTML = r ? `<span>${r[1]}</span> <span style="color:${r[3]}">${r[2]}</span>` : `<span>${ic('like')}</span> Me gusta`;
      main.classList.toggle('on', !!r);
      pop.querySelectorAll('button').forEach(b => b.classList.toggle('sel', b.dataset.t === mine));
    }
    const openPop = () => { clearTimeout(closeT); box.classList.add('open'); };
    const closePop = () => box.classList.remove('open');

    async function react(t) {
      if (busy) return;
      busy = true;
      const prev = mine, next = prev === t ? null : t;
      if (prev) counts[prev]--;
      if (next) counts[next]++;
      mine = next; paint(); closePop();
      try {
        const uid = await Cloud.ensureUid();
        if (next) await Cloud.setVote(pid, uid, next); else await Cloud.removeVote(pid, uid);
      } catch (e) {
        if (next) counts[next]--;
        if (prev) counts[prev]++;
        mine = prev; paint();
        toast(e && e.code === 'auth/operation-not-allowed' ? 'Falta activar el acceso anónimo en Firebase (ver README).' : 'No se pudo registrar tu reacción.');
      }
      busy = false;
    }

    // Escritorio: al pasar el mouse. Teclado: al enfocar. Móvil: mantener presionado.
    act.addEventListener('mouseenter', () => { clearTimeout(closeT); openT = setTimeout(openPop, 250); });
    act.addEventListener('mouseleave', () => { clearTimeout(openT); closeT = setTimeout(closePop, 350); });
    act.addEventListener('focusin', openPop);
    act.addEventListener('focusout', e => { if (!act.contains(e.relatedTarget)) closePop(); });
    main.addEventListener('pointerdown', e => {
      if (e.pointerType !== 'touch') return;
      longPress = false;
      openT = setTimeout(() => { longPress = true; openPop(); }, 450);
    });
    ['pointerup', 'pointercancel', 'pointerleave'].forEach(ev => main.addEventListener(ev, () => clearTimeout(openT)));
    main.addEventListener('contextmenu', e => e.preventDefault());
    main.addEventListener('click', () => { if (longPress) { longPress = false; return; } react(mine || 'like'); });
    pop.addEventListener('click', e => { const b = e.target.closest('button[data-t]'); if (b) react(b.dataset.t); });
    const outside = e => { if (!document.body.contains(box)) document.removeEventListener('click', outside); else if (!act.contains(e.target)) closePop(); };
    document.addEventListener('click', outside);

    try {
      counts = await Cloud.countVotes(pid, tipos);
      const uid = Cloud.currentUid();
      if (uid) mine = await Cloud.getVote(pid, uid);
    } catch (e) {
      sum.innerHTML = '<span class="muted">Reacciones no disponibles (revisa las reglas de Firestore)</span>';
      return;
    }
    paint();
  }

  /* ---------- película: reproductor ---------- */
  // Compartir: en el celular abre el menú nativo; en computador, un panel con copiar enlace y redes
  async function sharePage(p) {
    // Enlace a la página de la película (tiene vista previa con póster en WhatsApp/Facebook); si aún no existe, 404.html redirige al reproductor
    const url = new URL('p/' + encodeURIComponent(p.id) + '/', new URL('.', location.href)).href;
    const text = `Mira “${p.titulo}” en Pelipe.online`;
    if (navigator.share && matchMedia('(pointer:coarse)').matches) {
      try { await navigator.share({ title: p.titulo, text, url }); return; } catch (e) { if (e && e.name === 'AbortError') return; }
    }
    const q = encodeURIComponent;
    const links = [
      ['WhatsApp', `https://wa.me/?text=${q(text + ' ' + url)}`],
      ['Telegram', `https://t.me/share/url?url=${q(url)}&text=${q(text)}`],
      ['Facebook', `https://www.facebook.com/sharer/sharer.php?u=${q(url)}`],
      ['X', `https://twitter.com/intent/tweet?text=${q(text)}&url=${q(url)}`],
      ['Correo', `mailto:?subject=${q(text)}&body=${q(url)}`]
    ];
    openModal(`<div class="panel">
      <h2>Compartir “${esc(p.titulo)}”</h2>
      <div class="newlist"><input id="surl" readonly value="${esc(url)}" aria-label="Enlace"><button class="btn sm" id="scopy" type="button">Copiar</button></div>
      <div class="sharegrid">${links.map(([n, h]) => `<a class="btn ghost sm" href="${esc(h)}" target="_blank" rel="noopener noreferrer">${n}</a>`).join('')}</div>
    </div>`);
    const inp = document.getElementById('surl');
    inp.onfocus = () => inp.select();
    document.getElementById('scopy').onclick = async () => {
      try { await navigator.clipboard.writeText(url); }
      catch { inp.select(); try { document.execCommand('copy'); } catch { return toast('Copia el enlace manualmente.'); } }
      toast('Enlace copiado.');
    };
  }

  function reportDialog(p, srvLabel = '') {
    openModal(`<div class="panel">
      <h2>Reportar un problema</h2>
      <p class="muted" style="margin-top:6px">¿Qué pasa con “${esc(p.titulo)}”?</p>
      <form class="pform" id="rf" autocomplete="off">
        <label>Tipo de problema<select name="tipo" required><option value="">Elige…</option>${Object.entries(REPORTES).map(([k, t]) => `<option value="${k}">${esc(t)}</option>`).join('')}</select></label>
        <label>Detalles <small class="muted">opcional</small><textarea name="detalle" rows="4" maxlength="500" placeholder="Ej.: desde el minuto 40 se corta el audio"></textarea></label>
        <p class="muted" style="font-size:.8rem;margin:0">Enviamos también tu navegador y el minuto del video para encontrar la falla. No necesitas cuenta.</p>
        <div class="actions"><button class="btn">Enviar reporte</button></div>
      </form></div>`);
    const f = document.getElementById('rf');
    f.addEventListener('submit', async e => {
      e.preventDefault();
      const btn = f.querySelector('button.btn');
      btn.disabled = true;
      const v = app.querySelector('video');
      const src = parseSource(p.url);
      const d = { peli: String(p.id), titulo: String(p.titulo || '').slice(0, 120), tipo: f.elements.tipo.value, detalle: ((srvLabel ? `[${srvLabel}] ` : '') + f.elements.detalle.value.trim()).slice(0, 500), por: p.por || '', ua: navigator.userAgent.slice(0, 150), seg: v && isFinite(v.currentTime) ? Math.floor(v.currentTime) : 0, fuente: src ? src.tipo : '' };
      try {
        const uid = await Cloud.ensureUid();
        await Cloud.sendReporte(d.peli + '_' + uid, { ...d, uid });
        closeModal();
        toast('Gracias, recibimos tu reporte.');
      } catch (err) {
        btn.disabled = false;
        toast(err && err.code === 'auth/operation-not-allowed' ? 'Falta activar el acceso anónimo en Firebase (ver README).' : 'No se pudo enviar el reporte. Inténtalo de nuevo en un momento.');
      }
    });
  }

  function listPicker(p) {
    openModal(`<div class="panel">
      <h2>Añadir “${esc(p.titulo)}” a…</h2>
      <div class="checks">${data.listas.map(l => `<label><input type="checkbox" data-l="${esc(l.id)}" ${l.items.some(x => same(x.id, p.id)) ? 'checked' : ''}> <span>${esc(l.nombre)}</span> <small class="muted">(${l.items.length})</small></label>`).join('')}</div>
      <form class="newlist"><input name="n" maxlength="40" placeholder="Nueva lista…" autocomplete="off"><button class="btn sm">Crear</button></form>
    </div>`);
    const box = modal.querySelector('.panel');
    box.addEventListener('change', e => { if (e.target.dataset.l) toggleInList(e.target.dataset.l, p); });
    box.querySelector('form').addEventListener('submit', e => {
      e.preventDefault();
      const n = e.target.n.value.trim();
      if (!n) return;
      const l = createList(n);
      toggleInList(l.id, p);
      listPicker(p);
    });
  }

  // iPhone: Safari solo deja sonar un <video> que la persona ya tocó. Al pasar solo de episodio se reutiliza ese mismo elemento
  // (limpio de los avisos del episodio anterior); con uno nuevo se quedaba en pausa.
  let videoTocado = null;
  {
    const add = HTMLVideoElement.prototype.addEventListener;
    HTMLVideoElement.prototype.addEventListener = function (t, f, o) { (this._regs || (this._regs = [])).push([t, f, o]); return add.call(this, t, f, o); };
  }
  function reusarVideo(root) {
    const viejo = videoTocado, nuevo = root.querySelector('.player video');
    videoTocado = null;
    if (!viejo || !nuevo || !autoplayNext || nuevo.dataset.hls || !nuevo.getAttribute('src')) return;
    for (const [t, f, o] of viejo._regs || []) viejo.removeEventListener(t, f, o);
    viejo._regs = [];
    viejo.querySelectorAll('track').forEach(x => x.remove());
    viejo._cambiar = null; viejo.controls = false;
    if (nuevo.getAttribute('poster')) viejo.setAttribute('poster', nuevo.getAttribute('poster')); else viejo.removeAttribute('poster');
    nuevo.replaceWith(viejo);
    viejo.src = nuevo.getAttribute('src');
    viejo.load();
  }
  async function watchPage(id, draft) {
    let alSalaYCierre = () => { };
    setNav('catalogo');
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    id = decodeURIComponent(id);
    loading();
    try {
      let p = null;
      if (!draft && !canPublish()) { try { p = (await catalogRaw()).find(x => x.id === id) || null; } catch { } } // catálogo estático: no hace falta esperar a Firebase
      if (!p) { try { p = draft ? await Cloud.getBorrador(id) : await Cloud.getPelicula(id); } catch (e) { if (!draft) throw e; } }
      if (p && !draft && isSerie(p) && canPublish()) try { p = (await conAuto([p]))[0]; } catch { }
      const mine = canPublish() && p && (isAdmin() || p.por === user.email);
      if (!p || (draft && !mine) || (!draft && !visible(p) && !mine)) { app.innerHTML = '<div class="wrap"><p class="empty">No encontramos esta película.</p></div>'; return; }
      if (!draft) { Pd.vistoPorTitulo(p, isSerie(p) ? countEps(p) : 0); setTimeout(pintaCampana, 0); } // si abrió algo que había pedido, el aviso ya cuenta como visto
      // Series: el episodio sale de la dirección (#/ver/ID?t=temporada&e=episodio); sin indicar, el primero
      const serie = isSerie(p);
      const seasons = serie ? epsOf(p) : [];
      const q0 = parseQuery();
      const season = serie ? (seasons.find(t => t.n === Number(q0.t)) || seasons[0] || null) : null;
      const ep = season ? (season.episodios.find(x => x.n === Number(q0.e)) || season.episodios[0]) : null;
      const prox = serie ? proxEp(p) : null;
      if (serie) setNav('series');
      const flat = seasons.flatMap(t => t.episodios.map(e => ({ t: t.n, e: e.n })));
      const at = ep ? flat.findIndex(x => x.t === season.n && x.e === ep.n) : -1;
      const epHref = x => `#/ver/${encodeURIComponent(p.id)}?t=${x.t}&e=${x.e}`;
      const epTag = ep ? `T${season.n} · E${ep.n}` : '';
      const nx = serie && at >= 0 ? flat[at + 1] : null;
      const nxTitulo = nx ? (((seasons.find(t => t.n === nx.t) || {}).episodios || []).find(e => e.n === nx.e) || {}).titulo || '' : '';
      const nxThumb = httpsUrl(p.fondo) ? tmdbImg(p.fondo, 300) : tmdbImg(httpsUrl(p.poster), 342);
      const nxOpts = nx ? { goNext: () => { location.hash = epHref(nx); }, nextLabel: `T${nx.t} · E${nx.e}${nxTitulo ? ' — ' + nxTitulo : ''}`, nextThumb: nxThumb } : {};
      // Intro y créditos: el episodio manda sobre la serie
      const mkIntro = okIntro(ep && ep.intro) || okIntro(season && season.intro) || okIntro(p.intro);
      const mkFin = okFin(ep && ep.finalDesde) || okFin(season && season.finalDesde) || okFin(p.finalDesde);
      if (mkIntro) nxOpts.intro = mkIntro;
      if (mkFin) nxOpts.finalDesde = mkFin;
      const live = !draft && visible(p); // borradores y programadas se ven como vista previa, sin reacciones ni compartir
      if (live) { recents.push(p); lastWatched = p.id; }
      document.title = `${p.titulo}${serie && ep ? ' ' + epTag : ''} — Pelipe.online`;
      const gens = gensOf(p);
      const favLabel = () => isFav(p.id) ? ic('corazonL') + ' En favoritas' : ic('corazon') + ' Favorita';
      let similar = [];
      try { similar = (serie ? await seriesCat() : await catalog()).filter(x => x.id !== p.id && gens[0] && norm(gensOf(x)[0] || '') === norm(gens[0])).slice(0, 12); } catch { }
      // Saga: las demás películas, con su número de orden (lo calcula build.mjs)
      let saga = [];
      try {
        const cat0 = [...await catalog(), ...await seriesCat()], S0 = canPublish() ? new Map(((await staticCat()) || []).map(x => [x.id, x.saga])) : null, de = x => S0 ? S0.get(x.id) : x.saga;
        const mia = de(p) || (cat0.find(x => x.id === p.id) || {}).saga;
        if (mia) { p = { ...p, saga: mia }; saga = cat0.filter(x => x.id !== p.id && (de(x) || {}).id === mia.id).map(x => ({ ...x, rank: de(x).o })).sort((a, b) => a.rank - b.rank); }
      } catch { }
      Lg.setGenero(gens[0] || '');
      const srvs = serversOf(serie ? (ep || {}) : p), plus = serie ? [] : PLUS.map(x => ({ x, p: plusDe(p, x) })).filter(y => y.p);
      let curSrv = srvs.length > 1 ? srvElegido(p.id, srvs) : 0; // el idioma que eligió en este título (también al pasar de episodio)
      if (plus.length && (srvs.length || p.url)) {
        if (!srvs.length) srvs.push({ q: 'HD', i: '', n: '', u: p.url });
        for (const y of plus) {
          srvs.push({ q: 'HD', i: '', n: y.x.n, u: y.p.url, esc: y });
          if (q0[y.x.k]) curSrv = srvs.length - 1; // desde «Continuar viendo»
        }
      }
      const enEsc = () => (srvs[curSrv] && srvs[curSrv].esc) || null;
      const first = srvs[curSrv] ? srvs[curSrv].u : serie ? '' : p.url;
      const quals = qualsOf(p);
      // Opciones bajo el video: HD, cada servidor con la bandera de su idioma
      const srvPanel = srvs.length > 1 || srvs.some(s => s.i) ? `<div class="servers" id="servers" role="group" aria-label="Servidor">
          <p class="servers-h">Elige servidor</p>
          ${QORD.filter(q => srvs.some(s => s.q === q)).map(q => `<div class="srv-group"><span class="srv-q">${esc(q)}</span><div class="srv-btns">${srvs.map((s, idx) => ({ s, idx })).filter(x => x.s.q === q).map(({ s, idx }, n) => `<button type="button" class="srv ${idx === curSrv ? 'on' : ''}" data-k="${idx}" aria-label="${esc(s.esc ? s.n : q + ' ' + (IDIOMAS[s.i] || '') + ' ' + (s.n || 'Servidor ' + (n + 1)))}">${s.esc ? s.esc.x.ico : flagOf(s.i)}<span class="srv-t"><b>${esc(s.esc ? s.n : IDIOMAS[s.i] || 'Idioma original')}</b><small>${esc(s.esc ? 'Video plus+' : s.n || 'Servidor ' + (n + 1))}</small></span></button>`).join('')}</div></div>`).join('')}
        </div>` : '';
      // Series: idiomas como botones pequeños (solo si hay más de una opción; con una sola se muestra como etiqueta)
      const srvPills = serie && srvs.length > 1 ? `<div class="eps-row langbar" id="servers" role="group" aria-label="Idioma"><span class="eps-lb">Idioma</span><div class="seas">${srvs.map((s, k) => `<button type="button" class="sort ${k === curSrv ? 'on' : ''}" data-k="${k}" aria-pressed="${k === curSrv}">${flagOf(s.i)}${esc(IDIOMAS[s.i] || 'Idioma original')}${srvs.filter(x => x.i === s.i).length > 1 ? ' · ' + esc(s.n || 'Servidor ' + (k + 1)) : ''}</button>`).join('')}</div></div>` : '';
      const oneLang = serie && srvs.length === 1 && srvs[0].i ? `<span class="eps-chip">${flagOf(srvs[0].i)}${esc(IDIOMAS[srvs[0].i])}</span>` : '';
      // Temporadas y episodios (solo series)
      const epsPanel = serie ? (ep ? `<div class="eps" id="eps">
          <div class="eps-h"><div class="eps-now"><b>${esc(epTag)}${ep.titulo ? ' — ' + esc(ep.titulo) : ''}</b>${ep.sinopsis ? `<p class="eps-syn">${esc(ep.sinopsis)}</p>` : ''}</div>${oneLang}
            <span class="eps-nav">${at > 0 ? `<a class="btn ghost sm" href="${epHref(flat[at - 1])}">‹ Anterior</a>` : ''}${at >= 0 && at < flat.length - 1 ? `<a class="btn sm" href="${epHref(flat[at + 1])}">Siguiente ${ic('play')}</a>` : ''}</span></div>
          ${seasons.length > 1 ? `<div class="eps-row" id="seasons" role="group" aria-label="Temporada"><span class="eps-lb">Temporada</span><div class="seas">${seasons.map(t => `<button type="button" class="sort ${t.n === season.n ? 'on' : ''}" data-t="${t.n}" aria-pressed="${t.n === season.n}">${t.n}</button>`).join('')}</div></div>` : ''}
          ${prox ? `<p class="eps-prox">${ic('calendario')} Próximo episodio: <b>T${prox.t} · E${prox.n}</b>${prox.estreno ? ' · ' + esc(estrenoTxt(prox.estreno)) : ''}${live ? ' ' + avisBtn({ serie: p.id, n: countEps(p) }) : ''}</p>` : ''}
          <div class="eps-list" role="list">${[...season.episodios, ...esperaOf(p).filter(e => e.t === season.n).map(e => ({ ...e, espera: true }))].sort((a, b) => a.n - b.n).map(e => e.espera ? `<div role="listitem" class="ep ep-esp" title="${esc(e.titulo || 'Próximamente')}"><b>${e.n}</b><span>${esc(e.titulo || 'Próximamente')}${e.estreno ? `<small>${esc(estrenoTxt(e.estreno))}</small>` : ''}</span><i aria-label="Todavía no disponible">${ic('reloj')}</i></div>` : `<a role="listitem" class="ep ${e.n === ep.n ? 'on' : ''}" href="${epHref({ t: season.n, e: e.n })}" ${e.n === ep.n ? 'aria-current="true"' : ''}><b>${e.n}</b><span>${esc(e.titulo || 'Episodio ' + e.n)}</span></a>`).join('')}</div>
        </div>` : '<div class="notice slim"><p>Esta serie aún no tiene episodios disponibles.</p></div>') : '';
      const srvLabel = () => { const s = srvs[curSrv]; return s ? [serie ? epTag : '', s.q, IDIOMAS[s.i], s.n].filter(Boolean).join(' · ') : ''; };
      // Al terminar una película o el último episodio: «Porque viste…» y trivia. Si hay sala, se engancha al reproductor nuevo.
      // Va ANTES de pintar la ficha: entre pintarla y poner el video (reusarVideo) no puede haber esperas, o los botones se conectan al video que se descarta
      let cat0 = [];
      try { cat0 = await conRep([...await catalog(), ...(await seriesCat())]); } catch { }
      const pf = cat0.find(x => x.id === p.id) || p;
      const recs = live && !nx ? [...saga.filter(x => x.rank > ((p.saga || {}).o || 0)).slice(0, 1), ...parecidos({ ...pf, saga: p.saga }, cat0.filter(x => !same(x.id, p.id)))] : [];
      const recsU = recs.filter((x, i) => recs.findIndex(y => y.id === x.id) === i).slice(0, 4).map(x => ({ titulo: x.titulo, poster: tmdbImg(httpsUrl(x.poster), 185), href: '#/ver/' + encodeURIComponent(x.id) }));
      app.innerHTML = `<div class="theater"><div class="theater-in">
        <h1 class="t-title">${esc(p.titulo)} ${p.anio ? `<small class="muted">(${esc(p.anio)})</small>` : ''}${serie && ep ? ` <small class="muted">${esc(epTag)}</small>` : ''}</h1>
        ${live ? '' : `<div class="notice slim"><p><b>Vista previa.</b> ${draft ? 'Este es un borrador: solo tú puedes verlo.' : 'Programada para el ' + esc(new Date(p.publicarEn).toLocaleString('es', { dateStyle: 'long', timeStyle: 'short' })) + '; hasta entonces solo tú puedes verla.'}</p></div>`}
        ${first ? playerHtml(parseSource(first), coverOf(p)) : ''}
        <div class="resume" id="resume" hidden></div>
        <div class="pbar-w"><div class="pbar" id="pbar" hidden></div>${live && first && !kidsOn() ? '<button class="btn ghost" id="juntos" title="Ver juntos">' + ic('grupo') + ' Ver juntos</button>' : ''}</div>
        ${serie ? srvPills : srvPanel}
        ${epsPanel}
        ${live ? reactHtml() : ''}
        ${p.sinopsis ? `<section class="syn"><h2 class="syn-h">Sinopsis</h2><p class="overview">${esc(p.sinopsis)}</p></section>` : ''}
        <dl class="ficha">${[
          ['Género', gens[0], `<a class="ficha-g" href="${serie ? '#/series' : '#/catalogo'}?genero=${encodeURIComponent(gens[0] || '')}">${esc(gens[0] || '')}</a>`],
          ['Año', p.anio],
          ...(serie ? [['Temporadas', seasons.length || ''], ['Episodios', countEps(p) || '']] : [['Duración', fmtDur(p.duracion)]]),
          ['Calidad', quals.join(' · ')],
          ['Calificación', Number(p.calificacion) > 0 ? '★ ' + Number(p.calificacion).toFixed(1) + ' / 10' : ''],
          ['Subtítulos', (Array.isArray(p.subtitulos) ? p.subtitulos : []).map(s => s.n).join(', ')],
          ['Audio', Array.isArray(p.versiones) && p.versiones.length ? [(p.audioNombre || '').trim() || 'Original', ...p.versiones.map(x => x.n)].join(', ') : ''],
          ['Créditos', p.creditos]
        ].filter(r => r[1]).map(([k, val, raw]) => `<div><dt>${k}</dt><dd>${raw || esc(val)}</dd></div>`).join('')}</dl>
        <div class="actions" style="margin-top:14px">
          ${live ? `<button class="btn ghost ${isFav(p.id) ? 'on' : ''}" id="fav">${favLabel()}</button>
          <button class="btn ghost" id="share">${ic('compartir')} Compartir</button>
          <button class="btn ghost" id="addlist">＋ Añadir a lista</button>` : ''}
          ${parseSource(p.trailer) ? '<button class="btn ghost" id="trailer">Ver tráiler</button>' : ''}
        </div>
      </div></div>
        <div class="wrap">${saga.length ? rowLocal(`Saga ${p.saga.n}`, saga.map(x => isSerie(x) ? { ...x, rank: 0 } : x)) : ''}${rowLocal('Más como esta', similar.filter(x => !saga.some(y => y.id === x.id)))}</div>`;
      alSalaYCierre = () => {
        const v = app.querySelector('.player video'), jn = document.getElementById('juntos');
        if (jn) jn.hidden = !!enEsc();
        if (!v || enEsc()) return; // las escenas eliminadas van solas: sin sala, trivia ni «Porque viste»
        const g = v._gen;
        if (live && !nx) cierre(v, { p: { ...pf, titulo: p.titulo }, recs: recsU, cat: cat0, trivia: !serie && !kidsOn(), serie, desde: mkFin, vivo: () => v._gen === g && v.isConnected, esc, alGanar: () => Lg.trivia(p.id) });
        const pr = progOf(p.id), iba = pr && (!ep || (pr.ep && pr.ep.t === season.n && pr.ep.e === ep.n)) && !pr.sig ? pr.t : 0; // por dónde iba esta persona
        if (live) Sala.montar({ p, iba, ep: serie && ep ? { t: season.n, e: ep.n } : null });
      };
      if (first) reusarVideo(app);
      if (first && enEsc()) wireVideo(app, enEsc().p, { track: live });
      else if (first) wireVideo(app, { ...p, url: first }, { track: live && (!serie || !!ep), ep: serie && ep ? { t: season.n, e: ep.n } : null, next: serie && at >= 0 ? flat[at + 1] : null, ...nxOpts });
      if (first) alSalaYCierre();
      // Cambiar de calidad/servidor: se sigue desde el mismo minuto
      const playSrv = k => {
        const s = srvs[k];
        if (!s || k === curSrv) return;
        const cambia = (s.esc || null) !== enEsc(); // entre la película y los videos plus: cada uno sigue donde iba
        if (!s.esc) guardarIdioma(p.id, s);
        const old = app.querySelector('.player video');
        // Dos idiomas del mismo MP4 (un solo archivo): se cambia audio/subtítulos en el mismo video, sin recargar
        if (!cambia && old && typeof old._cambiar === 'function' && old._cambiar(s.u)) {
          curSrv = k;
          app.querySelectorAll('#servers [data-k]').forEach(b => { const on = Number(b.dataset.k) === k; b.classList.toggle('on', on); if (b.classList.contains('sort')) b.setAttribute('aria-pressed', on); });
          return;
        }
        const t = old && isFinite(old.currentTime) ? old.currentTime : 0, was = !!old && !old.paused;
        if (leave) { try { leave(); } catch { } leave = null; }
        if (old) { if (old._st && old._st.hls) old._st.hls.destroy(); old.pause(); if (old._ax) { old._ax.pause(); old._ax = null; } old.removeAttribute('src'); old.load(); }
        const tmp = document.createElement('div');
        tmp.innerHTML = playerHtml(parseSource(s.u), coverOf(p));
        app.querySelector('.player').replaceWith(tmp.firstElementChild);
        curSrv = k;
        app.querySelectorAll('#servers [data-k]').forEach(b => { const on = Number(b.dataset.k) === k; b.classList.toggle('on', on); if (b.classList.contains('sort')) b.setAttribute('aria-pressed', on); });
        const rs = document.getElementById('resume'), pb = document.getElementById('pbar');
        rs.hidden = true; pb.hidden = true; pb.innerHTML = '';
        if (cambia) {
          wireVideo(app, s.esc ? s.esc.p : { ...p, url: s.u }, { track: live, ...(s.esc ? {} : nxOpts) });
          const nv = app.querySelector('.player video'); if (nv) nv.play().catch(() => { });
        } else wireVideo(app, { ...p, url: s.u }, { track: live && (!serie || !!ep), startAt: t, keepPlaying: was, ep: serie && ep ? { t: season.n, e: ep.n } : null, next: serie && at >= 0 ? flat[at + 1] : null, ...nxOpts });
        alSalaYCierre();
      };
      const seaBox = document.getElementById('seasons');
      if (seaBox) seaBox.addEventListener('click', e => { const b = e.target.closest('[data-t]'); if (b && Number(b.dataset.t) !== season.n) location.hash = epHref({ t: b.dataset.t, e: 1 }); });
      const sp = document.getElementById('servers');
      if (sp) sp.addEventListener('click', e => { const b = e.target.closest('[data-k]'); if (b) playSrv(Number(b.dataset.k)); });
      if (live) {
        setupReactions(p.id);
        const fav = document.getElementById('fav');
        fav.onclick = () => { toggleFav(p); fav.classList.toggle('on', isFav(p.id)); fav.innerHTML = favLabel(); };
        document.getElementById('addlist').onclick = () => listPicker(p);
        document.getElementById('report').onclick = () => reportDialog({ ...p, url: srvs[curSrv] ? srvs[curSrv].u : p.url }, srvLabel());
        document.getElementById('share').onclick = () => sharePage(p);
        const jt = document.getElementById('juntos'), epA = serie && ep ? { t: season.n, e: ep.n } : null;
        if (jt) jt.onclick = () => Sala.dialogo(p, epA);
        if (jt && (q0.juntos || Sala.enApp) && !Sala.activa()) Sala.dialogo(p, epA); // desde el botón de la app
        if (Sala.enApp) try { window.PelipeSala.listo(); } catch { }
      }
      const tr = document.getElementById('trailer');
      if (tr) tr.onclick = () => openTrailer(p.trailer);
      window.scrollTo(0, 0);
    } catch (e) { app.innerHTML = `<div class="notice"><h2>No se pudo cargar la película</h2><p>${esc(e.code || e.message)}</p></div>`; }
  }

  // Sorpréndeme: abre una película al azar (prefiere las que aún no has visto)
  async function surprise() {
    if (!Cloud.enabled) { location.replace('#/'); return; }
    loading();
    try {
      const films = await catalog();
      let sers = []; try { sers = (await seriesCat()).filter(x => countEps(x) > 0); } catch { } // solo series que ya tienen episodios
      if (!films.length && !sers.length) { location.replace('#/'); return; }
      const seen = new Set(recents.get().map(String));
      const not = x => String(x.id) !== String(lastWatched);
      const pick = list => {
        let pool = list.filter(x => not(x) && !seen.has(String(x.id)));
        if (!pool.length) pool = list.filter(not);
        if (!pool.length) pool = list;
        return pool[Math.floor(Math.random() * pool.length)];
      };
      // Equilibrado: primero se decide al azar entre película y serie (50/50), luego se elige una de ese tipo
      const useSerie = sers.length && (!films.length || Math.random() < 0.5);
      location.replace('#/ver/' + encodeURIComponent(pick(useSerie ? sers : films).id));
    } catch (e) { failCloud(e); }
  }

  /* ---------- favoritas y listas ---------- */
  function favoritas() {
    setNav('favoritas');
    app.innerHTML = `<div class="wrap"><h1 style="margin-bottom:16px">Mis favoritas</h1>${note()}
      ${data.favoritos.length ? gridRm(data.favoritos, 'data-k="fav"') : '<p class="empty">Aún no tienes favoritas. Abre una película o serie y pulsa «Favorita».</p>'}</div>`;
  }

  function listas() {
    setNav('listas');
    app.innerHTML = `<div class="wrap"><h1 style="margin-bottom:16px">Mis listas</h1>${note()}
      <form class="newlist big" id="nl"><input name="n" maxlength="40" placeholder="Nombre de la nueva lista" autocomplete="off"><button class="btn">Crear lista</button></form>
      <div class="genres">${data.listas.map(l => `<a class="genre" href="#/listas/${encodeURIComponent(l.id)}">${esc(l.nombre)}<br><small class="muted">${l.items.length} película${l.items.length === 1 ? '' : 's'}</small></a>`).join('')}</div></div>`;
    document.getElementById('nl').addEventListener('submit', e => {
      e.preventDefault();
      const n = e.target.n.value.trim();
      if (n) location.hash = '#/listas/' + encodeURIComponent(createList(n).id);
    });
  }

  function listaDetalle(id) {
    setNav('listas');
    id = decodeURIComponent(id);
    const l = data.listas.find(x => x.id === id);
    if (!l) { location.hash = '#/listas'; return; }
    app.innerHTML = `<div class="wrap">
      <p><a href="#/listas" class="muted">← Mis listas</a></p>
      <div class="row-h" style="margin:8px 0 16px"><h1>${esc(l.nombre)}</h1>${id !== 'ver-despues' ? '<button class="btn ghost sm dellist">Eliminar lista</button>' : ''}</div>
      ${l.items.length ? gridRm(l.items, `data-k="list" data-l="${esc(l.id)}"`) : '<p class="empty">Esta lista está vacía. Abre una película y pulsa “＋ Añadir a lista”.</p>'}</div>`;
    const del = app.querySelector('.dellist');
    if (del) del.dataset.l = id;
  }

  /* ---------- panel para publicar (administrador y editores) ---------- */
  let editing = null;
  const teamHtml = team => `<section class="panel wide" style="margin-top:28px">
      <h2>Equipo con permiso para publicar</h2>
      <p class="muted" style="font-size:.88rem">Cada persona entra con su cuenta de Google y solo puede publicar, editar y eliminar sus propias películas. Tú puedes gestionar todas. Al quitar el acceso, sus películas ya publicadas se conservan.</p>
      <form class="newlist" id="tf"><input name="email" type="email" required placeholder="correo@gmail.com" autocomplete="off"><button class="btn sm">Dar acceso</button></form>
      <div id="team">${team.length ? team.map(t => `<div class="arow"><span>${esc(t.id)}</span><button class="btn ghost sm" data-rmeditor="${esc(t.id)}">Quitar acceso</button></div>`).join('') : '<p class="muted" style="margin-top:10px">Aún no has dado acceso a nadie.</p>'}</div>
    </section>`;

  async function tmdb(path, params = {}) {
    const key = C.TMDB_API_KEY.trim();
    const u = new URL('https://api.themoviedb.org/3' + path);
    const opts = {};
    if (key.length > 40) opts.headers = { Authorization: 'Bearer ' + key };
    else u.searchParams.set('api_key', key);
    u.searchParams.set('language', C.LANG || 'es-MX');
    for (const [k, v] of Object.entries(params)) if (v !== '' && v != null) u.searchParams.set(k, v);
    const r = await fetch(u, opts);
    if (!r.ok) throw new Error('TMDB ' + r.status);
    return r.json();
  }

  // Busca la película por título (y año) en TMDB y devuelve su póster y fondo oficiales
  // Temporada de una serie en TMDB. Si a algún episodio le falta la sinopsis (o el nombre) en español de México,
  // se completa con español de España y, si tampoco hay, con inglés (así no quedan episodios sin sinopsis).
  async function tmdbSeason(id, n) {
    const t = await tmdb('/tv/' + id + '/season/' + n).catch(() => null);
    if (!t || !Array.isArray(t.episodes)) return t;
    const falta = () => t.episodes.some(x => !x.overview || !x.name || /^episod[io]\s*\d+$/i.test(String(x.name).trim()));
    for (const lg of ['es-ES', 'en-US']) {
      if (!falta()) break;
      const alt = await tmdb('/tv/' + id + '/season/' + n, { language: lg }).catch(() => null);
      if (!alt || !Array.isArray(alt.episodes)) continue;
      const mp = new Map(alt.episodes.map(x => [x.episode_number, x]));
      t.episodes.forEach(x => {
        const a = mp.get(x.episode_number);
        if (!a) return;
        if (!x.overview && a.overview) { x.overview = a.overview; if (lg === 'en-US') x._en = true; }
        if ((!x.name || /^episod[io]\s*\d+$/i.test(String(x.name).trim())) && a.name && !/^(episod[eio]|episodio)\s*\d+$/i.test(String(a.name).trim())) x.name = a.name;
      });
    }
    return t;
  }

  // Empareja los episodios de una temporada con los de TMDB. Lo normal es por número, pero si los títulos coinciden con OTROS números
  // (TMDB cuenta episodios perdidos o especiales, o la serie se numeró distinto) se empareja por título. Devuelve Map: nuestro número → episodio de TMDB.
  // La misma lógica está en la app (Empareja.java).
  const generico = t => !String(t || '').trim() || /^(episod(e|io)|cap[ií]tulo)\s*\d+$/i.test(String(t).trim());
  function emparejar(mios, tm) {
    const PAL = new Set('el la los las un una de del y en a al con por se que the of and to in'.split(' '));
    const tok = t => [...new Set(norm(t).replace(/\bparte\s*(\d+)/g, ' p$1 ').replace(/[^a-z0-9]+/g, ' ').split(' ').filter(w => w && !PAL.has(w)).map(w => w.length > 3 ? w.replace(/s$/, '') : w))];
    const T = tm.filter(x => !generico(x.name)).map(x => ({ n: x.episode_number, k: tok(x.name) })), M = mios.filter(e => !generico(e.titulo)).map(e => ({ n: e.n, k: tok(e.titulo) }));
    // Palabras que salen en casi todos los títulos («Mr. Bean») no sirven para distinguirlos
    const veces = new Map(); T.forEach(x => x.k.forEach(w => veces.set(w, (veces.get(w) || 0) + 1)));
    const quita = w => T.length >= 5 && (veces.get(w) || 0) > T.length * 0.3;
    [...T, ...M].forEach(x => { x.k = x.k.filter(w => !quita(w)); });
    const sim = (a, b) => !a.k.length && !b.k.length ? 1 : !a.k.length || !b.k.length ? 0 : 2 * a.k.filter(w => b.k.includes(w)).length / (a.k.length + b.k.length);
    const porN = new Map(tm.map(x => [x.episode_number, x])), va = new Map(), usado = new Set(), pares = [], pon = (n, t) => { va.set(n, t); usado.add(t); };
    const ns = mios.map(e => e.n).sort((x, y) => x - y), libre = t => porN.has(t) && !usado.has(t);
    let mismos = 0, otros = 0;
    M.forEach((e, i) => {
      let p = 0, mejor = 0;
      T.forEach((t, j) => { const v = sim(e, t); if (t.n === e.n) p = v; else if (v > mejor) mejor = v; if (v >= 0.6) pares.push([v, t.n === e.n ? -1 : Math.abs(i / M.length - j / T.length), e.n, t.n]); });
      if (p >= 0.6) mismos++; else if (mejor >= 0.6) otros++;
    });
    pares.sort((x, y) => y[0] - x[0] || x[1] - y[1]);
    // Corrimiento (número de TMDB − nuestro) del vecino ya emparejado más cercano hacia cada lado
    const lado = (n, paso) => { for (let i = ns.indexOf(n) + paso; i >= 0 && i < ns.length; i += paso) if (va.has(ns[i])) return va.get(ns[i]) - ns[i]; return null; };
    const intenta = (min, vale) => pares.forEach(([v, , n, t]) => { if (v >= min && !va.has(n) && !usado.has(t) && vale(n, t)) pon(n, t); });
    intenta(0.95, () => true); // 1) título idéntico, esté en el número que esté
    intenta(0.6, (n, t) => t === n || t - n === lado(n, -1) || t - n === lado(n, 1)); // 2) parecido, en el mismo número o tan corrido como sus vecinos
    if (otros >= 2 && otros > mismos) intenta(0.6, () => true); // 3) parecido en cualquier puesto, solo si la numeración es claramente otra
    // 4) Los que no se reconocen (otra traducción) siguen a sus vecinos cuando los dos lados van corridos lo mismo; en las puntas, máximo dos
    const fijos = new Map(va);
    for (let i = 0; i < ns.length; i++) {
      if (fijos.has(ns[i])) continue;
      let j = i; while (j < ns.length && !fijos.has(ns[j])) j++;
      const da = i > 0 ? fijos.get(ns[i - 1]) - ns[i - 1] : null, db = j < ns.length ? fijos.get(ns[j]) - ns[j] : null;
      const d = da !== null && db !== null ? (da === db ? da : da === 0 || db === 0 ? 0 : null) : da === null && db === null ? 0 : (da !== null ? da : db) === 0 ? 0 : j - i <= 2 ? (da !== null ? da : db) : null;
      for (; i < j; i++) if (d !== null && libre(ns[i] + d)) pon(ns[i], ns[i] + d);
    }
    const out = new Map([...va].map(([n, t]) => [n, porN.get(t)]));
    out.desfasada = [...va].some(([n, t]) => n !== t);
    return out;
  }

  // Traducción automática inglés → español (MyMemory, gratis y sin clave; el correo sube su límite diario). Si falla, se deja el inglés.
  let traducirOk = true;
  async function aEspanol(texto) {
    if (!traducirOk || !texto) return texto;
    try {
      const u = 'https://api.mymemory.translated.net/get?q=' + encodeURIComponent(texto.slice(0, 450)) + '&langpair=en|es&de=' + encodeURIComponent(PEDIR_MAIL);
      const j = await (await fetch(u)).json();
      const t = j && j.responseData && j.responseData.translatedText;
      if (!t || Number(j.responseStatus) !== 200 || /MYMEMORY WARNING|INVALID|QUERY LENGTH/i.test(t)) { traducirOk = false; return texto; }
      return String(t).replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ').trim();
    } catch { traducirOk = false; return texto; }
  }
  // Sinopsis por episodio {"1x30": "..."}: las que solo existen en inglés se traducen solas
  async function epSinopsis(seas, nums) {
    const out = {}, pend = [];
    seas.forEach((t, i) => t && (t.episodes || []).forEach(x => {
      if (!x.overview) return;
      const k = nums[i] + 'x' + x.episode_number, tx = String(x.overview).replace(/\s+/g, ' ').trim().slice(0, 400);
      out[k] = tx;
      if (x._en) pend.push(k);
    }));
    traducirOk = true;
    let n = 0;
    for (let i = 0; i < pend.length; i += 4) {
      await Promise.all(pend.slice(i, i + 4).map(async k => { const tr = await aEspanol(out[k]); if (tr !== out[k]) { out[k] = tr.slice(0, 400); n++; } }));
      if (!traducirOk) break;
    }
    return { map: out, nTrad: n, nIng: pend.length };
  }

  async function tmdbArt(titulo, anio, tv) {
    try {
      const y = /^\d{4}$/.test(anio) ? anio : '';
      const ep = tv ? '/search/tv' : '/search/movie', yk = tv ? 'first_air_date_year' : 'year';
      let rs = (await tmdb(ep, { query: titulo, include_adult: 'false', [yk]: y })).results || [];
      if (!rs.some(x => x.poster_path) && y) rs = (await tmdb(ep, { query: titulo, include_adult: 'false' })).results || [];
      const m = rs.find(x => x.poster_path);
      if (!m) return null;
      if (tv) { m.title = m.name; m.release_date = m.first_air_date; }
      return { nombre: `${m.title}${m.release_date ? ' (' + m.release_date.slice(0, 4) + ')' : ''}`, poster: 'https://image.tmdb.org/t/p/w500' + m.poster_path, fondo: m.backdrop_path ? 'https://image.tmdb.org/t/p/w1280' + m.backdrop_path : '' };
    } catch { return null; }
  }
  async function autoThumb(url) {
    const s = parseSource(url);
    if (!s) return {};
    const ok = u => new Promise(res => { const i = new Image(); i.onload = () => res(i.naturalWidth > 200); i.onerror = () => res(false); i.src = u; });
    if (s.tipo === 'youtube') {
      const b = `https://i.ytimg.com/vi/${s.id}/`;
      return { poster: b + 'hqdefault.jpg', fondo: b + ((await ok(b + 'maxresdefault.jpg')) ? 'maxresdefault.jpg' : 'hqdefault.jpg') };
    }
    if (s.tipo === 'archive') return { poster: `https://archive.org/services/img/${encodeURIComponent(s.id)}` };
    const dm = s.tipo === 'embed' && s.src.match(/dailymotion\.com\/embed\/video\/([a-z0-9]+)/i);
    if (dm) { const t = `https://www.dailymotion.com/thumbnail/video/${dm[1]}`; return { poster: t, fondo: t }; }
    return {};
  }

  // Una fila del formulario de servidores: calidad, idioma, nombre opcional y enlace
  const srvRow = s => `<div class="srow"><div class="srow-top"><select class="si" aria-label="Idioma"><option value="lat" ${s.i === 'lat' ? 'selected' : ''}>Latino (México)</option><option value="es" ${s.i === 'es' ? 'selected' : ''}>Castellano (España)</option>${s.i === 'en' ? `<option value="en" selected>English</option>` : ''}<option value="ensub" ${s.i === 'ensub' ? 'selected' : ''}>English (sub. español)</option><option value="fr" ${s.i === 'fr' ? 'selected' : ''}>Francés (sub. español)</option><option value="it" ${s.i === 'it' ? 'selected' : ''}>Italiano (sub. español)</option><option value="de" ${s.i === 'de' ? 'selected' : ''}>Alemán (sub. español)</option><option value="pl" ${s.i === 'pl' ? 'selected' : ''}>Polaco (sub. español)</option><option value="pt" ${s.i === 'pt' ? 'selected' : ''}>Portugués (sub. español)</option><option value="ja" ${s.i === 'ja' ? 'selected' : ''}>Japonés (sub. español)</option><option value="zh" ${s.i === 'zh' ? 'selected' : ''}>Chino (sub. español)</option><option value="th" ${s.i === 'th' ? 'selected' : ''}>Tailandés (sub. español)</option><option value="ko" ${s.i === 'ko' ? 'selected' : ''}>Coreano (sub. español)</option><option value="" ${!s.i ? 'selected' : ''}>Sin indicar</option></select><input class="sn" maxlength="30" placeholder="Nombre (opcional)" value="${esc(s.n || '')}"><button type="button" class="btn ghost sm srow-rm" aria-label="Quitar este servidor" title="Quitar">✕</button></div><input class="su" type="url" placeholder="Enlace del video (https)" value="${esc(s.u || '')}"><p class="muted sinfo"></p></div>`;

  // Registro de errores de reproducción (solo administrador): lo escribe la app Android
  async function erroresPage() {
    document.title = 'Errores — Pelipe.online';
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    if (!isAdmin()) { app.innerHTML = '<div class="wrap"><div class="notice"><h2>Solo administrador</h2><p>Inicia sesión con la cuenta de administrador.</p></div></div>'; return; }
    loading();
    let list = [];
    try { list = await Cloud.listErrores(); } catch (e) { app.innerHTML = `<div class="wrap"><div class="notice"><h2>No se pudo leer</h2><p>${esc(e.code || e.message)}. Revisa que las reglas de Firestore incluyan la colección “errores”.</p></div></div>`; return; }
    const cnt = {};
    list.forEach(r => { const k = r.peli || '?'; cnt[k] = (cnt[k] || 0) + 1; });
    const top = Object.entries(cnt).sort((a, b) => b[1] - a[1]).slice(0, 8);
    app.innerHTML = `<div class="wrap admin"><h1>Errores de reproducción (${list.length})</h1>
      <p class="muted" style="max-width:70ch;margin:6px 0 16px">Los registra la app cuando un video no carga o se corta varias veces. “parada” = cortes de buffer; “error” = el video no pudo reproducirse.</p>
      ${top.length ? `<section class="panel wide"><h2>Más frecuentes</h2>${top.map(([k, n]) => `<div>${esc(k)} <b>×${n}</b></div>`).join('')}</section>` : '<p class="muted">Sin errores registrados.</p>'}
      ${list.length ? '<p><button class="btn ghost sm" id="errclr">Borrar todos</button></p>' : ''}
      <section class="panel wide">${list.map(r => `<div class="rep">
        <div><b>${esc(r.peli || '')}</b>${r.ep ? ' · ' + esc(r.ep) : ''} · <span class="chip">${esc(r.tipo || '')}</span></div>
        <div class="muted" style="font-size:.82rem">${r.t ? esc(new Date(ms(r.t)).toLocaleString('es')) : ''} · minuto ${fmtT(r.pos || 0)} · ${esc(r.red || '')} · ${esc(r.equipo || '')} · app ${esc(r.ver || '')}</div>
        ${r.detalle ? `<p style="font-size:.85rem">${esc(r.detalle)}</p>` : ''}
      </div>`).join('')}</section></div>`;
    const clr = document.getElementById('errclr');
    if (clr) clr.onclick = async () => {
      if (!confirm('¿Borrar todo el registro?')) return;
      try { for (const r of list) await Cloud.deleteError(r.id); toast('Registro borrado.'); } catch (e) { toast('Error: ' + (e.code || e.message)); }
      erroresPage();
    };
  }

  // Estadísticas de visualización (solo administrador): archivo aparte admin-vistas.js
  async function vistasRoute() {
    document.title = 'Estadísticas — Pelipe.online';
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    if (!isAdmin()) { app.innerHTML = '<div class="wrap"><div class="notice"><h2>Solo administrador</h2><p>Inicia sesión con la cuenta de administrador.</p></div></div>'; return; }
    loading();
    const dias = 30;
    try { vistasPage(app, await Cloud.listVistas(dias), { esc, dias }); respaldoAviso(app); }
    catch (e) { app.innerHTML = `<div class="wrap"><div class="notice"><h2>No se pudo leer</h2><p>${esc(e.code || e.message)}. Publica en Firestore la regla de la colección “vistas” (y, si lo pide, crea el índice que sugiere la consola).</p></div></div>`; }
  }

  // Salud del catálogo (solo administrador): archivo aparte admin-salud.js
  async function saludRoute() {
    document.title = 'Salud del catálogo — Pelipe.online';
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    if (!isAdmin()) { app.innerHTML = '<div class="wrap"><div class="notice"><h2>Solo administrador</h2><p>Inicia sesión con la cuenta de administrador.</p></div></div>'; return; }
    loading();
    let raw = [];
    try { raw = await catalogRaw(true); } catch (e) { return failCloud(e); }
    saludPage(app, raw, { esc });
    respaldoAviso(app);
  }

  // Copia de seguridad (solo administrador): archivo aparte admin-respaldo.js
  async function respaldoRoute() {
    document.title = 'Copia de seguridad — Pelipe.online';
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    if (!isAdmin()) { app.innerHTML = '<div class="wrap"><div class="notice"><h2>Solo administrador</h2><p>Inicia sesión con la cuenta de administrador.</p></div></div>'; return; }
    respaldoPage(app, {
      peliculas: () => Cloud.listPeliculas(),
      editores: () => Cloud.listEditores(),
      reportes: () => Cloud.listReportes(),
      borradores: () => Cloud.listBorradores()
    }, { esc });
  }

  // Modo infantil: se activa con un PIN de 4 dígitos y solo se sale con ese PIN (vale para este navegador)
  const sha = async t => { try { const b = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('pelipe-ninos:' + t)); return [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join(''); } catch { return 'x' + t; } };
  function ninosPage() {
    document.title = 'Modo infantil — Pelipe.online';
    const on = kidsOn();
    app.innerHTML = `<div class="wrap"><h1>Modo infantil</h1>
      <p class="muted" style="max-width:62ch;margin:6px 0 16px">${on ? 'Está activado: solo se ven títulos aptos para menores y no se pueden pedir títulos. Escribe el PIN para salir.' : 'Solo muestra títulos de animación y familia (o los marcados como aptos) y oculta lo de adultos. Elige un PIN de 4 dígitos: sin él no se puede salir. Vale solo para este navegador.'}</p>
      <form id="kf" class="mailf"><input id="kp" type="password" inputmode="numeric" maxlength="4" pattern="\\d{4}" required placeholder="PIN de 4 dígitos" autocomplete="off"><button class="btn" type="submit">${on ? 'Salir del modo infantil' : 'Activar modo infantil'}</button></form>
      <p id="km" class="muted"></p></div>`;
    document.getElementById('kf').addEventListener('submit', async e => {
      e.preventDefault();
      const v = document.getElementById('kp').value.trim(), km = document.getElementById('km');
      if (!/^\d{4}$/.test(v)) { km.textContent = 'El PIN tiene 4 números.'; return; }
      const h = await sha(v);
      if (!on) { lsSet('pelipe:ninospin', h); lsSet('pelipe:ninos', '1'); toast('Modo infantil activado.'); }
      else { if (h !== lsGet('pelipe:ninospin')) { km.textContent = 'PIN incorrecto.'; return; } try { localStorage.removeItem('pelipe:ninos'); } catch { } toast('Modo infantil desactivado.'); }
      renderAcct();
      location.hash = '#/';
      route();
    });
  }

  // Panel › Solicitudes: agrupa a todas las personas que pidieron lo mismo
  function solicitudesHtml(sols, todo) {
    if (!sols) return '<section class="panel wide" id="sols"><h2>Solicitudes</h2><p class="muted">No se pudieron leer. Revisa que la regla «solicitudes» esté publicada en Firestore.</p></section>';
    const gr = new Map();
    sols.forEach(s => { const g = gr.get(s.k) || { ...s, ids: [], correos: [], hecha: true, ori: new Set() }; g.ids.push(s.id); if (s.correo && !g.correos.includes(s.correo)) g.correos.push(s.correo); if (!s.hecha) g.hecha = false; if (s.origen) g.ori.add(s.origen); gr.set(s.k, g); });
    const enCat = g => todo.find(p => (g.tmdb && p.tmdb && String(p.tmdb) === String(g.tmdb)) || (norm(p.titulo) === norm(g.titulo) && (!g.anio || !p.anio || Math.abs(Number(p.anio) - Number(g.anio)) <= 1)));
    const fila = g => {
      const ya = enCat(g), n = g.ids.length, tit = g.titulo + (g.anio ? ' (' + g.anio + ')' : '');
      const mail = g.correos.map(c => `<a href="mailto:${encodeURIComponent(c)}?subject=${encodeURIComponent('Ya está en Pelipe: ' + tit)}&body=${encodeURIComponent('¡Hola! ' + tit + ' ya está disponible en https://pelipe.online' + (ya ? '/#/ver/' + encodeURIComponent(ya.id) : ''))}">${esc(c)}</a>`).join(', ');
      return `<div class="rep">
        <div><b>${esc(tit)}</b> · ${g.tipo === 'tv' ? 'Serie' : g.tipo === 'movie' ? 'Película' : 'Escrita a mano'}${n > 1 ? ` <span class="chip">${n} personas</span>` : ''}${ya ? ` <a class="chip" href="#/ver/${encodeURIComponent(ya.id)}">✓ Ya está en Pelipe</a>` : ''}</div>
        <div class="muted" style="font-size:.82rem">${g.t ? esc(new Date(ms(g.t)).toLocaleString('es')) : ''}${g.ori.size ? ' · ' + esc([...g.ori].join(', ')) : ''}${g.tmdb ? ` · <a href="https://www.themoviedb.org/${g.tipo === 'tv' ? 'tv' : 'movie'}/${encodeURIComponent(g.tmdb)}" target="_blank" rel="noopener">Ver en TMDB</a>` : ''}${mail ? '<br>Avisar a: ' + mail : ''}</div>
        <button class="btn ghost sm" data-shecha="${g.hecha ? 0 : 1}" data-sids="${esc(g.ids.join(' '))}">${g.hecha ? 'Volver a pendientes' : '✓ Marcar como lista'}</button> <button class="btn ghost sm" data-sdel data-sids="${esc(g.ids.join(' '))}">Eliminar</button>
      </div>`;
    };
    const all = [...gr.values()], pen = all.filter(g => !g.hecha), hec = all.filter(g => g.hecha);
    return `<section class="panel wide" id="sols"><h2>Solicitudes (${pen.length})</h2>
      ${pen.map(fila).join('') || '<p class="muted">No hay solicitudes pendientes.</p>'}
      ${hec.length ? `<details style="margin-top:12px"><summary>Listas (${hec.length})</summary>${hec.map(fila).join('')}</details>` : ''}
    </section>`;
  }

  async function adminPage() {
    setNav('admin');
    if (!Cloud.enabled) { app.innerHTML = needCloud(); return; }
    if (!user) { app.innerHTML = `<div class="wrap"><h1>Publicar películas</h1>${note()}</div>`; return; }
    if (!canPublish()) { app.innerHTML = '<div class="wrap"><div class="notice"><h2>Sin permiso</h2><p>Tu cuenta no tiene permiso para publicar. Pídele acceso al administrador del sitio.</p></div></div>'; return; }
    loading();
    let list = [], drafts = [], team = [];
    try {
      list = await catalogRaw(true);
      if (isAdmin()) team = await Cloud.listEditores();
      else list = list.filter(p => p.por === user.email); // un editor solo gestiona lo suyo
    } catch (e) { toast('No se pudo leer el catálogo: ' + (e.code || e.message)); }
    try { drafts = (await Cloud.listBorradores(isAdmin() ? null : user.email)).sort((a, b) => (b.actualizado || 0) - (a.actualizado || 0)); } catch (e) { /* sin reglas de borradores */ }
    const seriesL = list.filter(isSerie); list = list.filter(p => !isSerie(p)); // las series tienen su propio formulario y lista
    const now = Date.now();
    const pubs = list.filter(p => !(p.publicarEn > now)), sched = list.filter(p => p.publicarEn > now).sort((a, b) => a.publicarEn - b.publicarEn);
    // Título fijado en el banner (solo administrador)
    const fijables = [...pubs, ...seriesL.filter(p => !(p.publicarEn > now))].sort((a, b) => String(a.titulo).localeCompare(String(b.titulo), 'es')), fijoA = fijadoDe(fijables);
    const etiFijo = p => `${p.titulo || ''}${p.anio ? ` (${p.anio})` : ''}${isSerie(p) ? ' · serie' : ''}`;
    let reps = [];
    try { reps = (await Cloud.listReportes(isAdmin() ? null : user.email)).sort((a, b) => ms(b.t) - ms(a.t)); } catch (e) { /* sin reglas de reportes: no se muestra el panel */ }
    let sols = null; // solicitudes de películas/series (solo administrador); null = no se pudieron leer
    if (isAdmin()) { try { sols = await Cloud.listSolicitudes(); } catch (e) { console.warn('Solicitudes:', e && (e.code || e.message)); } }
    const curDraft = editing ? drafts.find(x => x.id === editing) : null;
    const curPub = editing && !curDraft ? list.find(x => x.id === editing) : null;
    const curSerie = editing ? seriesL.find(x => x.id === editing) : null;
    const sinMap = sr => JSON.stringify(Object.fromEntries(epsOf(sr).flatMap(t => t.episodios.filter(e => e.sinopsis).map(e => [t.n + 'x' + e.n, e.sinopsis]))));
    const serieText = sr => [...epsOf(sr).flatMap(t => t.episodios.flatMap(e => serversOf(e).map(sv => ({ t: t.n, e: e.n, x: `${t.n}x${String(e.n).padStart(2, '0')} | ${e.titulo || ''} | ${sv.i || ''} | ${sv.u}${sv.n ? ' | ' + sv.n : ''}` })))), ...esperaOf(sr).filter(e => !e.auto).map(e => ({ t: e.t, e: e.n, x: `${e.t}x${String(e.n).padStart(2, '0')} | ${e.titulo}${e.estreno ? ' | ' + e.estreno : ''}` }))].sort((a, b) => a.t - b.t || a.e - b.e).map(l => l.x).join('\n');
    const cur = curDraft || curPub || null;
    const modoIni = curDraft ? 'borrador' : curPub && curPub.publicarEn > now ? 'programar' : 'ahora';
    const localDT = ms0 => { const d = new Date(ms0 - new Date(ms0).getTimezoneOffset() * 60000); return d.toISOString().slice(0, 16); };
    const v = k => esc(cur?.[k] ?? '');
    app.innerHTML = `<div class="wrap admin">
      <h1>Publicar películas y series <span class="chip" style="vertical-align:middle;font-size:.8rem">${isAdmin() ? 'Administrador' : 'Editor'}</span></h1>
      <p class="muted" style="max-width:70ch;margin:6px 0 20px">Publica solo obras tuyas, de dominio público, con licencia libre o con permiso escrito del titular.</p>
      <p class="muted" style="max-width:70ch;margin:-10px 0 20px;font-size:.85rem">Tú ves los cambios al instante. El público los ve cuando se actualiza el sitio (automático cada hora; ver README, “Actualizar el sitio”).</p>
      ${reps.length ? `<section class="panel wide" id="reps">
        <h2>Reportes de problemas (${reps.length})</h2>
        ${reps.map(r => `<div class="rep">
          <div><a href="#/ver/${encodeURIComponent(r.peli)}"><b>${esc(r.titulo)}</b></a> · ${esc(REPORTES[r.tipo] || r.tipo)}</div>
          ${r.detalle ? `<p>${esc(r.detalle)}</p>` : ''}
          <div class="muted" style="font-size:.8rem">${r.t ? esc(new Date(ms(r.t)).toLocaleString('es')) : ''}${r.seg ? ' · minuto ' + fmtT(r.seg) : ''}${r.fuente ? ' · ' + esc(r.fuente) : ''}<br>${esc(r.ua || '')}</div>
          <button class="btn ghost sm" data-rres="${esc(r.id)}">Marcar como resuelto</button>
        </div>`).join('')}
      </section>` : ''}
      ${isAdmin() ? `<section class="panel wide" id="bfijo">
        <h2>Banner del inicio</h2>
        ${fijoA ? `<p>Fijada en primer lugar: <b>${esc(fijoA.titulo)}</b>${fijoA.anio ? ' (' + esc(fijoA.anio) + ')' : ''} <button type="button" class="btn ghost sm" id="bfq">Quitar</button></p>` : '<p class="muted">No hay ningún título fijado: el banner rota como siempre.</p>'}
        <form class="newlist" id="bff"><input name="q" list="bfl" placeholder="Escribe el título de la película o serie…" autocomplete="off" required><button class="btn sm">${fijoA ? 'Cambiar' : 'Fijar'}</button></form>
        <datalist id="bfl">${fijables.map(p => `<option value="${esc(etiFijo(p))}"></option>`).join('')}</datalist>
        <p class="muted" style="font-size:.82rem;margin-top:10px">Ese título sale siempre de primero en el banner de la web y de la app; los demás siguen cambiando. «Subidas recientes» no cambia. El público lo ve cuando se actualiza el sitio.</p>
      </section>` : ''}
      ${isAdmin() ? solicitudesHtml(sols, [...list, ...seriesL]) : ''}
      ${hasTmdb() ? `<section class="panel wide">
        <h2>Autocompletar datos desde TMDB (opcional)</h2>
        <form class="newlist" id="ts"><input name="q" placeholder="Título de la película…"><button class="btn sm">Buscar</button></form>
        <div id="tres"></div>
        <p class="muted" style="font-size:.82rem;margin-top:10px">Solo rellena título, sinopsis, póster y tráiler. Tú pones el enlace del video y confirmas la licencia.</p>
      </section>` : ''}
      <form id="pf" class="panel wide pform" autocomplete="off">
        <h2>${cur ? 'Editar película' : 'Nueva película'}</h2>
        <label>Título *<input name="titulo" required maxlength="120" value="${v('titulo')}"></label>
        <div class="three">
          <label>Año<input name="anio" inputmode="numeric" maxlength="4" value="${v('anio')}"></label>
          <label>Duración (min)<input name="duracion" inputmode="numeric" maxlength="4" value="${v('duracion')}"></label>
          <label>Calificación (0–10)<input name="calificacion" inputmode="decimal" maxlength="4" value="${v('calificacion')}"></label>
        </div>
        <label>Créditos desde <small class="muted">p. ej. 1:36:20 (opcional): ahí salen las sugerencias y la trivia. Vacío = se detecta solo</small><input name="finaldesde" maxlength="10" placeholder="1:36:20" value="${esc(okFin(cur?.finalDesde) ? fmtT(okFin(cur.finalDesde)) : '')}"></label>
        <label>Género(s) <small class="muted">separados por coma; solo el primero cuenta: es la categoría única de la película</small><input name="generos" maxlength="120" value="${v('generos')}"></label>
        <label>Sinopsis<textarea name="sinopsis" rows="4" maxlength="1500">${v('sinopsis')}</textarea></label>
        <fieldset class="srvs"><legend>Servidores de video *</legend>
          <p class="muted" style="font-size:.84rem">Agrega uno o más servidores. Bajo el video se muestran en HD, cada uno con la bandera de su idioma. Enlaces: YouTube, Vimeo, Dailymotion, Google Drive, Streamable, Odysee, Rumble, Bunny, Cloudflare, Internet Archive, .mp4/.webm/.m3u8 o un sitio autorizado en config.js (https).</p>
          <div id="srvlist">${(cur && serversOf(cur).length ? serversOf(cur) : [{ q: 'HD', i: 'lat', n: '', u: '' }]).map(srvRow).join('')}</div>
          <button type="button" class="btn ghost sm" id="addsrv">＋ Agregar servidor</button>
        </fieldset>
        <label>Escenas eliminadas <small class="muted">opcional: enlace del video aparte con las escenas eliminadas. Si lo pones, sale el botón junto a los idiomas (web y app)</small><input name="escenas" type="url" value="${v('escenas')}"></label>
        <label>Escenas extras <small class="muted">opcional: enlace de un video con escenas extras o contenido adicional. Funciona igual que el anterior</small><input name="extras" type="url" value="${v('extras')}"></label>
        <label>Póster (enlace https a una imagen vertical) <small class="muted">si lo dejas vacío, se busca la portada oficial por título (TMDB)</small><input name="poster" type="url" value="${v('poster')}"></label>
        <label>Imagen de fondo para la portada <small class="muted">opcional, horizontal; vacío = también se busca en TMDB</small><input name="fondo" type="url" value="${v('fondo')}"></label>
        <label>Tráiler <small class="muted">opcional, enlace de YouTube o Vimeo</small><input name="trailer" type="url" value="${v('trailer')}"></label>
        <label>Licencia *<select name="licencia" required><option value="">Elige…</option>${Object.entries(LICENCIAS).map(([k, t]) => `<option value="${k}" ${cur?.licencia === k ? 'selected' : ''}>${t}</option>`).join('')}</select></label>
        <label>Créditos / atribución / enlace a la licencia<input name="creditos" maxlength="300" value="${v('creditos')}"></label>
        <label class="chk"><input type="checkbox" name="ok" required> <span>Confirmo que tengo los derechos para publicar esta película o que es de dominio público / licencia libre.</span></label>
        <fieldset class="when">
          <legend>¿Cuándo publicarla?</legend>
          <label class="chk"><input type="radio" name="modo" value="ahora" ${modoIni === 'ahora' ? 'checked' : ''}> <span>${curPub && modoIni === 'ahora' ? 'Publicada (visible ahora)' : 'Publicar ahora'}</span></label>
          <label class="chk"><input type="radio" name="modo" value="programar" ${modoIni === 'programar' ? 'checked' : ''}> <span>Programar una fecha y hora</span></label>
          <label id="cuandoBox" hidden>Fecha y hora <small class="muted">tu hora local; hasta entonces nadie más la ve</small><input type="datetime-local" name="cuando" value="${curPub && curPub.publicarEn > now ? localDT(curPub.publicarEn) : ''}"></label>
          <label class="chk"><input type="radio" name="modo" value="borrador" ${modoIni === 'borrador' ? 'checked' : ''}> <span>Guardar como borrador (solo tú la ves; puedes dejarla incompleta)</span></label>
        </fieldset>
        <div class="actions"><button class="btn">${cur ? 'Guardar cambios' : 'Publicar'}</button>${cur ? '<button type="button" class="btn ghost" id="cancel">Cancelar</button>' : ''}</div>
      </form>
      ${hasTmdb() ? `<section class="panel wide" id="tsp">
        <h2>Autocompletar serie desde TMDB (opcional)</h2>
        <form class="newlist" id="tss"><input name="q" placeholder="Título de la serie…"><button class="btn sm">Buscar</button></form>
        <div id="tsres"></div>
        <div class="pform"><label>Temporadas para generar la lista de episodios <small class="muted">vacío = todas; o escribe por ejemplo 2 o 1-3</small><input id="tsn" maxlength="30" placeholder="todas" autocomplete="off"></label></div>
        <p class="muted" style="font-size:.82rem;margin-top:10px">Rellena título, año, calificación, géneros, sinopsis, póster y fondo, y deja los episodios con sus títulos listos (una línea por episodio, sin enlace). Tú agregas el enlace del video de cada línea y confirmas la licencia.</p>
      </section>` : ''}
      <form id="sf" class="panel wide pform" autocomplete="off">
        <h2>${curSerie ? 'Editar serie' : 'Nueva serie'}</h2>
        <label>Título *<input name="titulo" required maxlength="120" value="${esc(curSerie?.titulo ?? '')}"></label>
        <div class="three">
          <label>Año de estreno<input name="anio" inputmode="numeric" maxlength="4" value="${esc(curSerie?.anio ?? '')}"></label>
          <label>Calificación (0–10)<input name="calificacion" inputmode="decimal" maxlength="4" value="${esc(curSerie?.calificacion ?? '')}"></label>
        </div>
        <label>Género(s) <small class="muted">separados por coma; solo el primero cuenta: es la categoría de la serie</small><input name="generos" maxlength="120" value="${esc(curSerie?.generos ?? '')}"></label>
        <label>Sinopsis<textarea name="sinopsis" rows="4" maxlength="1500">${esc(curSerie?.sinopsis ?? '')}</textarea></label>
        <input type="hidden" name="epsin" value="${esc(curSerie ? sinMap(curSerie) : '{}')}">
        <label>Episodios * <small class="muted">una línea por servidor: <b>TEMPORADAxEPISODIO | Título | idioma | enlace</b>. Idioma: <b>lat</b> (Latino), <b>es</b> (Castellano), <b>ensub</b> (English sub. español), <b>fr</b> (Francés), <b>it</b> (Italiano), <b>de</b> (Alemán), <b>pl</b> (Polaco), <b>pt</b> (Portugués), <b>ja</b> (Japonés), <b>zh</b> (Chino), <b>th</b> (Tailandés), <b>ko</b> (Coreano) o vacío. Para ofrecer varios idiomas del mismo episodio, repite la línea con otro idioma. Opcional: un 5.º campo con el nombre del servidor. <b>¿Aún no sale?</b> Escribe <b>1x11 | Título | 2027-01-08</b> (con la fecha de estreno) o solo <b>1x11 | En espera…</b>: se verá como aviso y la serie saldrá en «Series en emisión». Con «Autocompletar serie desde TMDB» se agregan solos.</small><textarea name="episodios" rows="10" required spellcheck="false" placeholder="1x01 | Piloto | lat | https://…/ep1-latino.mp4&#10;1x01 | Pilot | en | https://…/ep1-en.mp4&#10;1x02 | Segundo episodio | lat | https://…/ep2.mp4">${esc(curSerie ? serieText(curSerie) : '')}</textarea></label>
        <div class="three">
          <label>Intro <small class="muted">inicio-fin, p. ej. 0:35-1:30 (opcional): muestra «Saltar intro»</small><input name="intro" maxlength="20" placeholder="0:35-1:30" value="${esc(fmtIntro(curSerie?.intro))}"></label>
          <label>Créditos desde <small class="muted">p. ej. 41:20 (opcional): ahí sale el siguiente episodio</small><input name="finaldesde" maxlength="10" placeholder="41:20" value="${esc(okFin(curSerie?.finalDesde) ? fmtT(okFin(curSerie.finalDesde)) : '')}"></label>
        </div>
        <label>Tiempos distintos en episodios sueltos <small class="muted">opcional, una línea por episodio: <b>TEMPORADAxEPISODIO | intro | créditos</b>, p. ej. <b>1x05 | 0:20-1:10 | 40:00</b> (deja vacío el que no cambie)</small><textarea name="marcas" rows="3" spellcheck="false" placeholder="1x05 | 0:20-1:10 | 40:00">${esc(curSerie ? epsOf(curSerie).flatMap(t => t.episodios.filter(e => okIntro(e.intro) || okFin(e.finalDesde)).map(e => `${t.n}x${String(e.n).padStart(2, '0')} | ${fmtIntro(e.intro)} | ${okFin(e.finalDesde) ? fmtT(okFin(e.finalDesde)) : ''}`)).join('\n') : '')}</textarea></label>
        <label>Póster (enlace https a una imagen vertical) <small class="muted">si lo dejas vacío, se busca por título en TMDB</small><input name="poster" type="url" value="${esc(curSerie?.poster ?? '')}"></label>
        <label>Imagen de fondo para la portada <small class="muted">opcional, horizontal</small><input name="fondo" type="url" value="${esc(curSerie?.fondo ?? '')}"></label>
        <label>Tráiler <small class="muted">opcional, enlace de YouTube o Vimeo; vacío = se usa el de TMDB si existe</small><input name="trailer" type="url" value="${esc(curSerie?.trailer ?? '')}"></label>
        <label>Licencia *<select name="licencia" required><option value="">Elige…</option>${Object.entries(LICENCIAS).map(([k, t]) => `<option value="${k}" ${curSerie?.licencia === k ? 'selected' : ''}>${t}</option>`).join('')}</select></label>
        <label>Créditos / atribución / enlace a la licencia<input name="creditos" maxlength="300" value="${esc(curSerie?.creditos ?? '')}"></label>
        <label class="chk"><input type="checkbox" name="ok" required> <span>Confirmo que tengo los derechos para publicar esta serie o que es de dominio público / licencia libre.</span></label>
        <div class="actions"><button class="btn">${curSerie ? 'Guardar cambios' : 'Publicar serie'}</button>${curSerie ? '<button type="button" class="btn ghost" id="scancel">Cancelar</button>' : ''}</div>
      </form>
      ${(() => {
        const row = (p, k) => `<div class="arow"><a href="#/${k === 'draft' ? 'vista' : 'ver'}/${encodeURIComponent(p.id)}"><b>${esc(p.titulo || '(sin título)')}</b></a><span class="muted">${k === 'sched' ? ic('reloj') + ' ' + esc(new Date(p.publicarEn).toLocaleString('es', { dateStyle: 'medium', timeStyle: 'short' })) : k === 'draft' ? 'Borrador' : esc(LICENCIAS[p.licencia] || '')}${isAdmin() && p.por ? ' · ' + esc(p.por) : ''}</span>${k !== 'pub' ? `<button class="btn ghost sm" data-now="${esc(p.id)}" data-k="${k}">Publicar ahora</button>` : ''}<button class="btn ghost sm" data-edit="${esc(p.id)}">Editar</button><button class="btn ghost sm" data-del="${esc(p.id)}" data-k="${k}">Eliminar</button></div>`;
        return `<h2 style="margin-top:28px">Publicadas (${pubs.length})</h2><div class="adminlist" id="lpub">${pubs.map(p => row(p, 'pub')).join('') || '<p class="muted">Aún no hay nada.</p>'}</div>
        <h2 style="margin-top:24px">Series (${seriesL.length})</h2><div class="adminlist" id="lser">${seriesL.map(p => `<div class="arow"><a href="#/ver/${encodeURIComponent(p.id)}"><b>${esc(p.titulo || '(sin título)')}</b></a><span class="muted">${epsOf(p).length} temp. · ${countEps(p)} ep. · ${esc(LICENCIAS[p.licencia] || '')}${isAdmin() && p.por ? ' · ' + esc(p.por) : ''}</span><button class="btn ghost sm" data-edit="${esc(p.id)}">Editar</button><button class="btn ghost sm" data-del="${esc(p.id)}" data-k="pub">Eliminar</button></div>`).join('') || '<p class="muted">Aún no hay series.</p>'}</div>
        ${sched.length ? `<h2 style="margin-top:24px">Programadas (${sched.length})</h2><div class="adminlist" id="lsched">${sched.map(p => row(p, 'sched')).join('')}</div>` : ''}
        ${drafts.length ? `<h2 style="margin-top:24px">Borradores (${drafts.length})</h2><div class="adminlist" id="ldraft">${drafts.map(p => row(p, 'draft')).join('')}</div>` : ''}`;
      })()}
      <section class="panel wide" id="bkp" style="margin-top:28px">
        <h2>Copia de seguridad</h2>
        <p class="muted" style="font-size:.88rem">Descarga ${isAdmin() ? 'todas las películas, los borradores y el equipo' : 'tus películas y borradores'} en un archivo .json. No incluye las reacciones, las favoritas de las personas, los reportes ni los videos. <span id="bklast"></span></p>
        <div class="actions"><button type="button" class="btn ghost" id="bk">${ic('bajar')} Descargar copia</button>${isAdmin() ? '<button type="button" class="btn ghost" id="bkr">' + ic('subir') + ' Restaurar desde un archivo…</button><input type="file" id="bkfile" accept=".json,application/json" hidden>' : ''}</div>
      </section>
      ${isAdmin() ? teamHtml(team) : ''}
    </div>`;

    const solBox = document.getElementById('sols');
    if (solBox) solBox.addEventListener('click', async e => {
      const b = e.target.closest('button[data-sids]');
      if (!b) return;
      const del = 'sdel' in b.dataset, ids = b.dataset.sids.split(' ');
      if (del && !confirm('¿Eliminar esta solicitud?')) return;
      b.disabled = true;
      try {
        await Promise.all(ids.map(id => del ? Cloud.deleteSolicitud(id) : Cloud.setSolicitudHecha(id, b.dataset.shecha === '1')));
        ids.forEach(id => { const i = sols.findIndex(s => s.id === id); if (i >= 0) { if (del) sols.splice(i, 1); else sols[i].hecha = b.dataset.shecha === '1'; } });
        const t = document.createElement('div'); t.innerHTML = solicitudesHtml(sols, [...list, ...seriesL]); solBox.innerHTML = t.firstElementChild.innerHTML; // sin recargar el panel: no se pierde lo que estés escribiendo
      } catch (err) { b.disabled = false; toast('No se pudo guardar: ' + (err.code || err.message)); }
    });

    const fijar = async p => { // p = null: quitar
      try {
        if (p) await Cloud.setFijado(p.id, Date.now());
        for (const x of [...list, ...seriesL]) if (x.fijado && (!p || x.id !== p.id)) await Cloud.setFijado(x.id, 0); // solo uno a la vez
        bust(); toast(p ? `«${p.titulo}» quedó fijada en el banner.` : 'Se quitó del banner.'); adminPage();
      } catch (err) { toast('No se pudo guardar: ' + (err.code || err.message)); }
    };
    const bff = document.getElementById('bff');
    if (bff) {
      bff.addEventListener('submit', e => {
        e.preventDefault();
        const q = norm(bff.elements.q.value).trim(), ex = fijables.filter(p => norm(etiFijo(p)) === q || norm(p.titulo) === q), va = ex.length ? ex : fijables.filter(p => norm(etiFijo(p)).includes(q));
        if (!q || !va.length) return toast('No encontré ese título entre los publicados.');
        if (va.length > 1) return toast(`Hay ${va.length} títulos parecidos: elige uno de la lista.`);
        fijar(va[0]);
      });
      const bfq = document.getElementById('bfq'); if (bfq) bfq.onclick = () => fijar(null);
    }

    const f = document.getElementById('pf');
    const NOMBRES = { youtube: 'YouTube', vimeo: 'Vimeo', archive: 'Internet Archive', file: 'archivo de video', hls: 'streaming HLS' };
    const list_ = document.getElementById('srvlist');
    const updRow = row => {
      const val = row.querySelector('.su').value.trim(), s = val ? parseSource(val) : null;
      row.querySelector('.sinfo').textContent = !val ? '' : s ? '✓ Detectado: ' + (s.tipo === 'embed' ? 'reproductor de ' + s.host : NOMBRES[s.tipo]) : '✗ Enlace no reconocido. Debe ser https y de un sitio compatible o autorizado en config.js (EMBED_HOSTS).';
    };
    list_.addEventListener('input', e => { const row = e.target.closest('.srow'); if (row) updRow(row); });
    list_.addEventListener('click', e => {
      const b = e.target.closest('.srow-rm'); if (!b) return;
      const rows = list_.querySelectorAll('.srow');
      if (rows.length > 1) b.closest('.srow').remove(); else { const r = rows[0]; r.querySelector('.su').value = ''; r.querySelector('.sn').value = ''; updRow(r); }
    });
    document.getElementById('addsrv').onclick = () => {
      if (list_.querySelectorAll('.srow').length >= 12) return toast('Máximo 12 servidores por película.');
      const last = list_.querySelector('.srow:last-child');
      list_.insertAdjacentHTML('beforeend', srvRow({ q: 'HD', i: last ? last.querySelector('.si').value : 'lat', n: '', u: '' }));
      list_.querySelector('.srow:last-child .su').focus();
    };
    list_.querySelectorAll('.srow').forEach(updRow);
    const set = (n, val) => { f.elements[n].value = val ?? ''; };

    // Modo de publicación: ahora / programada / borrador (el borrador puede quedar incompleto)
    const applyModo = () => {
      const m = f.elements.modo.value, bor = m === 'borrador';
      for (const n of ['licencia', 'ok']) f.elements[n].required = !bor;
      f.elements.cuando.required = m === 'programar';
      document.getElementById('cuandoBox').hidden = m !== 'programar';
      f.querySelector('.actions .btn').textContent = bor ? 'Guardar borrador' : m === 'programar' ? 'Programar' : curPub && modoIni === 'ahora' ? 'Guardar cambios' : 'Publicar';
    };
    f.querySelectorAll('[name=modo]').forEach(r => { r.onchange = applyModo; });
    applyModo();

    f.addEventListener('submit', async e => {
      e.preventDefault();
      const g = n => f.elements[n].value.trim();
      const modo = f.elements.modo.value, bor = modo === 'borrador';
      const rows = [...list_.querySelectorAll('.srow')].map(r => ({ q: 'HD', i: r.querySelector('.si').value, n: r.querySelector('.sn').value.trim().slice(0, 30), u: r.querySelector('.su').value.trim() })).filter(x => x.u);
      if (!bor && !rows.length) return toast('Agrega al menos un servidor con el enlace del video.');
      if (rows.some(x => !parseSource(x.u))) return toast('Hay un enlace de video no compatible. Usa YouTube, Vimeo, Dailymotion, Google Drive, Streamable, Odysee, Rumble, Bunny, Cloudflare Stream, Internet Archive, un .mp4/.webm/.m3u8, o autoriza tu sitio en config.js (EMBED_HOSTS).');
      const sorted = serversOf({ servidores: rows });
      const mainUrl = sorted[0] ? sorted[0].u : '';
      const calidades = ['HD'];
      for (const x of PLUS) if (g(x.k) && !parseSource(g(x.k))) return toast(`El enlace de «${x.n}» no es compatible.`);
      if (!bor && !g('licencia')) return toast('Elige la licencia.');
      let when = 0;
      if (modo === 'programar') { when = new Date(g('cuando')).getTime(); if (!(when > Date.now() + 60000)) return toast('Elige una fecha y hora futuras para programar.'); }
      for (const [n, t] of [['poster', 'El póster'], ['fondo', 'La imagen de fondo']]) if (g(n) && !httpsUrl(g(n))) return toast(t + ' debe ser un enlace https.');
      if (g('trailer')) { const s = parseSource(g('trailer')); if (!s || !['youtube', 'vimeo'].includes(s.tipo)) return toast('El tráiler debe ser un enlace de YouTube o Vimeo.'); }
      if (!bor && ['cc', 'permiso'].includes(g('licencia')) && !g('creditos')) return toast('Indica los créditos o el enlace de la licencia.');
      const cal = g('calificacion').replace(',', '.');
      if (cal && !(Number(cal) >= 0 && Number(cal) <= 10)) return toast('La calificación va de 0 a 10.');
      // Sin imágenes: 1.º la portada oficial buscada en TMDB por título (y año); 2.º la miniatura del video (YouTube / Internet Archive)
      if (!g('poster') && !g('fondo')) {
        let t = hasTmdb() && g('titulo') ? await tmdbArt(g('titulo'), g('anio')) : null;
        if (t) toast(`Portada oficial tomada de TMDB: “${t.nombre}”. Si no es la película correcta, cámbiala editando.`);
        else if (mainUrl) { t = await autoThumb(mainUrl); if (t.poster || t.fondo) toast('No se halló la portada oficial; se usó la miniatura del video.'); }
        if (t && (t.poster || t.fondo)) { f.elements.poster.value = t.poster || ''; f.elements.fondo.value = t.fondo || ''; }
      }
      const id = editing || 'p' + Date.now().toString(36);
      const finP = g('finaldesde') ? parseT(g('finaldesde')) : 0;
      if (g('finaldesde') && !(finP > 0)) return toast('«Créditos desde» va como horas:minutos:segundos, p. ej. 1:36:20.');
      const d = { ...(finP > 0 ? { finalDesde: finP } : {}), ...(cur?.fijado && !bor ? { fijado: cur.fijado } : {}), ...Object.fromEntries(PLUS.filter(x => g(x.k)).map(x => [x.k, g(x.k)])), subtitulos: cur?.subtitulos || [], versiones: cur?.versiones || [], audioNombre: cur?.audioNombre || '', calificacion: cal ? Number(Number(cal).toFixed(1)) : '', titulo: g('titulo'), anio: g('anio'), duracion: g('duracion'), generos: g('generos'), calidad: calidades[0] || '', calidades, servidores: rows, sinopsis: g('sinopsis'), poster: g('poster'), fondo: g('fondo'), trailer: g('trailer'), url: mainUrl, licencia: g('licencia'), creditos: g('creditos'), creado: modo === 'programar' ? when : (cur && (bor || (curPub && !(curPub.publicarEn > Date.now())))) ? (cur.creado || Date.now()) : Date.now(), publicarEn: when, actualizado: Date.now(), por: cur?.por || user.email };
      try {
        if (bor) { await Cloud.saveBorrador(id, d); if (curPub) await Cloud.deletePelicula(id); }
        else { await Cloud.savePelicula(id, d); if (curDraft) await Cloud.deleteBorrador(id); }
        bust(); editing = null; toast(bor ? 'Borrador guardado.' : modo === 'programar' ? 'Película programada.' : 'Película publicada.'); adminPage();
      }
      catch (err) { toast('No se pudo guardar: ' + (err.code || err.message)); }
    });

    // ---- Series: formulario ----
    const sf = document.getElementById('sf');
    const LANG = { lat: 'lat', latino: 'lat', es: 'es', castellano: 'es', espanol: 'es', españa: 'es', en: 'en', english: 'en', ingles: 'en', ensub: 'ensub', sub: 'ensub', subtitulado: 'ensub', fr: 'fr', frances: 'fr', francés: 'fr', french: 'fr', it: 'it', italiano: 'it', italian: 'it', de: 'de', aleman: 'de', alemán: 'de', german: 'de', pl: 'pl', polaco: 'pl', polish: 'pl', pt: 'pt', portugues: 'pt', portugués: 'pt', portuguese: 'pt', ja: 'ja', japones: 'ja', japonés: 'ja', japanese: 'ja', zh: 'zh', chino: 'zh', chinese: 'zh', th: 'th', tailandes: 'th', tailandés: 'th', thai: 'th', thailandes: 'th', ko: 'ko', coreano: 'ko', corea: 'ko', korean: 'ko', '': '' };
    // Fecha de estreno: 2027-01-08 o 08/01/2027 (día/mes/año) → 2027-01-08; '' si no es una fecha real
    const fechaDe = s => {
      const a = String(s || '').match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/), b = String(s || '').match(/^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$/);
      const [y, m, d] = a ? [a[1], a[2], a[3]] : b ? [b[3], b[2], b[1]] : [];
      if (!y) return '';
      const x = new Date(Date.UTC(+y, +m - 1, +d));
      return x.getUTCMonth() === +m - 1 && x.getUTCDate() === +d ? x.toISOString().slice(0, 10) : '';
    };
    const parseEps = txt => {
      const temps = new Map(), errs = [];
      txt.split(/\n/).map(l => l.trim()).filter(Boolean).forEach((line, i) => {
        const c = line.split('|').map(x => x.trim());
        const m = (c[0] || '').match(/^(?:s|t)?\s*(\d{1,2})\s*[xe]\s*(\d{1,3})$/i);
        const fe = c.length === 3 ? fechaDe(c[2]) : '';
        if (m && c.length === 3 && !fe) return errs.push(`Línea ${i + 1}: la fecha de estreno va como 2027-01-08 o 08/01/2027.`);
        if (m && (c.length === 2 || fe)) { // sin idioma ni enlace: episodio anunciado, aún en espera (con o sin fecha de estreno)
          const T = Number(m[1]), E = Number(m[2]);
          if (!temps.has(T)) temps.set(T, new Map());
          if (!temps.get(T).has(E)) temps.get(T).set(E, { n: E, titulo: c[1], servidores: [], espera: true, ...(fe ? { estreno: fe } : {}) });
          return;
        }
        if (!m || c.length < 4) return errs.push(`Línea ${i + 1}: usa “1x01 | Título | idioma | enlace”.`);
        const lang = LANG[norm(c[2])];
        if (lang === undefined) return errs.push(`Línea ${i + 1}: idioma no válido (usa lat, es, en, ensub, fr, it, de, pl, pt, ja, zh, th, ko o déjalo vacío).`);
        if (!parseSource(c[3])) return errs.push(`Línea ${i + 1}: enlace de video no válido o no compatible (debe ser https).`);
        const T = Number(m[1]), E = Number(m[2]);
        if (!temps.has(T)) temps.set(T, new Map());
        const eps = temps.get(T);
        if (!eps.has(E)) eps.set(E, { n: E, titulo: c[1], servidores: [] });
        const ep = eps.get(E);
        if (ep.espera) { delete ep.espera; delete ep.estreno; ep.titulo = c[1]; } // ya llegó el enlace
        if (c[1] && !ep.titulo) ep.titulo = c[1];
        // Opcional: 6.ª columna = sinopsis del episodio, 7.ª = imagen (https) del episodio
        if (c[5] && !ep.sinopsis) ep.sinopsis = c[5].slice(0, 400);
        if (c[6] && /^https:\/\//i.test(c[6]) && !ep.img) ep.img = c[6];
        ep.servidores.push({ q: 'HD', i: lang, n: c[4] || '', u: c[3] });
      });
      return { errs, temporadas: [...temps.entries()].sort((a, b) => a[0] - b[0]).map(([n, eps]) => ({ n, episodios: [...eps.values()].sort((a, b) => a.n - b.n) })) };
    };
    if (sf) {
      const sc = document.getElementById('scancel');
      if (sc) sc.onclick = () => { editing = null; adminPage(); };
      sf.addEventListener('submit', async e => {
        e.preventDefault();
        const btn = sf.querySelector('button.btn');
        btn.disabled = true;
        try {
          const g = n => sf.elements[n].value.trim();
          if (!g('titulo')) return toast('Falta el título.');
          if (!g('licencia')) return toast('Elige la licencia.');
          if (['cc', 'permiso'].includes(g('licencia')) && !g('creditos')) return toast('Indica los créditos o el enlace de la licencia.');
          for (const [n, t] of [['poster', 'El póster'], ['fondo', 'La imagen de fondo']]) if (g(n) && !httpsUrl(g(n))) return toast(t + ' debe ser un enlace https.');
          const cal = g('calificacion').replace(',', '.');
          if (cal && !(Number(cal) >= 0 && Number(cal) <= 10)) return toast('La calificación va de 0 a 10.');
          const { errs, temporadas } = parseEps(g('episodios'));
          if (errs.length) return toast(errs[0]);
          let sin = {}; try { sin = JSON.parse(sf.elements.epsin.value || '{}') || {}; } catch { }
          temporadas.forEach(t => t.episodios.forEach(e => { const x = String(sin[t.n + 'x' + e.n] || '').trim(); if (x && !e.sinopsis) e.sinopsis = x.slice(0, 400); }));
          // Episodios con el título vacío (p. ej. pegados desde el script): se completan solos con el nombre oficial de TMDB. Los que ya tienen título no se tocan.
          let nTit = 0, sinTmdb = false;
          const sinTit = e => !e.titulo || /^episodio\s*\d+$/i.test(e.titulo);
          const faltan = temporadas.filter(t => t.episodios.some(sinTit));
          if (faltan.length && hasTmdb()) {
            try {
              const y = /^\d{4}$/.test(g('anio')) ? g('anio') : '', t0 = norm(g('titulo'));
              let rs = (await tmdb('/search/tv', { query: g('titulo'), include_adult: 'false', first_air_date_year: y })).results || [];
              if (!rs.length && y) rs = (await tmdb('/search/tv', { query: g('titulo'), include_adult: 'false' })).results || [];
              const m = rs.find(r => norm(r.name) === t0 || norm(r.original_name) === t0) || rs.find(r => norm(r.name).includes(t0) || t0.includes(norm(r.name)));
              if (m) {
                const seas = await Promise.all(faltan.map(t => tmdbSeason(m.id, t.n)));
                seas.forEach((ts, i) => ts && emparejar(faltan[i].episodios, ts.episodes || []).forEach((x, n) => {
                  const e = faltan[i].episodios.find(z => z.n === n);
                  if (!e || !x) return;
                  const nm = String(x.name || '').replace(/\|/g, '-').trim();
                  if (sinTit(e) && nm && !/^episod[io]\s*\d+$/i.test(nm)) { e.titulo = nm; nTit++; }
                  if (!e.sinopsis && x.overview && !x._en) { e.sinopsis = String(x.overview).replace(/\s+/g, ' ').trim().slice(0, 400); sinTmdb = true; }
                }));
              } else toast('No encontré esta serie en TMDB para completar los nombres; quedaron como los escribiste.');
            } catch { /* sin conexión con TMDB: se guarda igual, sin nombres */ }
          }
          // Al editar, lo que no está en el cuadro de texto (miniatura manual del episodio, tiempos por temporada) se conserva
          if (curSerie && Array.isArray(curSerie.temporadas)) {
            temporadas.forEach(t => {
              const ot = curSerie.temporadas.find(x => Number(x.n) === t.n);
              if (!ot) return;
              if (ot.intro !== undefined) t.intro = ot.intro;
              if (ot.finalDesde !== undefined) t.finalDesde = ot.finalDesde;
              t.episodios.forEach(e => {
                const oe = (Array.isArray(ot.episodios) ? ot.episodios : []).find(x => Number(x.n) === e.n);
                if (!oe) return;
                if (oe.img && !e.img) e.img = oe.img;
                if (oe.miniatura) e.miniatura = oe.miniatura;
              });
            });
          }
          const conVideo = temporadas.flatMap(t => t.episodios).find(e => e.servidores.length);
          if (!conVideo) return toast('Agrega al menos un episodio con enlace.');
          const intro = g('intro') ? parseIntro(g('intro')) : null;
          if (g('intro') && !intro) return toast('El intro va como inicio-fin, p. ej. 0:35-1:30.');
          const finD = g('finaldesde') ? parseT(g('finaldesde')) : NaN;
          if (g('finaldesde') && !(finD > 0)) return toast('«Créditos desde» va como minutos:segundos, p. ej. 41:20.');
          for (const [i, line] of g('marcas').split('\n').map(l => l.trim()).filter(Boolean).entries()) {
            const c = line.split('|').map(x => x.trim());
            const m = (c[0] || '').match(/^(?:s|t)?\s*(\d{1,2})\s*[xe]\s*(\d{1,3})$/i);
            const epx = m && (temporadas.find(t => t.n === Number(m[1])) || { episodios: [] }).episodios.find(e => e.n === Number(m[2]));
            if (!epx) return toast(`Tiempos sueltos, línea ${i + 1}: usa “1x05 | 0:20-1:10 | 40:00” con un episodio que exista.`);
            const ii = c[1] ? parseIntro(c[1]) : null, ff = c[2] ? parseT(c[2]) : NaN;
            if ((c[1] && !ii) || (c[2] && !(ff > 0))) return toast(`Tiempos sueltos, línea ${i + 1}: revisa los tiempos (0:35-1:30 y 41:20).`);
            if (ii) epx.intro = ii;
            if (ff > 0) epx.finalDesde = ff;
          }
          if (g('trailer')) { const s = parseSource(g('trailer')); if (!s || !['youtube', 'vimeo'].includes(s.tipo)) return toast('El tráiler debe ser un enlace de YouTube o Vimeo.'); }
          if (!g('poster') && !g('fondo') && hasTmdb()) {
            const t = await tmdbArt(g('titulo'), g('anio'), true);
            if (t) { sf.elements.poster.value = t.poster || ''; sf.elements.fondo.value = t.fondo || ''; toast(`Portada oficial tomada de TMDB: “${t.nombre}”. Si no es la serie correcta, cámbiala editando.`); }
          }
          const id = curSerie ? curSerie.id : 's' + Date.now().toString(36);
          const d = { tipo: 'serie', titulo: g('titulo'), anio: g('anio'), calificacion: cal ? Number(Number(cal).toFixed(1)) : '', generos: g('generos'), sinopsis: g('sinopsis'), poster: g('poster'), fondo: g('fondo'), trailer: g('trailer'), licencia: g('licencia'), creditos: g('creditos'), ...(intro ? { intro } : {}), ...(finD > 0 ? { finalDesde: finD } : {}), ...(curSerie?.fijado ? { fijado: curSerie.fijado } : {}), temporadas, calidad: 'HD', calidades: ['HD'], url: conVideo.servidores[0].u, creado: curSerie ? (curSerie.creado || Date.now()) : Date.now(), publicarEn: 0, actualizado: Date.now(), por: curSerie?.por || user.email };
          await Cloud.savePelicula(id, d);
          bust(); editing = null; toast((curSerie ? 'Serie actualizada.' : 'Serie publicada.') + (nTit ? ` Completé el nombre de ${nTit} episodio(s) con TMDB.` : '')); adminPage();
        } catch (err) { toast('No se pudo guardar: ' + (err.code || err.message)); }
        finally { btn.disabled = false; }
      });
    }

    app.querySelectorAll('.adminlist').forEach(box => box.addEventListener('click', async e => {
      const b = e.target.closest('button');
      if (!b) return;
      if (b.dataset.edit) { editing = b.dataset.edit; adminPage(); window.scrollTo(0, 0); }
      else if (b.dataset.now) {
        const draftK = b.dataset.k === 'draft', src = (draftK ? drafts : list).find(x => x.id === b.dataset.now);
        if (!src) return;
        if (draftK && (!parseSource(src.url) || !src.licencia)) return toast('Antes de publicar, edita el borrador: falta un enlace de video válido o la licencia.');
        if (draftK && !confirm('¿Confirmas que tienes los derechos para publicar esta película o que es de dominio público / licencia libre?')) return;
        const d = { ...src, publicarEn: 0, creado: Date.now(), actualizado: Date.now() };
        delete d.id;
        try { await Cloud.savePelicula(src.id, d); if (draftK) await Cloud.deleteBorrador(src.id); bust(); toast('Publicada.'); adminPage(); }
        catch (err) { toast('No se pudo publicar: ' + (err.code || err.message)); }
      }
      else if (b.dataset.del && confirm(b.dataset.k === 'draft' ? '¿Eliminar este borrador?' : '¿Eliminar esta película del catálogo?')) {
        try { if (b.dataset.k === 'draft') await Cloud.deleteBorrador(b.dataset.del); else await Cloud.deletePelicula(b.dataset.del); bust(); toast('Eliminada.'); adminPage(); }
        catch (err) { toast('No se pudo eliminar: ' + (err.code || err.message)); }
      }
    }));

    // Copia de seguridad (descargar) y restauración (solo administrador)
    const BK = ['titulo', 'anio', 'duracion', 'calificacion', 'generos', 'calidad', 'calidades', 'servidores', 'sinopsis', 'poster', 'fondo', 'trailer', 'url', 'licencia', 'creditos', 'creado', 'actualizado', 'por', 'subtitulos', 'versiones', 'audioNombre', 'publicarEn', 'tipo', 'temporadas', 'intro', 'finalDesde', 'fijado', 'escenas', 'extras'];
    const pick = x => { const o = {}; for (const k of BK) if (x[k] !== undefined) o[k] = x[k]; return o; };
    const bkLast = () => { const t = Number(lsGet(LS_BK)); document.getElementById('bklast').textContent = t ? `Última copia: hace ${Math.max(0, Math.floor((Date.now() - t) / 864e5))} día(s).` : 'Aún no has descargado ninguna copia.'; };
    bkLast();
    document.getElementById('bk').onclick = () => {
      const out = { app: 'pelipe', version: 1, exportado: new Date().toISOString(), peliculas: [...list, ...seriesL].map(p => ({ id: p.id, ...pick(p) })), borradores: drafts.map(p => ({ id: p.id, ...pick(p) })), editores: isAdmin() ? team.map(t => ({ id: t.id, email: t.email || t.id, por: t.por || '' })) : [] };
      const a = document.createElement('a');
      a.href = URL.createObjectURL(new Blob([JSON.stringify(out, null, 2)], { type: 'application/json' }));
      a.download = `pelipe-copia-${new Date().toISOString().slice(0, 10)}.json`;
      document.body.appendChild(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(a.href), 5000);
      lsSet(LS_BK, String(Date.now())); bkLast();
    };
    const bkf = document.getElementById('bkfile');
    if (bkf) {
      document.getElementById('bkr').onclick = () => bkf.click();
      bkf.onchange = async () => {
        const file = bkf.files[0];
        bkf.value = '';
        if (!file) return;
        let j;
        try { j = JSON.parse(await file.text()); } catch { return toast('El archivo no es una copia válida.'); }
        if (!j || j.app !== 'pelipe' || !Array.isArray(j.peliculas)) return toast('El archivo no es una copia de Pelipe.');
        const okId = x => x && /^[\w-]{1,60}$/.test(String(x.id || '')) && typeof x.titulo === 'string';
        const P = j.peliculas.filter(okId), B = (Array.isArray(j.borradores) ? j.borradores : []).filter(okId);
        const E = (Array.isArray(j.editores) ? j.editores : []).map(x => String((x && (x.email || x.id)) || '').toLowerCase()).filter(m => /^[^\s@/]+@[^\s@/]+\.[^\s@/]+$/.test(m));
        if (!confirm(`Restaurar ${P.length} película(s), ${B.length} borrador(es) y ${E.length} editor(es)?\nSi ya existen con el mismo ID, se reemplazan.`)) return;
        let n = 0;
        try {
          for (const x of P) { await Cloud.savePelicula(String(x.id), pick(x)); n++; }
          for (const x of B) { await Cloud.saveBorrador(String(x.id), pick(x)); n++; }
          for (const m of E) { await Cloud.addEditor(m, user.email); n++; }
        } catch (err) { toast(`Se restauraron ${n} elemento(s) y luego falló: ${err.code || err.message}`); bust(); adminPage(); return; }
        bust(); toast(`Copia restaurada (${n} elementos).`); adminPage();
      };
    }
    const repsEl = document.getElementById('reps');
    if (repsEl) repsEl.addEventListener('click', async e => {
      const b = e.target.closest('[data-rres]');
      if (!b) return;
      try { await Cloud.deleteReporte(b.dataset.rres); toast('Reporte resuelto.'); adminPage(); }
      catch (err) { toast('No se pudo cerrar el reporte: ' + (err.code || err.message)); }
    });
    const cancel = document.getElementById('cancel');
    if (cancel) cancel.onclick = () => { editing = null; adminPage(); };

    const tf = document.getElementById('tf');
    if (tf) {
      tf.addEventListener('submit', async e => {
        e.preventDefault();
        const em = tf.elements.email.value.trim().toLowerCase();
        if (!/^[^\s@/]+@[^\s@/]+\.[^\s@/]+$/.test(em)) return toast('Escribe un correo válido.');
        try { await Cloud.addEditor(em, user.email); toast('Acceso concedido a ' + em); adminPage(); }
        catch (err) { toast('No se pudo dar acceso: ' + (err.code || err.message)); }
      });
      document.getElementById('team').addEventListener('click', async e => {
        const b = e.target.closest('[data-rmeditor]');
        if (!b || !confirm('¿Quitar el acceso a ' + b.dataset.rmeditor + '?')) return;
        try { await Cloud.removeEditor(b.dataset.rmeditor); toast('Acceso retirado.'); adminPage(); }
        catch (err) { toast('No se pudo quitar: ' + (err.code || err.message)); }
      });
    }


    // Autocompletar desde TMDB (solo si hay clave)
    const ts = document.getElementById('ts');
    if (ts) {
      ts.addEventListener('submit', async e => {
        e.preventDefault();
        const q = ts.elements.q.value.trim();
        if (!q) return;
        const box = document.getElementById('tres');
        box.innerHTML = '<p class="muted">Buscando…</p>';
        try {
          const rs = (await tmdb('/search/movie', { query: q, include_adult: 'false' })).results.slice(0, 8);
          box.innerHTML = rs.length
            ? rs.map(m => `<div class="arow"><span><b>${esc(m.title)}</b> <span class="muted">${esc((m.release_date || '').slice(0, 4))}</span></span><button class="btn ghost sm" data-tm="${m.id}">Usar</button></div>`).join('')
            : '<p class="muted">Sin resultados.</p>';
        } catch (err) { box.innerHTML = '<p class="muted">No se pudo consultar TMDB. Revisa tu clave.</p>'; }
      });
      document.getElementById('tres').addEventListener('click', async e => {
        const b = e.target.closest('[data-tm]');
        if (!b) return;
        try {
          const m = await tmdb('/movie/' + b.dataset.tm, { append_to_response: 'videos', include_video_language: 'es,en,null' });
          const vids = (m.videos?.results || []).filter(x => x.site === 'YouTube' && x.type === 'Trailer');
          const tr = vids.find(x => x.iso_639_1 === 'es') || vids[0];
          set('titulo', m.title);
          set('anio', (m.release_date || '').slice(0, 4));
          set('duracion', m.runtime || '');
          set('calificacion', m.vote_count > 0 && m.vote_average ? m.vote_average.toFixed(1) : '');
          set('generos', (m.genres || []).map(x => x.name).join(', '));
          set('sinopsis', m.overview || '');
          set('poster', m.poster_path ? 'https://image.tmdb.org/t/p/w500' + m.poster_path : '');
          set('fondo', m.backdrop_path ? 'https://image.tmdb.org/t/p/w1280' + m.backdrop_path : '');
          set('trailer', tr ? 'https://www.youtube.com/watch?v=' + tr.key : '');
          f.scrollIntoView({ behavior: 'smooth' });
        } catch (err) { toast('No se pudieron leer los datos de TMDB.'); }
      });
    }

    // Autocompletar series desde TMDB: datos de la ficha + lista de episodios con sus títulos (sin enlaces)
    const tss = document.getElementById('tss');
    if (tss && sf) {
      const setS = (n, val) => { sf.elements[n].value = val ?? ''; };
      tss.addEventListener('submit', async e => {
        e.preventDefault();
        const q = tss.elements.q.value.trim();
        if (!q) return;
        const box = document.getElementById('tsres');
        box.innerHTML = '<p class="muted">Buscando…</p>';
        try {
          const rs = (await tmdb('/search/tv', { query: q, include_adult: 'false' })).results.slice(0, 8);
          box.innerHTML = rs.length
            ? rs.map(m => `<div class="arow"><span><b>${esc(m.name)}</b> <span class="muted">${esc((m.first_air_date || '').slice(0, 4))}</span></span><button class="btn ghost sm" data-ts="${m.id}">Usar</button></div>`).join('')
            : '<p class="muted">Sin resultados.</p>';
        } catch (err) { box.innerHTML = '<p class="muted">No se pudo consultar TMDB. Revisa tu clave.</p>'; }
      });
      // "2" → [2]; "1-3" → [1,2,3]; "1,3" → [1,3]; vacío → todas
      const pickSeasons = (txt, all) => {
        const t = txt.trim();
        if (!t) return all;
        const out = new Set();
        for (const part of t.split(/[,;\s]+/).filter(Boolean)) {
          const r = part.match(/^(\d+)\s*-\s*(\d+)$/);
          if (r) for (let i = Number(r[1]); i <= Number(r[2]) && i < 100; i++) out.add(i);
          else if (/^\d+$/.test(part)) out.add(Number(part));
        }
        return all.filter(n => out.has(n));
      };
      document.getElementById('tsres').addEventListener('click', async e => {
        const b = e.target.closest('[data-ts]');
        if (!b) return;
        b.disabled = true;
        try {
          const m = await tmdb('/tv/' + b.dataset.ts, { append_to_response: 'videos', include_video_language: 'es,en,null' });
          setS('titulo', m.name);
          setS('anio', (m.first_air_date || '').slice(0, 4));
          setS('calificacion', m.vote_count > 0 && m.vote_average ? m.vote_average.toFixed(1) : '');
          setS('generos', (m.genres || []).map(x => x.name).join(', '));
          setS('sinopsis', m.overview || '');
          setS('poster', m.poster_path ? 'https://image.tmdb.org/t/p/w500' + m.poster_path : '');
          setS('fondo', m.backdrop_path ? 'https://image.tmdb.org/t/p/w1280' + m.backdrop_path : '');
          { const vids = (m.videos?.results || []).filter(x => x.site === 'YouTube' && x.type === 'Trailer'); const tr = vids.find(x => x.iso_639_1 === 'es') || vids[0]; if (tr && sf.elements.trailer && !sf.elements.trailer.value) setS('trailer', 'https://www.youtube.com/watch?v=' + tr.key); }
          const all = (m.seasons || []).map(x => x.season_number).filter(n => n >= 1);
          const want = pickSeasons(document.getElementById('tsn').value, all);
          let note = '';
          const cur = sf.elements.episodios.value;
          if (cur.trim()) {
            // Ya hay episodios escritos: se conservan los enlaces y solo se ponen los nombres oficiales donde el título falta o es genérico ("Episodio 3")
            const rows = cur.split('\n');
            const ts = [...new Set(rows.map(l => (l.trim().split('|')[0].trim().match(/^(?:s|t)?\s*(\d{1,2})\s*[xe]\s*\d{1,3}$/i) || [])[1]).filter(Boolean).map(Number))].filter(n => all.includes(n));
            const seas = await Promise.all(ts.map(n => tmdbSeason(m.id, n)));
            // Si la numeración escrita no es la de TMDB, cada episodio toma los datos del que tiene su mismo título
            const mios = {}, desf = [];
            rows.forEach(l => { const c = l.split('|'), k = (c[0] || '').trim().match(/^(?:s|t)?\s*(\d{1,2})\s*[xe]\s*(\d{1,3})$/i); if (k) { const T = mios[Number(k[1])] = mios[Number(k[1])] || new Map(), n = Number(k[2]), ti = (c[1] || '').trim(); if (!T.get(n)) T.set(n, ti); } });
            seas.forEach((t, i) => {
              if (!t || !Array.isArray(t.episodes)) return;
              const l = [...(mios[ts[i]] || new Map())].map(([n, titulo]) => ({ n, titulo })), mp = emparejar(l, t.episodes);
              if (!mp.desfasada) return;
              desf.push(`T${ts[i]}: ${mp.size} de ${l.length}`);
              seas[i] = { ...t, episodes: [...mp].map(([n, x]) => ({ ...x, episode_number: n })) };
            });
            const names = new Map();
            seas.forEach((t, i) => t && (t.episodes || []).forEach(x => { names.set(ts[i] + 'x' + x.episode_number, String(x.name || '').replace(/\|/g, '-').trim()); }));
            const sr = await epSinopsis(seas, ts), sinNew = sr.map;
            sf.elements.epsin.value = JSON.stringify(sinNew); const nSin = Object.keys(sinNew).length;
            let n = 0;
            sf.elements.episodios.value = rows.map(l => {
              const c = l.split('|'), k = (c[0] || '').trim().match(/^(?:s|t)?\s*(\d{1,2})\s*[xe]\s*(\d{1,3})$/i);
              if (!k || c.length < 4) return l;
              const nm = names.get(Number(k[1]) + 'x' + Number(k[2])), old = (c[1] || '').trim();
              if (!nm || (old && !/^episodio\s*\d+$/i.test(old))) return l;
              n++; c[1] = ' ' + nm + ' '; return c.join('|');
            }).join('\n');
            // Serie en emisión: agrega los episodios que faltan por estrenar, con su fecha (de las temporadas escritas y de la siguiente)
            const maxT = Math.max(...ts, 0), sig = all.includes(maxT + 1) ? await tmdbSeason(m.id, maxT + 1) : null;
            const ya = new Set(rows.map(l => (l.split('|')[0].trim().match(/^(?:s|t)?\s*(\d{1,2})\s*[xe]\s*(\d{1,3})$/i) || []).slice(1).map(Number).join('x')).filter(Boolean));
            const nuevos = [...seas.map((t, i) => [ts[i], t]), [maxT + 1, sig]].flatMap(([T, t]) => t ? (t.episodes || []).filter(x => x.air_date && x.air_date >= isoDia(-7) && !ya.has(T + 'x' + x.episode_number))
              .map(x => `${T}x${String(x.episode_number).padStart(2, '0')} | ${String(x.name || '').replace(/\|/g, '-').trim()} | ${x.air_date}`) : []);
            if (nuevos.length) sf.elements.episodios.value = sf.elements.episodios.value.trimEnd() + '\n' + nuevos.join('\n');
            note = (desf.length ? ` Tu numeración no es la de TMDB, así que emparejé por título (${desf.join(', ')}).` : '') + (nuevos.length ? ` Agregué ${nuevos.length} episodio(s) por estrenar con su fecha.` : '') + (n ? ` Puse el nombre oficial a ${n} episodio(s); los enlaces no cambiaron.` : ' Tus episodios ya tenían nombre; no cambié nada.') + (nSin ? ` Cargué la sinopsis de ${nSin} episodio(s)` + (sr.nTrad ? `; traduje ${sr.nTrad} del inglés automáticamente (revísalas)` : sr.nIng ? `; ${sr.nIng} quedaron en inglés (no se pudo traducir ahora)` : '') + '.' : '');
          } else if (want.length) {
            const seas = await Promise.all(want.map(n => tmdbSeason(m.id, n)));
            const lines = seas.flatMap((t, i) => t ? (t.episodes || []).map(x => `${want[i]}x${String(x.episode_number).padStart(2, '0')} | ${String(x.name || '').replace(/\|/g, '-').trim()} | ${x.air_date && x.air_date > isoDia() ? x.air_date : 'lat | '}`) : []);
            setS('episodios', lines.join('\n'));
            const sr2 = await epSinopsis(seas, want), sinNew = sr2.map;
            sf.elements.epsin.value = JSON.stringify(sinNew);
            note = lines.length ? ` Dejé ${lines.length} episodio(s) con su título: agrega el enlace al final de cada línea (y borra las que no subirás).` : '';
          }
          toast('Datos de TMDB cargados.' + note);
          sf.scrollIntoView({ behavior: 'smooth' });
        } catch (err) { toast('No se pudieron leer los datos de TMDB.'); }
        b.disabled = false;
      });
    }
  }

  /* ---------- acciones globales ---------- */
  document.addEventListener('keydown', e => { if (e.key === 'Escape') { const ab = document.getElementById('acct'); if (ab && ab.classList.contains('open')) { ab.classList.remove('open'); const mb = ab.querySelector('.acctmore'); if (mb) { mb.setAttribute('aria-expanded', 'false'); mb.focus(); } } } });
  document.addEventListener('click', e => {
    // campana de «ya está lo que pediste»
    const cb = e.target.closest('.campbtn');
    const cw = document.getElementById('campana');
    if (cb && cw) { const ab2 = !cw.classList.contains('open'); cw.classList.toggle('open', ab2); cb.setAttribute('aria-expanded', String(ab2)); return; }
    const cx = e.target.closest('.campx');
    if (cx) { Pd.visto(cx.dataset.k, cx.dataset.n); pintaCampana(); return; }
    const ca = e.target.closest('.campit a');
    if (ca) { Pd.visto(ca.dataset.k, ca.dataset.n); setTimeout(pintaCampana, 50); return; }
    // «Avísame»: estreno (data-id de TMDB) o serie en emisión (data-serie)
    const av = e.target.closest('.avis');
    if (av) {
      e.preventDefault();
      const d = av.dataset, k = d.serie ? 'ep:' + d.serie : 'tmdb:' + d.id;
      if (Pd.sigue(k)) { Pd.dejar(k); toast('Listo, ya no te avisaremos.'); }
      else {
        if (d.serie) Pd.seguirSerie(d.serie, d.n); else Pd.add({ id: d.id, titulo: d.titulo, ot: '', anio: d.anio, tipo: d.tipo });
        toast('Te avisaremos aquí, en la campana.');
      }
      document.querySelectorAll('.avis').forEach(b => { if (b.dataset.serie === d.serie && b.dataset.id === d.id) avisPinta(b); });
      return;
    }
    if (cw && cw.classList.contains('open') && !e.target.closest('#campana')) { cw.classList.remove('open'); const b2 = cw.querySelector('.campbtn'); if (b2) b2.setAttribute('aria-expanded', 'false'); }
    // celular: el botón «⋯» abre / cierra el menú de la cuenta (Logros, Vincular, Salir); tocar fuera o una opción lo cierra
    const mo = e.target.closest('.acctmore');
    const ab = document.getElementById('acct');
    if (ab) {
      const open = !!mo && !ab.classList.contains('open');
      if (mo || !e.target.closest('.acctmenu') || e.target.closest('.acctmenu a,.acctmenu button')) ab.classList.toggle('open', open);
      const mb = ab.querySelector('.acctmore'); if (mb) mb.setAttribute('aria-expanded', String(open));
    }
    if (mo) return;
    const t = e.target.closest('.login,.maillogin,.logout,.rm,.dellist,.avbtn,.mpers');
    if (!t) return;
    if (t.classList.contains('avbtn') || t.classList.contains('mpers')) {
      // tocar el avatar abre «Personalizar» (animalito, apodo, título)
      Lg.personalizar(user ? (user.displayName || '') : '', () => { renderAcct(); if (/^#\/logros/.test(location.hash)) route(); });
    } else if (t.classList.contains('maillogin')) {
      mailModal();
    } else if (t.classList.contains('login')) {
      Cloud.signIn().catch(err => {
        if (err && (err.code === 'auth/popup-closed-by-user' || err.code === 'auth/cancelled-popup-request')) return;
        toast('No se pudo iniciar sesión (' + ((err && (err.code || err.message)) || 'error') + ').');
      });
    } else if (t.classList.contains('logout')) {
      Cloud.signOut();
    } else if (t.classList.contains('rm')) {
      const id = String(t.dataset.id);
      if (t.dataset.k === 'fav') data.favoritos = data.favoritos.filter(x => String(x.id) !== id);
      else { const l = data.listas.find(x => x.id === t.dataset.l); if (l) l.items = l.items.filter(x => String(x.id) !== id); }
      persist();
      route();
    } else if (t.classList.contains('dellist')) {
      if (!confirm('¿Eliminar esta lista?')) return;
      data.listas = data.listas.filter(x => x.id !== t.dataset.l);
      persist();
      location.hash = '#/listas';
    }
  });

  /* ---------- entrar con correo y vincular app/TV ---------- */
  function mailModal() {
    openModal(`<div class="panel"><h2>Entrar con tu correo</h2><p class="muted" style="margin-top:8px">Te enviamos un enlace: ábrelo en este mismo dispositivo y quedas dentro, sin contraseña.</p><form id="mf" class="mailf"><input id="me" type="email" required placeholder="tucorreo@ejemplo.com" autocomplete="email"><button class="btn" type="submit">Enviarme el enlace</button></form><p id="mm" class="muted" style="margin-top:10px"></p></div>`);
    const f = document.getElementById('mf'), mm = document.getElementById('mm');
    f.addEventListener('submit', async e => {
      e.preventDefault();
      const em = document.getElementById('me').value.trim();
      mm.textContent = 'Enviando…';
      try { const c = await import('./cuenta.js'); await c.enviarEnlace(em); mm.textContent = 'Listo: revisa tu correo (y la carpeta de spam) y abre el enlace.'; }
      catch (err) { mm.textContent = 'No se pudo enviar el enlace (' + ((err && (err.code || err.message)) || 'error') + ').'; }
    });
  }
  const VMSG = { sesion: 'Inicia sesión primero.', codigo: 'El código tiene 6 dígitos.', noexiste: 'Ese código no existe. Revisa que sea el que muestra la app.', usado: 'Ese código ya fue usado. Genera uno nuevo en la app.', expirado: 'El código venció (dura 15 minutos). Genera uno nuevo en la app.', red: 'No hay conexión.' };
  async function vincularPage() {
    document.title = 'Vincular App o TV — Pelipe.online';
    if (!user) {
      app.innerHTML = `<div class="wrap vinc"><h1>Vincular App o TV</h1><div class="notice"><p>Para vincular tu App o TV con tu cuenta, primero inicia sesión.</p><p class="entrar"><button class="gbtn login" type="button" aria-label="Iniciar sesión con Google">${G_SVG}<span>Iniciar sesión con Google</span></button> <button class="btn ghost sm maillogin" type="button">${ic('correo')} Con correo</button></p></div></div>`;
      return;
    }
    const c0 = new URLSearchParams(location.hash.split('?')[1] || '').get('c') || '';
    app.innerHTML = `<div class="wrap vinc"><h1>Vincular App o TV</h1><p class="muted">Abre la app de Pelipe, entra a <b>Cuenta</b> y escribe aquí el código de 6 dígitos que aparece. Así tu lista y tu "continuar viendo" quedan iguales en todos tus dispositivos.</p>${c0?'<p class="muted"><small>Vincula solo si fuiste tú quien pidió este enlace desde tu App o TV.</small></p>':''}
      <form id="vf" class="mailf"><input id="vc" inputmode="numeric" maxlength="6" placeholder="000000" autocomplete="off" value="${esc(c0.replace(/\D/g, '').slice(0, 6))}"><button class="btn" type="submit">Vincular</button></form><p id="vm" class="muted"></p>
      <h2 style="margin-top:26px">Dispositivos vinculados</h2><div id="vd" class="muted">Cargando…</div></div>`;
    const vm = document.getElementById('vm'), vd = document.getElementById('vd');
    const lista = async () => {
      try {
        const c = await import('./cuenta.js'), ds = await c.dispositivos();
        vd.innerHTML = ds.length ? ds.map(d => `<div class="dev"><span><b>${esc(d.nombre || 'Dispositivo')}</b> <small class="muted">${esc(d.tipo || '')}</small></span><button class="btn ghost sm" data-dev="${esc(d.id)}" type="button">Desvincular</button></div>`).join('') : 'Todavía no hay ninguno.';
        vd.querySelectorAll('[data-dev]').forEach(b => b.addEventListener('click', async () => { if (!confirm('¿Desvincular este dispositivo?')) return; try { await c.desvincular(b.dataset.dev); } catch { toast('No se pudo desvincular.'); } lista(); }));
      } catch { vd.textContent = 'No se pudo cargar la lista.'; }
    };
    lista();
    document.getElementById('vf').addEventListener('submit', async e => {
      e.preventDefault();
      vm.textContent = 'Vinculando…';
      try { const c = await import('./cuenta.js'); const d = await c.vincular(document.getElementById('vc').value); vm.textContent = '✓ Listo: «' + (d.nombre || 'Dispositivo') + '» quedó vinculado. La app empezará a sincronizar sola.'; document.getElementById('vc').value = ''; lista(); }
      catch (err) { vm.textContent = VMSG[err && err.message] || ('No se pudo vincular (' + ((err && (err.code || err.message)) || 'error') + ').'); }
    });
  }

  /* ---------- router ---------- */
  { // emojis que vienen escritos en index.html
    const am = document.querySelector('.love span'), ins = document.getElementById('install');
    if (am) am.innerHTML = ic('corazonL');
    if (ins && /\p{Extended_Pictographic}/u.test(ins.textContent)) ins.innerHTML = ic('celular') + ' ' + esc(ins.textContent.replace(/[\p{Extended_Pictographic}\uFE0F]/gu, '').trim());
  }
  let sesionLista; const sesion = new Promise(r => { sesionLista = r; }); // ya se sabe si hay cuenta y cuál es su nombre
  Sala.iniciar({ sesion, avatarDe: () => { if (Lg.perfil().avatar) return Lg.perfil().avatar; const v = new URLSearchParams(location.hash.split('?')[1] || '').get('av') || ''; return /^\p{Extended_Pictographic}\uFE0F?$/u.test(v) ? v : ''; }, animales: Lg.AV, Cloud, esc, toast, modal: openModal, cerrarModal: closeModal, nombreDe: () => Lg.perfil().apodo || new URLSearchParams(location.hash.split('?')[1] || '').get('nom') || (user && user.displayName ? user.displayName.split(' ')[0] : ''), epHref: (id, t, e) => `#/ver/${encodeURIComponent(id)}?t=${t}&e=${e}` });
  const routes = [
    [/^#\/ver\/([^?]+)/, m => watchPage(m[1])],
    [/^#\/vista\/([^?]+)/, m => watchPage(m[1], true)],
    [/^#\/catalogo/, () => catalogPage()],
    [/^#\/series/, () => catalogPage('series')],
    [/^#\/(?:explorar|pelicula)/, () => { location.replace('#/catalogo'); }],
    [/^#\/sorpresa/, surprise],
    [/^#\/proximas/, proximas],
    [/^#\/generos/, genresPage],
    [/^#\/favoritas/, favoritas],
    [/^#\/listas\/([^?]+)/, m => listaDetalle(m[1])],
    [/^#\/listas/, listas],
    [/^#\/errores/, () => { erroresPage(); }],
    [/^#\/vistas/, () => { vistasRoute(); }],
    [/^#\/salud/, () => { saludRoute(); }],
    [/^#\/respaldo/, () => { respaldoRoute(); }],
    [/^#\/ninos/, ninosPage],
    [/^#\/logros/, () => { document.title = 'Logros — Pelipe.online'; Lg.render(app, { nombre: user ? (user.displayName || user.email || '').split(/[\s@]/)[0] : '', logged: !!user }); }],
    [/^#\/resumen/, resumenPage],
    [/^#\/sala\/(\d+)/, async m => { loading(); await Cloud.ready; 
      if (await Sala.entrar(m[1])) return;
      const x = data.progreso.find(y => !y.del && y.sala && y.sala.c === m[1]); // venía de «Continuar viendo» y la sala ya se cerró: sigue viéndola por su cuenta
      if (x) { delete x.sala; persist(true); }
      location.replace(x ? '#/ver/' + encodeURIComponent(x.id) + (x.ep ? `?t=${x.ep.t}&e=${x.ep.e}` : '') : '#/'); }],
    [/^#\/vincular/, vincularPage],
    [/^#\/admin/, adminPage],
  ];
  // Al cerrar la pestaña o cambiar de app no da tiempo de guardar en la nube: queda anotado aquí y se sube la próxima vez
  const alIrse = () => {
    if (!leave) return;
    try { leave(); } catch { }
    if (user && data.progreso[0]) lsSet('pelipe:pend', JSON.stringify({ u: user.uid, m: data.progreso[0] }));
  };
  window.addEventListener('pagehide', alIrse);
  document.addEventListener('visibilitychange', () => { if (document.hidden) alIrse(); });
  function route() {
    if (leave) { try { leave(); } catch { } leave = null; } // guarda el progreso de la película que se deja (antes de salir de la sala, para que quede anotada)
    if (Sala.activa() && !/^#\/(ver|sala)\//.test(location.hash)) Sala.salir();
    if (Sala.enApp && !/^#\/(ver|sala)\//.test(location.hash)) { Sala.cerrarApp(); return; }
    pintaCampana();
    if (pager) { pager.disconnect(); pager = null; }
    closeModal();
    document.title = 'Pelipe.online — Películas y series libres para ver en español';
    const h = location.hash || '#/';
    for (const [re, fn] of routes) { const m = h.match(re); if (m) { fn(m); window.scrollTo(0, 0); return; } }
    home();
  }
  window.addEventListener('hashchange', route);

  // Continuar viendo (PC): al dejar el mouse unos instantes sobre la tarjeta alargada se reproduce, mudo, un fragmento (~8 s) del teaser
  // del título, como en la app. NO cuenta como reproducción: no guarda progreso ni suma tiempo. Si no hay teaser, no pasa nada.
  (() => {
    if (!(window.matchMedia && matchMedia('(hover:hover) and (pointer:fine)').matches)) return;
    try { if (navigator.connection && navigator.connection.saveData) return; } catch (_) { }
    const sin = new Set();
    let hov = null, t = null, t2 = null, vid = null;
    const stop = () => {
      clearTimeout(t); clearTimeout(t2); t = t2 = null;
      if (vid) { try { vid.pause(); vid.removeAttribute('src'); vid.load(); } catch (_) { } const b = vid.parentNode; vid.remove(); if (b) b.classList.remove('clip'); vid = null; }
    };
    const start = box => {
      const cx = box.closest('.cw') && box.closest('.cw').querySelector('[data-cx]');
      const id = cx && cx.getAttribute('data-cx');
      if (!id || sin.has(id) || !box.isConnected) return;
      const v = document.createElement('video');
      sinIconoTV(v);
      v.className = 'cwv'; v.muted = true; v.defaultMuted = true; v.playsInline = true; v.loop = false; v.preload = 'auto'; v.setAttribute('aria-hidden', 'true');
      v.src = 'https://media.pelipe.online/teasers/' + encodeURIComponent(id) + '.mp4?d=' + Math.floor(Date.now() / 86400000);
      vid = v;
      v.addEventListener('playing', () => { clearTimeout(t2); box.classList.add('clip'); t2 = setTimeout(stop, 8000); }, { once: true });
      v.addEventListener('error', () => { sin.add(id); if (vid === v) stop(); }, { once: true });
      box.insertBefore(v, box.firstChild.nextSibling || null);
      t2 = setTimeout(() => { if (vid === v && !box.classList.contains('clip')) { sin.add(id); stop(); } }, 5000); // no arranca a tiempo: se deja la imagen
      v.play().catch(() => { sin.add(id); if (vid === v) stop(); });
    };
    document.addEventListener('mouseover', e => {
      const b = e.target.closest ? e.target.closest('.cw.cwide .cwi') : null;
      if (b === hov) return;
      stop(); hov = b;
      if (b) t = setTimeout(() => start(b), 900);
    });
    document.addEventListener('mouseout', e => { if (!e.relatedTarget) { stop(); hov = null; } });
    window.addEventListener('hashchange', () => { stop(); hov = null; });
    document.addEventListener('visibilitychange', () => { if (document.hidden) { stop(); hov = null; } });
  })();

  // Buscador con sugerencias del catálogo publicado (títulos que empiezan o contienen lo escrito)
  {
    const form = document.getElementById('search'), inp = form.q, box = document.getElementById('sugs');
    let t, tNo, act = -1, items = [], seq = 0;
    const close = () => { box.hidden = true; box.innerHTML = ''; inp.setAttribute('aria-expanded', 'false'); inp.removeAttribute('aria-activedescendant'); act = -1; items = []; };
    const mark = i => {
      act = i;
      box.querySelectorAll('.sug').forEach((a, k) => { a.classList.toggle('on', k === i); a.setAttribute('aria-selected', k === i ? 'true' : 'false'); });
      if (i >= 0) { inp.setAttribute('aria-activedescendant', 'sug-' + i); const el = document.getElementById('sug-' + i); if (el) el.scrollIntoView({ block: 'nearest' }); } else inp.removeAttribute('aria-activedescendant');
    };
    const score = (p, q) => {
      const ti = norm(p.titulo || ''), words = ti.split(/\s+/);
      if (ti.startsWith(q)) return 0;
      if (words.some(w => w.startsWith(q))) return 1;
      if (ti.includes(q)) return 2;
      const ws = q.split(/\s+/).filter(Boolean);
      if (ws.length > 1 && ws.every(w => ti.includes(w))) return 2.5; // todas las palabras, en cualquier orden
      if (norm(p.generos || '').includes(q)) return 3;
      const re = norm(p.rep || ''); // actor o director
      if (re && (re.startsWith(q) || re.includes(' ' + q) || (ws.length > 1 && ws.every(w => re.includes(w))))) return 3.5;
      return norm(p.sinopsis || '').includes(q) ? 4 : -1;
    };
    async function suggest() {
      const raw = inp.value.trim(), q = norm(raw), my = ++seq;
      if (q.length < 2) return close();
      let list = [];
      try { list = await conRep([...await catalog(), ...await seriesCat()]); } catch { }
      if (my !== seq) return;
      items = list.map(p => ({ p, s: score(p, q) })).filter(x => x.s >= 0).sort((a, b) => a.s - b.s || (a.p.titulo || '').localeCompare(b.p.titulo || '', 'es')).slice(0, 7).map(x => x.p);
      clearTimeout(tNo); if (list.length && !items.length) tNo = setTimeout(() => { if (my === seq) anotarBusqueda(raw); }, 2500); // dejó de escribir y no hay nada
      box.innerHTML = (items.length
        ? items.map((p, i) => `<a class="sug" role="option" id="sug-${i}" aria-selected="false" href="#/ver/${encodeURIComponent(p.id)}">${httpsUrl(p.poster) ? `<img src="${esc(tmdbImg(p.poster, 154))}" alt="" loading="lazy">` : '<span class="sug-ph"></span>'}<span class="sug-t"><b>${esc(p.titulo)}</b><small>${esc([isSerie(p) ? 'Serie' : 'Película', p.anio, gensOf(p)[0] && cap(gensOf(p)[0]), qualsOf(p).join(' · ')].filter(Boolean).join(' · '))}</small></span></a>`).join('')
        : '<p class="sug-none">No hay películas ni series con ese nombre en el catálogo.</p>')
        + `<a class="sug-all" href="#/catalogo?q=${encodeURIComponent(raw)}">Ver todos los resultados para “${esc(raw)}”</a>`;
      box.hidden = false; inp.setAttribute('aria-expanded', 'true'); act = -1;
    }
    inp.addEventListener('input', () => { clearTimeout(t); t = setTimeout(suggest, 130); });
    inp.addEventListener('focus', () => { if (inp.value.trim().length >= 2) suggest(); });
    inp.addEventListener('keydown', e => {
      if (box.hidden) return;
      if (e.key === 'Escape') { close(); return; }
      if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
        if (!items.length) return;
        e.preventDefault();
        mark(e.key === 'ArrowDown' ? (act + 1) % items.length : (act <= 0 ? items.length - 1 : act - 1));
      }
    });
    form.addEventListener('submit', e => {
      e.preventDefault();
      clearTimeout(t); seq++;
      const q = inp.value.trim();
      if (act >= 0 && items[act]) { location.hash = '#/ver/' + encodeURIComponent(items[act].id); inp.blur(); close(); return; }
      close();
      if (q) location.hash = '#/catalogo?q=' + encodeURIComponent(q);
    });
    box.addEventListener('mousedown', e => e.preventDefault()); // no pierde el foco al hacer clic
    box.addEventListener('click', e => { if (e.target.closest('a')) { inp.blur(); close(); } });
    document.addEventListener('click', e => { if (!e.target.closest('#search')) close(); });
    window.addEventListener('hashchange', close);
  }

  /* ---------- arranque ---------- */
  const legal = [];
  if (hasTmdb()) legal.push('');
  if (C.CONTACT_EMAIL) legal.push(`Anuncia con nosotros, escribe a: <a href="mailto:${esc(C.CONTACT_EMAIL)}"><u>${esc(C.CONTACT_EMAIL)}</u></a>.`);
  document.getElementById('legal').innerHTML = legal.join('<br>');

  /* ---------- instalar como app ---------- */
  const installEl = document.getElementById('install');
  const isStandalone = () => matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
  const isIOS = /iphone|ipad|ipod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  let deferredInstall = null;
  const showInstall = () => { if (installEl && !isStandalone()) installEl.hidden = false; };
  window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); deferredInstall = e; showInstall(); });
  window.addEventListener('appinstalled', () => { deferredInstall = null; if (installEl) installEl.hidden = true; toast('¡Pelipe instalada!'); });
  if (isIOS) showInstall();
  if (installEl) installEl.onclick = async () => {
    if (deferredInstall) { const d = deferredInstall; deferredInstall = null; installEl.hidden = true; d.prompt(); try { await d.userChoice; } catch { } }
    else openModal('<div class="panel"><h2>Instalar Pelipe</h2><p class="muted" style="margin-top:8px">En Safari toca el botón <b>Compartir</b> (el cuadro con una flecha hacia arriba) y elige <b>“Añadir a pantalla de inicio”</b>.</p></div>');
  };
  if ('serviceWorker' in navigator && location.protocol.startsWith('http')) navigator.serviceWorker.register('sw.js').catch(() => { });

  /* ---------- pie: personas en línea y totales ---------- */
  // En línea = visitas que dieron señal de vida en los últimos 6 min (cada pestaña visible avisa cada 4 min).
  const LS_STATS = 'pelipe:stats';
  const statsEl = document.getElementById('stats');
  let lastBeat = 0, presenceOn = false;
  async function beat() {
    if (document.visibilityState !== 'visible' || Date.now() - lastBeat < 240000) return;
    lastBeat = Date.now(); // si falla, no se reintenta hasta dentro de 4 min
    try { await Cloud.beat(await Cloud.ensureUid()); } catch { }
  }
  async function refreshStats() {
    if (!Cloud.enabled || !statsEl) return;
    let s = null;
    try { const c = JSON.parse(lsGet(LS_STATS)); if (c && 'series' in c && Date.now() - c.t < 600000) s = c; } catch { }
    if (!s) {
      s = { t: Date.now(), pelis: null, series: null, reacc: null };
      try { s.pelis = (await catalog()).length; s.series = (await seriesCat()).length; } catch { }
      try { s.reacc = await Cloud.countReacciones(); }
      catch {
        try { const rk = await ranking(await catalog()); if (rk) s.reacc = Object.values(rk.tot).reduce((a, b) => a + b, 0); } catch { }
      }
      if (s.pelis != null || s.series != null || s.reacc != null) lsSet(LS_STATS, JSON.stringify(s));
    }
    let on = null;
    try { on = await Cloud.countOnline(6); } catch { }
    const f = n => n == null ? '—' : Number(n).toLocaleString('es');
    statsEl.innerHTML = `<span title="Películas publicadas">${ic('cine')} ${f(s.pelis)} películas</span><span title="Series publicadas">${ic('tv')} ${f(s.series)} series</span><span title="Personas con el sitio abierto en los últimos minutos"><span style="color:#2ec4b6">${ic('punto')}</span> ${f(on)} en línea</span><span title="Reacciones en total">${ic('corazon')} ${f(s.reacc)} reacciones</span>`;
  }
  function startPresence() {
    if (presenceOn) return;
    presenceOn = true;
    onActive(() => {
      beat().then(refreshStats);
      setInterval(() => { beat().then(refreshStats); }, 120000);
      document.addEventListener('visibilitychange', beat);
    });
  }

  if (Cloud.enabled && /[?&]oobCode=/.test(location.search)) {
    // Volvió desde el enlace del correo: se completa el acceso y se recarga limpio
    import('./cuenta.js').then(c => { if (!c.hayEnlace()) return; toast('Entrando con tu enlace…'); return c.terminarEnlace().then(u => { if (u) location.reload(); }); })
      .catch(err => toast('No se pudo entrar con el enlace (' + ((err && (err.code || err.message)) || 'error') + '). Pide uno nuevo.'));
  }
  renderAcct();
  if (!Cloud.enabled) {
    route();
  } else {
    // Las páginas públicas se pintan ya, con el catálogo estático, sin esperar a Firebase.
    // Las que dependen de tu sesión (favoritas, listas, publicar, vista previa) esperan a saber quién eres.
    const needsUser = /^#\/(favoritas|listas|admin|vista|vincular)/.test(location.hash);
    if (needsUser) loading(); else route();
    Cloud.ready.then(() => Sala.reanudar()).catch(() => { });
    Cloud.ready.then(ok => { if (!ok) { renderAcct(); if (needsUser) route(); } }); // Firebase no cargó (bloqueado, sin red): las páginas públicas siguen con el catálogo estático
    let started = false, lastPull = 0;
    // Si cambió algo desde la app/TV, al volver a esta pestaña se trae lo último de la nube
    document.addEventListener('visibilitychange', async () => {
      if (document.visibilityState !== 'visible' || !user || saveTimer || !cloudReady || Date.now() - lastPull < 10000) return;
      lastPull = Date.now();
      try { const doc = await Cloud.load(user.uid); data = normalize(doc); Lg.mergeCloud(doc && doc.logros); Lg.mergePerfil(doc); Pd.mergeCloud(doc && doc.pedidos); if (/^#\/(favoritas|listas)/.test(location.hash) || /^(#\/?)?$/.test(location.hash)) route(); } catch { }
    });
    Lg.onPerfil(() => { if (Cloud.enabled) renderAcct(); }); // apodo / animalito / título cambiaron: se repinta la cabecera
    Cloud.ready.then(ok => { if (!ok) sesionLista(); });
    Cloud.onUser(async raw => {
      const first = !started;
      startPresence(); // ya se conoce el estado de la sesión: evita crear una cuenta anónima encima de una de Google
      // Las sesiones anónimas (visitantes que reaccionan) no cuentan como "sesión iniciada".
      const u = raw && !raw.isAnonymous ? raw : null;
      if (started && ((u && user && u.uid === user.uid) || (!u && !user))) return;
      started = true;
      user = u;
      if (u) {
        const local = readLocal();
        cloudReady = true;
        try {
          const doc = await Cloud.load(u.uid);
          data = normalize(doc);
          try { const q = JSON.parse(lsGet('pelipe:pend')); if (q && q.u === u.uid && q.m) { data = merge(data, normalize({ progreso: [q.m] })); localStorage.removeItem('pelipe:pend'); setTimeout(() => persist(true), 0); } } catch { }
          Lg.mergeCloud(doc && doc.logros); Lg.mergePerfil(doc); Pd.mergeCloud(doc && doc.pedidos);
        } catch (err) {
          cloudReady = false;
          data = blank();
          toast('No se pudieron cargar tus listas de la nube.');
        }
        if (cloudReady && !isEmpty(local)) {
          // Lo guardado antes de iniciar sesión se une a la cuenta; se borra del navegador solo si la nube lo recibió.
          data = merge(data, local);
          try { await Cloud.save(u.uid, data); clearLocal(); }
          catch (err) { toast('No se pudo pasar tus listas locales a la nube.'); }
        } else if (cloudReady) clearLocal();
      } else {
        data = readLocal();
      }
      Lg.setSync(u ? o => Cloud.saveLogros(u.uid, o) : null);
      Pd.setSync(u ? a => Cloud.savePedidos(u.uid, a) : null);
      Lg.setPerfilSync(u ? p => Cloud.savePerfil(u.uid, p) : null);
      editor = false;
      if (u && u.email && !isAdmin()) {
        try { editor = await Cloud.isEditor(u.email.toLowerCase()); } catch (err) { editor = false; }
      }
      renderAcct();
      sesionLista();
      // Un visitante sin sesión que está viendo inicio, catálogo o próximas ya tiene todo pintado: no se repite
      if (first && !needsUser && !u && !editor && /^#?\/?(catalogo|proximas)?$/.test(location.hash)) return;
      route();
    });
  }
})();
