#!/usr/bin/env node
// Pelipe.online — genera los archivos estáticos del sitio a partir de las películas publicadas en Firestore.
//   node build.mjs
// Crea/actualiza:
//   catalogo.json      → lo lee el inicio (cero lecturas de Firestore por visita)
//   p/<id>/index.html  → una página por película (Google la indexa; vista previa al compartir)
//   sitemap.xml, robots.txt
//   index.html         → lo que está entre <!--build:head--> y <!--/build:head-->, el primer banner entre <!--build:hero--> y <!--/build:hero-->, y la URL de og:image
// Sin dependencias: necesita Node 18 o superior. Lee las películas por la API pública de Firestore
// (las reglas del README ya permiten leer "peliculas" sin iniciar sesión).
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';

const ROOT = path.dirname(fileURLToPath(import.meta.url));
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
const wr = (f, s) => { fs.mkdirSync(path.dirname(path.join(ROOT, f)), { recursive: true }); fs.writeFileSync(path.join(ROOT, f), s); };

// --- configuración (config.js) ---
const sandbox = { window: {} };
vm.runInNewContext(rd('config.js'), sandbox);
const CFG = sandbox.window.CONFIG || {};
const projectId = process.env.FIREBASE_PROJECT_ID || (CFG.FIREBASE && CFG.FIREBASE.projectId);
if (!projectId) { console.error('Falta FIREBASE.projectId en config.js'); process.exit(1); }

function siteUrl() {
  let u = process.env.SITE_URL || CFG.SITE_URL || '';
  if (!u && process.env.GITHUB_REPOSITORY) {
    const [owner, repo] = process.env.GITHUB_REPOSITORY.split('/');
    u = repo.toLowerCase() === `${owner.toLowerCase()}.github.io` ? `https://${owner}.github.io` : `https://${owner}.github.io/${repo}`;
  }
  return u.replace(/\/+$/, '');
}
const SITE = siteUrl();

// --- Firestore REST → objetos simples ---
const val = v => {
  if ('stringValue' in v) return v.stringValue;
  if ('integerValue' in v) return Number(v.integerValue);
  if ('doubleValue' in v) return v.doubleValue;
  if ('booleanValue' in v) return v.booleanValue;
  if ('timestampValue' in v) return Date.parse(v.timestampValue);
  if ('nullValue' in v) return null;
  if ('arrayValue' in v) return (v.arrayValue.values || []).map(val);
  if ('mapValue' in v) return obj(v.mapValue.fields || {});
  return null;
};
const obj = f => Object.fromEntries(Object.entries(f).map(([k, v]) => [k, val(v)]));

async function fetchAll() {
  const base = (process.env.FIRESTORE_URL || 'https://firestore.googleapis.com').replace(/\/+$/, '');
  const out = []; let token = '';
  do {
    const u = `${base}/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents/peliculas?pageSize=300${token ? '&pageToken=' + encodeURIComponent(token) : ''}`;
    const r = await fetch(u);
    if (!r.ok) throw new Error(`Firestore respondió ${r.status}: ${(await r.text()).slice(0, 200)}`);
    const j = await r.json();
    for (const d of j.documents || []) out.push({ id: d.name.split('/').pop(), ...obj(d.fields || {}) });
    token = j.nextPageToken || '';
  } while (token);
  return out;
}

// --- utilidades ---
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const https = u => { try { const x = new URL(String(u || '')); return x.protocol === 'https:' ? x.href : ''; } catch { return ''; } };
const gens = p => String(p.generos || '').split(/[,/;]/).map(s => s.trim()).filter(Boolean);
const cut = (s, n) => { s = String(s || '').replace(/\s+/g, ' ').trim(); return s.length > n ? s.slice(0, n - 1).replace(/\s+\S*$/, '') + '…' : s; };
const LIC = { propia: 'Obra propia', publico: 'Dominio público', cc: 'Creative Commons', permiso: 'Con permiso del titular' };
const dur = m => { const n = Number(m); return n > 0 ? `${Math.floor(n / 60) ? Math.floor(n / 60) + ' h ' : ''}${n % 60 ? (n % 60) + ' min' : ''}`.trim() : ''; };
const iso = m => { const n = Number(m); return n > 0 ? `PT${Math.floor(n / 60)}H${n % 60}M` : ''; };
const visible = p => !p.publicarEn || p.publicarEn <= Date.now();
const isSerie = p => p && p.tipo === 'serie';
const safeId = id => /^[A-Za-z0-9_-]+$/.test(id);

// --- página de una película ---
const logo = (rd('index.html').match(/<a class="logo"[\s\S]*?<\/a>/) || ['<a class="logo" href="#/">Pelipe.online</a>'])[0].replace(/href="[^"]*"/, 'href="../../"');

function page(p) {
  const S = isSerie(p);
  const title = `${p.titulo}${p.anio ? ` (${p.anio})` : ''} — Ver ${S ? 'serie' : 'película'} | Pelipe.online`;
  const desc = cut(p.sinopsis, 155) || `Mira “${p.titulo}” completa en Pelipe.online.`;
  const img = https(p.poster) || https(p.fondo);
  const url = SITE ? `${SITE}/p/${encodeURIComponent(p.id)}/` : '';
  const play = `../../#/ver/${encodeURIComponent(p.id)}`;
  const ld = {
    '@context': 'https://schema.org', '@type': S ? 'TVSeries' : 'Movie', name: p.titulo, description: cut(p.sinopsis, 500) || undefined,
    image: img || undefined, datePublished: p.anio || undefined, duration: iso(p.duracion) || undefined,
    genre: gens(p).length ? gens(p) : undefined, inLanguage: undefined, isAccessibleForFree: true, url: url || undefined,
    potentialAction: SITE ? { '@type': 'WatchAction', target: `${SITE}/#/ver/${encodeURIComponent(p.id)}` } : undefined
  };
  // Serie al aire: próximo episodio con fecha (lo que agregó ponerTemas o lo anunciado en el panel)
  const hoyP = new Date(Date.now() - 5 * 36e5).toISOString().slice(0, 10), MES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];
  const prox = S ? (p.temporadas || []).flatMap((t, i) => (t.episodios || []).filter(e => e && e.espera && /^\d{4}-\d{2}-\d{2}$/.test(e.estreno || '') && e.estreno >= hoyP).map(e => ({ t: Number(t.n) || i + 1, n: e.n, f: e.estreno }))).sort((a, b) => a.f.localeCompare(b.f))[0] : null;
  const nt = S ? (p.temporadas || []).filter(t => (t.episodios || []).some(e => e && (e.servidores || []).length)).length : 0;
  const chips = [p.anio && [p.anio], dur(p.duracion) && [dur(p.duracion)], nt && [`${nt} temporada${nt === 1 ? '' : 's'}`], ['HD', ' q'], prox && ['EN EMISIÓN', ' emi'], ...gens(p).map(x => [x])].filter(Boolean).map(([x, c]) => `<span class="chip${c || ''}">${esc(x)}</span>`).join('');
  const fondo = https(p.fondo).replace(/\/t\/p\/w\d+\//, '/t/p/w1280/');
  return `<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<meta name="theme-color" content="#0b0b10">
<title>${esc(title)}</title>
<meta name="description" content="${esc(desc)}">
${url ? `<link rel="canonical" href="${esc(url)}">\n<meta property="og:url" content="${esc(url)}">` : ''}
<meta property="og:type" content="${S ? 'video.tv_show' : 'video.movie'}">
<meta property="og:site_name" content="Pelipe.online">
<meta property="og:title" content="${esc(p.titulo)}${p.anio ? ` (${esc(p.anio)})` : ''}">
<meta property="og:description" content="${esc(desc)}">
${img ? `<meta property="og:image" content="${esc(img)}">` : ''}
<meta name="twitter:card" content="${img ? 'summary_large_image' : 'summary'}">
<link rel="icon" href="../../icon.svg" type="image/svg+xml">
<link rel="apple-touch-icon" href="../../apple-touch-icon.png">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Bebas+Neue&display=swap">
<link rel="stylesheet" href="../../styles.css">
<script src="../../marca.js" defer></script>
<style>.film{display:flex;flex-direction:column;align-items:center;text-align:center;max-width:720px;margin:0 auto}.film>div{display:flex;flex-direction:column;align-items:center;width:100%}.film img{width:230px;max-width:62%;aspect-ratio:2/3;object-fit:cover;border-radius:var(--r);background:var(--bg2);margin-bottom:22px}.film h1{font-size:clamp(1.7rem,4.5vw,2.8rem);line-height:1.1;margin-bottom:10px}.film .chips{justify-content:center}.film p{color:#d3d3e0;margin:14px auto;max-width:68ch}.film .lic{color:var(--mute);font-size:.9rem}.film .acc{display:flex;flex-wrap:wrap;justify-content:center;align-items:center;gap:12px;margin:22px 0 8px}.film .prox{margin:2px auto 0;color:var(--sec);font-weight:600;font-size:.95rem}.chip.emi{background:var(--sec);color:#06201d;font-weight:700}.fdo{position:fixed;inset:0;z-index:-1;background:linear-gradient(rgba(11,11,16,.72),#0b0b10 82%),radial-gradient(60% 50% at 50% 0,rgba(46,196,182,.16),transparent) ,var(--im,none) center top/cover no-repeat}.film img{box-shadow:0 18px 50px rgba(0,0,0,.6),0 0 0 1px rgba(255,255,255,.08)}main.wrap{padding-top:34px}body{background:none}html{background:#0b0b10}@media(max-width:700px){footer{flex-direction:column;align-items:center;text-align:center}footer>.apkbtn{margin:14px auto 0;align-self:center}.foot-l{flex:0 0 auto;width:100%;max-width:none}}</style>
<script type="application/ld+json">${JSON.stringify(ld).replace(/</g, '\\u003c')}</script>
</head>
<body>
<div class="fdo"${fondo ? ` style="--im:url('${esc(fondo)}')"` : ''} aria-hidden="true"></div>
<header class="top">${logo}</header>
<main class="wrap">
<article class="film">
${img ? `<img src="${esc(img)}" alt="Póster de ${esc(p.titulo)}" width="230" height="345">` : '<div></div>'}
<div>
<h1>${esc(p.titulo)}</h1>
<div class="chips">${chips}</div>
${prox ? `<p class="prox">Próximo episodio: T${prox.t} · E${prox.n} · ${Number(prox.f.slice(8))} de ${MES[Number(prox.f.slice(5, 7)) - 1]}</p>` : ''}
<p>${esc(p.sinopsis || '')}</p>
${p.creditos ? `<p class="lic">${esc(p.creditos)}</p>` : ''}
<p class="acc"><a class="btn" href="${play}">${PLAY} Ver ${S ? 'serie' : 'película'}</a><a class="btn ghost" href="../../#/${S ? 'series' : 'catalogo'}">Más ${S ? 'series' : 'películas'}</a></p>
</div>
</article>
</main>
<footer><div class="foot-l"><p>Pelipe.online es un proyecto personal sin fines de lucro. Todas las películas y series publicadas son obras propias, de dominio público o con licencia libre.</p></div><a class="apkbtn" href="/app/" target="_blank" rel="noopener" aria-label="Descargar la app de Pelipe para TV, Chromecast y celulares"><svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="8" width="30" height="20" rx="3"/><path d="M13 34h10M18 28v6"/><rect x="33" y="17" width="12" height="23" rx="3" fill="#14141c"/><path d="M37.5 36.5h3"/><path d="M14 14.5l8 3.5-8 3.5z" fill="currentColor" stroke="none"/></svg><span><b>¡Ya somos APP!</b><small>Para TV · Chromecast · Celulares</small></span><span class="go">›</span>
    </a></footer>
</body>
</html>
`;
}

// --- ejecución ---
const all = (await fetchAll()).sort((a, b) => (b.creado || 0) - (a.creado || 0));
const pub = all.filter(visible).filter(p => p.titulo && safeId(p.id));

// Filas de temporada (Navidad, Halloween, Amor): cada título recibe solo su campo `temas`, p. ej. { navidad: { p: 3 } } (p = qué tan claro es, 3 = lo dice el título).
// Se mira el título, la sinopsis, el género y los nombres de los episodios; y, con la clave de TMDB, sus palabras clave.
// De paso guarda la saga de cada película (`saga`: Toy Story, Harry Potter…), también de TMDB.
// Lo que respondió TMDB queda en `tk` dentro de catalogo.json, así que a cada título se le pregunta una sola vez.
const llano = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const PLAY = '<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="M7 4.500v15l12-7.500z" fill="currentColor"/></svg>';
const TEMAS = {
  navidad: { txt: /\b(navidad(es)?|navide[a-z]+|santa claus|papa noel|nochebuena|villancicos?|grinch|christmas|xmas)\b/, kw: /christmas|santa claus|\bxmas\b|north pole|saint nicholas|krampus|nutcracker/ },
  halloween: { txt: /\b(halloween|noche de brujas|dia de brujas)\b/, kw: /halloween/, gen: /\b(terror|horror)\b/ },
  amor: { txt: /\b(san valentin|dia de los enamorados|amor y amistad)\b/, kw: /valentine/, gen: /\b(romance|romantic[ao]s?)\b/ }
};
async function ponerTemas(lista) {
  const key = (process.env.TMDB_API_KEY || CFG.TMDB_API_KEY || '').trim();
  const base = (process.env.TMDB_URL || 'https://api.themoviedb.org/3').replace(/\/+$/, '');
  const api = async (p, q = {}) => {
    const u = new URL(base + p);
    for (const [k, v] of Object.entries({ language: CFG.LANG || 'es-MX', ...q })) if (v) u.searchParams.set(k, v);
    if (key.length <= 40) u.searchParams.set('api_key', key);
    const r = await fetch(u, { headers: key.length > 40 ? { Authorization: `Bearer ${key}` } : {}, signal: AbortSignal.timeout(15000) });
    if (!r.ok) throw new Error(`TMDB ${p} → ${r.status}`);
    return r.json();
  };
  const antes = new Map();
  try { for (const p of JSON.parse(rd('catalogo.json')).peliculas || []) if (p.tk) antes.set(p.id, { ...p.tk, r: p.rep || '', c: p.fic || null }); } catch { }
  const firma = p => createHash('md5').update(['v4', p.tmdb, p.titulo, p.anio, isSerie(p)].join('|')).digest('hex').slice(0, 8);
  const img = u => (String(u || '').match(/\/t\/p\/\w+(\/[\w-]+\.\w+)/) || [])[1] || '-';
  const deTmdb = async p => {
    const tv = isSerie(p), t = llano(p.titulo).trim();
    let id = p.tmdb;
    if (!id) {
      const buscar = async y => (await api(tv ? '/search/tv' : '/search/movie', { query: p.titulo, include_adult: 'false', [tv ? 'first_air_date_year' : 'year']: y })).results || [];
      let rs = await buscar(p.anio);
      if (!rs.length && p.anio) rs = await buscar('');
      const cerca = r => { const y = Number((r.release_date || r.first_air_date || '').slice(0, 4)); return !p.anio || !y || Math.abs(y - Number(p.anio)) <= 1; };
      const m = rs.find(r => r.poster_path === img(p.poster) || r.backdrop_path === img(p.fondo)) // la misma portada = seguro es ese título
        || rs.find(r => cerca(r) && [r.title, r.name, r.original_title, r.original_name].some(x => x && llano(x).trim() === t))
        || (rs.length === 1 && p.anio && cerca(rs[0]) ? rs[0] : null); // un solo resultado para ese título y año
      if (!m) return { t: [], i: 0 };
      id = m.id;
    }
    const r = await api(`/${tv ? 'tv' : 'movie'}/${id}`, { append_to_response: 'keywords,credits,translations' }), k = r.keywords || {};
    const kws = (k.keywords || k.results || []).map(x => llano(x.name)).join(' | ');
    // Título original y en inglés: van con el reparto (`rep`), que es donde ya buscan la web y la app. Se guardan también sin signos («Spider-Man» → «Spider Man», «SpiderMan»)
    const en = (((r.translations || {}).translations || []).find(x => x.iso_639_1 === 'en') || {}).data || {};
    const otros = [...new Set([r.original_title || r.original_name, en.title || en.name].filter(x => x && /[a-z]/i.test(x) && llano(x).trim() !== t)
      .flatMap(x => [x, x.replace(/['’.]/g, '').replace(/[^\p{L}\p{N}]+/gu, ' '), x.replace(/[-'’.]/g, '').replace(/[^\p{L}\p{N}]+/gu, ' ')]).map(x => x.replace(/[|,]/g, ' ').replace(/\s+/g, ' ').trim()))];
    const textos = llano([r.original_title, en.title, r.overview, en.overview].join(' ')); // para las filas de temporada: a veces solo la sinopsis de TMDB dice que es navideña
    const c = r.belongs_to_collection;
    // Reparto principal y dirección: no se muestran, solo sirven para que el buscador encuentre por actor o director
    const cr = r.credits || {}, gente = [...(cr.crew || []).filter(x => x.job === 'Director'), ...(r.created_by || []), ...(cr.cast || []).slice(0, 12)].map(x => String(x.name || '').replace(/[|,]/g, ' ').trim()).filter(Boolean);
    // Para la trivia de los créditos (solo películas): dirección y reparto principal con su personaje
    const per = x => { const c = String(x.character || '').split('/')[0].replace(/\([^)]*\)/g, '').trim(); return c.length > 1 && c.length <= 28 && !/self|himself|herself|narrator|uncredited|voice|\d/i.test(c) && c !== x.name ? c : ''; };
    const fic = tv ? null : { d: (cr.crew || []).filter(x => x.job === 'Director').slice(0, 2).map(x => x.name), c: (cr.cast || []).slice(0, 6).map(x => [x.name, per(x)]) };
    return { i: Number(id) || 0, c: fic && (fic.d.length || fic.c.length) ? fic : null, r: [...new Set([...gente, ...otros])].join(', '), t: Object.keys(TEMAS).filter(n => TEMAS[n].kw.test(kws) || TEMAS[n].txt.test(textos)), ...(c && c.id ? { s: c.id, n: String(c.name || '').slice(0, 80), e: r.release_date || '' } : {}) };
  };
  let preg = 0, fallos = 0;
  const cola = [...lista];
  await Promise.all(Array.from({ length: 6 }, async () => {
    for (let p; (p = cola.shift());) {
      const f = firma(p), a = antes.get(p.id);
      if (a && a.f === f && (!isSerie(p) || 'i' in a)) p.tk = a;
      else if (key && fallos < 8) { try { preg++; p.tk = { f, ...await deTmdb(p) }; } catch { fallos++; if (a) p.tk = a; } } // si falla, sigue con lo que ya sabía y se intenta en la próxima actualización
      else if (a) p.tk = a;
    }
  }));
  for (const p of lista) { delete p.rep; delete p.fic; if (p.tk && 'r' in p.tk) { const { r, c, ...tk } = p.tk; p.tk = tk; if (r) p.rep = r; if (c) p.fic = c; } }
  // Series en emisión: una vez al día se le pregunta a TMDB qué episodios faltan. Se agregan como «anunciados» solo a catalogo.json (no a Firestore):
  // con eso la web y la app muestran la serie en su fila, con la fecha, y la quitan al terminar la temporada. Lo que se anuncie a mano en el panel manda.
  const hoy = new Date(Date.now() - 5 * 36e5).toISOString().slice(0, 10), masDias = n => new Date(Date.now() + n * 864e5).toISOString().slice(0, 10);
  const alAire = [], sinId = [];
  const colaS = lista.filter(isSerie);
  await Promise.all(Array.from({ length: 6 }, async () => {
    for (let p; (p = colaS.shift());) {
      if (!p.tk) continue;
      if (!p.tk.i) { if ('i' in p.tk) sinId.push(p.titulo); continue; }
      if (key && p.tk.d !== hoy) {
        try {
          const r = await api('/tv/' + p.tk.i), x = r.next_episode_to_air;
          let eps = [];
          if (x && x.air_date && x.season_number > 0 && x.air_date <= masDias(45)) {
            let l = [x];
            try { l = (await api(`/tv/${p.tk.i}/season/${x.season_number}`)).episodes || l; } catch { }
            eps = l.filter(e => /^\d{4}-\d{2}-\d{2}$/.test(e.air_date || '') && e.air_date >= hoy).slice(0, 30)
              .map(e => [x.season_number, e.episode_number, e.air_date, /^(episod(e|io)|cap[ií]tulo)\s*\d+$/i.test(String(e.name || '').trim()) ? '' : String(e.name || '').slice(0, 120)]);
          }
          p.tk = { ...p.tk, d: hoy }; if (eps.length) p.tk.x = eps; else delete p.tk.x;
        } catch { } // sin respuesta: se queda lo último que se supo
      }
      for (const [t, n, f, titulo] of p.tk.x || []) {
        if (f < hoy) continue;
        const ts = Array.isArray(p.temporadas) ? p.temporadas : (p.temporadas = []);
        let T = ts.find((y, k) => (Number(y.n) || k + 1) === t);
        if (!T) ts.push(T = { n: t, episodios: [] });
        const es = Array.isArray(T.episodios) ? T.episodios : (T.episodios = []), ya = es.find((y, k) => (Number(y.n) || k + 1) === n);
        if (!ya) es.push({ n, titulo, servidores: [], espera: true, estreno: f, auto: true });
        else if (ya.espera && !ya.estreno) ya.estreno = f;
      }
      if ((p.tk.x || []).some(y => y[2] >= hoy)) alAire.push(`${p.titulo} (T${p.tk.x[0][0]}E${p.tk.x[0][1]}, ${p.tk.x[0][2]})`);
    }
  }));
  console.log(`Series en emisión: ${alAire.join('; ') || 'ninguna'}.${sinId.length ? ` Sin encontrar en TMDB: ${sinId.join('; ')}.` : ''}`);
  const cuenta = {};
  for (const p of lista) {
    const temas = {};
    for (const [n, d] of Object.entries(TEMAS)) {
      let v = d.txt.test(llano(p.titulo)) ? { p: 3 } : null;
      if (!v && isSerie(p)) { // serie con un capítulo especial: la tarjeta abre ese episodio
        for (const [i, t] of (p.temporadas || []).entries()) {
          const j = (t.episodios || []).findIndex(e => (e.servidores || []).length && d.txt.test(llano(e.titulo)));
          if (j >= 0) { v = { p: 2, t: Number(t.n) || i + 1, e: Number(t.episodios[j].n) || j + 1 }; break; }
        }
      }
      if (!v && d.txt.test(llano(p.sinopsis))) v = { p: 2 };
      if (!v && (((p.tk && p.tk.t) || []).includes(n) || (d.gen && d.gen.test(llano(p.generos))))) v = { p: 1 };
      if (v) { temas[n] = v; cuenta[n] = (cuenta[n] || 0) + 1; }
    }
    if (Object.keys(temas).length) p.temas = temas; else delete p.temas;
  }
  // Sagas: solo si hay 2 o más películas de la misma en el catálogo; en orden de estreno
  const sagas = new Map();
  for (const p of lista) { delete p.saga; if (p.tk && p.tk.s) sagas.set(p.tk.s, [...(sagas.get(p.tk.s) || []), p]); }
  let nSagas = 0;
  const conSerie = [];
  // TMDB solo agrupa películas. Una serie se une a la saga cuando su título empieza por el nombre de la saga («Harry Potter», «The Witcher: …»)
  const seriesLl = lista.filter(isSerie).map(p => ({ p, t: llano(p.titulo).replace(/[^a-z0-9]+/g, ' ').trim() }));
  for (const [id, l] of sagas) {
    if (l.length < 2) continue;
    nSagas++;
    const orden = p => p.tk.e || String(p.anio || '9999');
    const nombre = l[0].tk.n.replace(/\s*[-–:(]*\s*\b(la )?(colecci[oó]n|collection|saga|trilog[ií]a)\b( de)?\s*[)]?\s*/gi, ' ').trim() || l[0].titulo;
    l.sort((a, b) => orden(a).localeCompare(orden(b))).forEach((p, i) => { p.saga = { id, n: nombre, o: i + 1 }; });
    const nl = llano(nombre).replace(/[^a-z0-9]+/g, ' ').trim();
    if (nl.length >= 4) seriesLl.filter(x => !x.p.saga && (x.t === nl || x.t.startsWith(nl + ' '))).sort((a, b) => String(a.p.anio).localeCompare(String(b.p.anio))).forEach((x, i) => { x.p.saga = { id, n: nombre, o: l.length + i + 1 }; conSerie.push(`${x.p.titulo} → ${nombre}`); });
  }
  console.log(`Sagas: ${nSagas}.${conSerie.length ? ` Series unidas a una saga: ${conSerie.join('; ')}.` : ''}`);
  const nav = lista.filter(p => p.temas && p.temas.navidad).sort((a, b) => b.temas.navidad.p - a.temas.navidad.p).map(p => p.titulo), sinT = lista.filter(p => p.tk && !p.tk.i && !isSerie(p)).map(p => p.titulo);
  console.log(`Navidad (${nav.length}): ${nav.join('; ')}.`);
  if (sinT.length) console.log(`Películas sin encontrar en TMDB (${sinT.length}): ${sinT.join('; ')}.`);
  console.log(`Filas de temporada: ${Object.entries(cuenta).map(([k, n]) => `${k} ${n}`).join(', ') || 'sin títulos'}. TMDB: ${preg} consulta(s)${fallos ? `, ${fallos} con error` : ''}${key ? '' : ' (sin clave: solo por título, sinopsis y género)'}.`);
}
try { await ponerTemas(all); } catch (e) { console.warn('Filas de temporada: no se pudieron calcular (' + e.message + ').'); }

// catalogo.json: incluye programadas (la app las oculta hasta su hora, igual que con Firestore)
wr('catalogo.json', JSON.stringify({ peliculas: all.filter(p => safeId(p.id)) }));

// Próximas: estrenos populares que se acercan (TMDB). Se actualiza una vez al día; sin clave de TMDB se omite.
async function proximos() {
  const key = (process.env.TMDB_API_KEY || CFG.TMDB_API_KEY || '').trim();
  if (!key) return console.log('Próximas: sin clave de TMDB, se omite (ver README).');
  const hoy = new Date().toISOString().slice(0, 10);
  try { const j = JSON.parse(rd('proximos.json')); if (j.actualizado === hoy && Array.isArray(j.series) && j.series.length) return console.log('Próximas: ya actualizadas hoy.'); } catch { }
  const base = (process.env.TMDB_URL || 'https://api.themoviedb.org/3').replace(/\/+$/, '');
  const headers = key.length > 40 ? { Authorization: `Bearer ${key}` } : {};
  const api = async (p, q = {}) => {
    const u = new URL(base + p);
    for (const [k, v] of Object.entries({ language: CFG.LANG || 'es-MX', ...q })) u.searchParams.set(k, v);
    if (!headers.Authorization) u.searchParams.set('api_key', key);
    const r = await fetch(u, { headers });
    if (!r.ok) throw new Error(`TMDB ${p} → ${r.status}`);
    return r.json();
  };
  try {
    const hasta = new Date(Date.now() + 180 * 864e5).toISOString().slice(0, 10);
    const [gl, d] = await Promise.all([
      api('/genre/movie/list'),
      api('/discover/movie', { include_adult: 'false', sort_by: 'popularity.desc', 'primary_release_date.gte': hoy, 'primary_release_date.lte': hasta, page: '1' })
    ]);
    const gm = new Map((gl.genres || []).map(g => [g.id, g.name]));
    const out = [];
    for (const m of (d.results || []).filter(m => m.poster_path && m.title && m.release_date).slice(0, 20)) {
      let trailer = '';
      try {
        const v = (await api(`/movie/${m.id}/videos`, { include_video_language: 'es,en,null' })).results || [];
        const yt = v.filter(x => x.site === 'YouTube' && x.type === 'Trailer' && /^[\w-]{6,20}$/.test(x.key));
        trailer = (yt.find(x => x.iso_639_1 === 'es') || yt[0] || {}).key || '';
      } catch { }
      out.push({ id: m.id, titulo: m.title, fecha: m.release_date, sinopsis: cut(m.overview, 400), poster: 'https://image.tmdb.org/t/p/w342' + m.poster_path, generos: (m.genre_ids || []).map(i => gm.get(i)).filter(Boolean).slice(0, 3).join(', '), trailer });
    }
    // Series: estrenos (primer episodio) de los próximos 6 meses
    const outS = [];
    try {
      const [gt, dt] = await Promise.all([
        api('/genre/tv/list'),
        api('/discover/tv', { include_adult: 'false', sort_by: 'popularity.desc', 'first_air_date.gte': hoy, 'first_air_date.lte': hasta, page: '1' })
      ]);
      const gmt = new Map((gt.genres || []).map(g => [g.id, g.name]));
      let tv = dt.results || [];
      // Las series se anuncian con menos antelación que las películas: si salen pocas, se amplía la búsqueda a 12 meses
      if (tv.length < 6) {
        const hasta2 = new Date(Date.now() + 365 * 864e5).toISOString().slice(0, 10);
        try { tv = [...tv, ...((await api('/discover/tv', { sort_by: 'popularity.desc', 'first_air_date.gte': hoy, 'first_air_date.lte': hasta2, page: '1' })).results || []).filter(x => !tv.some(y => y.id === x.id))]; } catch { }
      }
      console.log(`Próximas (series): TMDB devolvió ${tv.length} candidata(s).`);
      for (const m of tv.filter(m => m.poster_path && m.name && m.first_air_date).slice(0, 20)) {
        let trailer = '';
        try {
          const v = (await api(`/tv/${m.id}/videos`, { include_video_language: 'es,en,null' })).results || [];
          const yt = v.filter(x => x.site === 'YouTube' && x.type === 'Trailer' && /^[\w-]{6,20}$/.test(x.key));
          trailer = (yt.find(x => x.iso_639_1 === 'es') || yt[0] || {}).key || '';
        } catch { }
        outS.push({ id: m.id, titulo: m.name, fecha: m.first_air_date, sinopsis: cut(m.overview, 400), poster: 'https://image.tmdb.org/t/p/w342' + m.poster_path, generos: (m.genre_ids || []).map(i => gmt.get(i)).filter(Boolean).slice(0, 3).join(', '), trailer });
      }
    } catch (e) { console.warn('Próximas (series): no se pudieron leer (' + e.message + ').'); }
    if (out.length || outS.length) { wr('proximos.json', JSON.stringify({ actualizado: hoy, peliculas: out, series: outS })); console.log(`Próximas: ${out.length} película(s) y ${outS.length} serie(s).`); }
    else console.warn('Próximas: TMDB no devolvió estrenos; se conserva el archivo anterior.');
  } catch (e) { console.warn('Próximas: no se pudo actualizar (' + e.message + '); se conserva el archivo anterior.'); }
}
await proximos();

// páginas por película (se regeneran enteras: la carpeta p/ es 100 % generada)
fs.rmSync(path.join(ROOT, 'p'), { recursive: true, force: true });
for (const p of pub) wr(`p/${p.id}/index.html`, page(p));

// sitemap + robots
if (SITE) {
  const d = m => new Date(m || Date.now()).toISOString().slice(0, 10);
  wr('sitemap.xml', `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n  <url><loc>${SITE}/</loc><lastmod>${d(pub[0] && (pub[0].actualizado || pub[0].creado))}</lastmod></url>\n${pub.map(p => `  <url><loc>${SITE}/p/${encodeURIComponent(p.id)}/</loc><lastmod>${d(p.actualizado || p.creado)}</lastmod></url>`).join('\n')}\n</urlset>\n`);
  wr('robots.txt', `User-agent: *\nAllow: /\n\nSitemap: ${SITE}/sitemap.xml\n`);
} else console.warn('Aviso: sin SITE_URL (config.js) no se generan sitemap.xml, robots.txt ni enlaces canónicos.');

// index.html: bloque de cabecera + og:image
let html = rd('index.html');
const fijo = pub.filter(p => p.fijado > 0).sort((a, b) => b.fijado - a.fijado)[0] || null; // título fijado en el banner desde el panel
const first = fijo || [...pub].sort((a, b) => (b.creado || 0) - (a.creado || 0))[0]; // la portada del inicio: el título fijado o, si no hay, lo último publicado (igual que el carrusel de app.js)
const hero = first && (https(first.fondo) || https(first.poster));
const block = [
  SITE ? `<link rel="canonical" href="${SITE}/">\n  <meta property="og:url" content="${SITE}/">` : '',
  '<link rel="preload" href="catalogo.json" as="fetch" crossorigin="anonymous">',
  // Portada: en el celular se precarga la versión de 780 px (la misma que usa app.js); en pantallas grandes, la de 1280 px
  hero ? (/image\.tmdb\.org\/t\/p\/w\d+\//.test(hero)
    ? `<link rel="preload" href="${esc(hero.replace(/\/t\/p\/w\d+\//, '/t/p/w780/'))}" as="image" fetchpriority="high" media="(max-width: 900px)">\n  <link rel="preload" href="${esc(hero.replace(/\/t\/p\/w\d+\//, '/t/p/w1280/'))}" as="image" fetchpriority="high" media="(min-width: 901px)">`
    : `<link rel="preload" href="${esc(hero)}" as="image" fetchpriority="high">`) : '',
  SITE ? `<script type="application/ld+json">${JSON.stringify({ '@context': 'https://schema.org', '@type': 'WebSite', name: 'Pelipe.online', url: SITE + '/', inLanguage: 'es' })}</script>` : ''
].filter(Boolean).join('\n  ');
html = html.replace(/<!--build:head-->[\s\S]*?<!--\/build:head-->/, `<!--build:head-->\n  ${block}\n  <!--/build:head-->`);
// Primer banner del inicio ya escrito en el HTML: la imagen y el texto se pintan sin esperar al JavaScript (mejora el LCP).
// app.js lo reemplaza por el carrusel real en cuanto carga; el marcado usa las mismas clases, así que no se nota el cambio.
const fmtDur = m => { m = Number(m); if (!m) return ''; const h = Math.floor(m / 60), r = m % 60; return h ? `${h} h${r ? ' ' + r + ' min' : ''}` : `${r} min`; };
let pre = '';
if (first) {
  const bg = hero || '';
  const w = n => esc(bg.replace(/\/t\/p\/w\d+\//, `/t/p/w${n}/`));
  const isT = /image\.tmdb\.org\/t\/p\/w\d+\//.test(bg);
  const g0 = String(first.generos || '').split(',').map(s => s.trim()).filter(Boolean)[0] || '';
  const style = bg ? (isT
    ? `<style>#pre-slider .hero-bg{background-image:url('${w(780)}')}@media(min-width:901px){#pre-slider .hero-bg{background-image:url('${w(1280)}')}}</style>`
    : `<style>#pre-slider .hero-bg{background-image:url('${esc(bg)}')}</style>`) : '';
  pre = `${style}<section class="hero slider" id="pre-slider" data-pre data-nosnippet aria-label="Películas y series recientes"><article class="slide on">${bg ? `<div class="hero-bg ${https(first.fondo) ? '' : 'blur'}"></div>` : ''}<div class="hero-in"><span class="tag">${fijo ? 'Destacada' : 'Lo más nuevo'}</span><h1>${esc(first.titulo)}</h1><div class="meta-line"><span>${esc(first.anio || '')}</span>${first.duracion ? `<span>${esc(fmtDur(first.duracion))}</span>` : ''}${isSerie(first) ? `<span>${(first.temporadas || []).length} temporada${(first.temporadas || []).length === 1 ? '' : 's'}</span>` : ''}<span class="chip q">HD</span>${g0 ? `<span class="chip">${esc(g0.charAt(0).toUpperCase() + g0.slice(1))}</span>` : ''}</div><p>${esc(first.sinopsis || '')}</p><div class="actions"><a class="btn" href="#/ver/${encodeURIComponent(first.id)}">${PLAY} Ver ${isSerie(first) ? 'serie' : 'película'}</a></div></div></article></section>`;
}
if (/<!--build:hero-->/.test(html)) html = html.replace(/<!--build:hero-->[\s\S]*?<!--\/build:hero-->/, `<!--build:hero-->${pre}<!--/build:hero-->`);
else console.warn('Aviso: index.html no tiene <!--build:hero--> dentro de <main>; no se escribe el banner del inicio.');
// La miniatura lleva ?v=huella: si cambias og.jpg, la dirección cambia sola y Facebook/WhatsApp la vuelven a descargar
let ogV = ''; try { ogV = '?v=' + createHash('md5').update(fs.readFileSync(path.join(ROOT, 'og.jpg'))).digest('hex').slice(0, 8); } catch { }
if (SITE) html = html.replace(/(property="og:image" content=")[^"]*(")/, `$1${SITE}/og.jpg${ogV}$2`);
wr('index.html', html);

console.log(`Listo: ${all.length} película(s) en catalogo.json, ${pub.length} página(s) en p/${SITE ? ', sitemap.xml y robots.txt' : ''}.`);
