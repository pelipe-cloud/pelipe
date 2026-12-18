// Salud del catálogo (solo administrador): revisa el catálogo y marca lo que falta o está roto.
// Archivo independiente para no tocar app.js. Se usa con:  import { saludPage } from './admin-salud.js';
//   saludPage(contenedor, listaDeTitulosSinFiltrar, { esc, onOpen })
const IMG_RE = /^https?:\/\//i;

const urlsOf = x => {
  const out = [];
  if (Array.isArray(x.servidores)) x.servidores.forEach(s => { if (s && s.u) out.push(String(s.u)); });
  if (!out.length && x.url) out.push(String(x.url));
  return out;
};


// Un MP4 con dos audios necesita DOS líneas: lat (#a=0) y ensub (#a=1). Devuelve avisos si falta una.
const dualFalta = x => {
  const sv = (Array.isArray(x.servidores) ? x.servidores : []).filter(s => s && s.u);
  const base = u => String(u).split('#')[0];
  const tiene = (u, n) => new RegExp('#(?:.*&)?a=' + n + '(?:&|$)').test(String(u));
  const out = [];
  const bases = [...new Set(sv.filter(s => /#(?:.*&)?a=\d/.test(String(s.u))).map(s => base(s.u)))];
  for (const b of bases) {
    const g = sv.filter(s => base(s.u) === b);
    const lat = g.some(s => tiene(s.u, 0)), en = g.some(s => tiene(s.u, 1));
    if (lat && !en) out.push('tiene la línea lat (#a=0) pero falta la de English (ensub, #a=1): no saldrá el audio original');
    if (en && !lat) out.push('tiene la línea English (#a=1) pero falta la de Latino (lat, #a=0)');
  }
  return out;
};

// Revisión sin red: campos que faltan
export function revisar(items) {
  const probs = []; // { id, titulo, nivel: 'alto'|'medio'|'bajo', texto, url? }
  const ids = new Map();
  for (const p of items) {
    if (!p || !p.id) continue;
    const t = p.titulo || p.id, serie = p.tipo === 'serie';
    const add = (nivel, texto, url) => probs.push({ id: p.id, titulo: t, nivel, texto, url });
    if (ids.has(p.id)) add('alto', 'Id repetido en el catálogo'); else ids.set(p.id, 1);
    if (!p.sinopsis) add('medio', 'Sin sinopsis');
    if (!p.poster || !IMG_RE.test(p.poster)) add('alto', 'Sin póster');
    if (!p.fondo) add('bajo', 'Sin imagen de fondo');
    if (!p.anio) add('bajo', 'Sin año');
    if (!p.generos) add('medio', 'Sin géneros (no aparece en categorías)');
    if (p.publicarEn && p.publicarEn > Date.now()) add('bajo', 'Programado para ' + new Date(p.publicarEn).toLocaleString('es'));
    if (!serie) {
      const u = urlsOf(p);
      if (!u.length) add('alto', 'Sin enlace de video');
      u.forEach(x => { if (!/^https:\/\//i.test(x)) add('medio', 'Enlace sin https', x); });
      if (!Array.isArray(p.subtitulos) || !p.subtitulos.length) add('bajo', 'Sin subtítulos');
      dualFalta(p).forEach(m => add('alto', 'Película: ' + m));
    } else {
      const ts = Array.isArray(p.temporadas) ? p.temporadas : [];
      if (!ts.length) add('alto', 'Serie sin temporadas');
      let sinSin = 0, sinVid = 0, total = 0, sinSub = 0;
      for (const te of ts) {
        const eps = Array.isArray(te.episodios) ? te.episodios : [];
        const nums = eps.map(e => Number(e.n)).filter(Boolean).sort((a, b) => a - b);
        for (let i = 1; i < nums.length; i++) if (nums[i] - nums[i - 1] > 1) { add('medio', `T${te.n}: salto de episodios (${nums[i - 1]} → ${nums[i]})`); break; }
        for (const e of eps) {
          total++;
          const u = urlsOf(e);
          if (!u.length) { sinVid++; add('alto', `T${te.n} E${e.n}: sin enlace de video`); }
          u.forEach(x => { if (!/^https:\/\//i.test(x)) add('medio', `T${te.n} E${e.n}: enlace sin https`, x); });
          dualFalta(e).forEach(m => add('alto', `T${te.n} E${e.n}: ${m}`));
          if (!e.sinopsis) sinSin++;
          if (e.subtitulos !== undefined && !(e.subtitulos || []).length) sinSub++;
        }
      }
      if (sinSin) add('bajo', `${sinSin} de ${total} episodios sin sinopsis`);
    }
  }
  return probs;
}

// Revisión con red: pide solo el primer byte de cada enlace directo
export async function comprobarEnlaces(items, progreso, cancelado) {
  const jobs = [];
  for (const p of items) {
    if (!p || !p.id) continue;
    const t = p.titulo || p.id;
    if (p.tipo === 'serie') {
      (p.temporadas || []).forEach(te => (te.episodios || []).forEach(e => urlsOf(e).forEach(u => jobs.push({ id: p.id, titulo: t, et: `T${te.n} E${e.n}`, u }))));
    } else urlsOf(p).forEach(u => jobs.push({ id: p.id, titulo: t, et: '', u }));
  }
  const malos = [], dudosos = [];
  let hecho = 0, i = 0;
  const directo = u => /\.(mp4|m4v|webm|mkv|m3u8|mov)(\?|#|$)/i.test(u) || /media\.pelipe\.online/i.test(u);
  async function uno(j) {
    if (!directo(j.u)) { dudosos.push({ ...j, texto: 'Enlace externo (no se puede comprobar desde el navegador)' }); return; }
    try {
      const c = new AbortController(), to = setTimeout(() => c.abort(), 12000);
      const r = await fetch(j.u, { headers: { Range: 'bytes=0-0' }, signal: c.signal });
      clearTimeout(to);
      if (!(r.ok || r.status === 206)) malos.push({ ...j, texto: 'Respondió ' + r.status });
    } catch (e) {
      dudosos.push({ ...j, texto: 'Sin respuesta (caído o bloqueado por CORS)' });
    }
  }
  async function worker() {
    while (i < jobs.length && !(cancelado && cancelado())) {
      const j = jobs[i++];
      await uno(j);
      hecho++;
      if (progreso) progreso(hecho, jobs.length);
    }
  }
  await Promise.all([worker(), worker(), worker(), worker()]);
  return { malos, dudosos, total: jobs.length, hecho };
}

export function saludPage(box, items, o = {}) {
  const esc = o.esc || (s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])));
  const probs = revisar(items);
  const por = { alto: [], medio: [], bajo: [] };
  probs.forEach(p => por[p.nivel].push(p));
  const titulosConProblema = new Set(probs.map(p => p.id)).size;
  const fila = p => `<div class="rep"><div><b><a href="#/ver/${encodeURIComponent(p.id)}">${esc(p.titulo)}</a></b> · ${esc(p.texto)}</div>${p.url ? `<div class="muted" style="font-size:.8rem;word-break:break-all">${esc(p.url)}</div>` : ''}</div>`;
  const grupo = (tit, l, abierto) => `<details class="panel wide"${abierto ? ' open' : ''}><summary><h2 style="display:inline">${tit} (${l.length})</h2></summary>${l.length ? l.map(fila).join('') : '<p class="muted">Nada por aquí.</p>'}</details>`;
  box.innerHTML = `<div class="wrap admin"><h1>Salud del catálogo</h1>
    <p class="muted" style="max-width:70ch;margin:6px 0 16px">Revisa ${items.length} títulos: ${titulosConProblema} tienen algo por corregir. «Importante» es lo que impide ver o encontrar el título.</p>
    ${grupo('Importante', por.alto, true)}${grupo('Conviene arreglar', por.medio, false)}${grupo('Detalles', por.bajo, false)}
    <section class="panel wide"><h2>Comprobar enlaces de video</h2>
      <p class="muted" style="font-size:.85rem">Pide solo el primer byte de cada enlace directo (R2 o archivos .mp4/.m3u8). Puede tardar varios minutos en catálogos grandes.</p>
      <p><button class="btn sm" id="sl-go">Comprobar enlaces</button> <button class="btn ghost sm" id="sl-stop" style="display:none">Detener</button> <span id="sl-pr" class="muted"></span></p>
      <div id="sl-res"></div></section></div>`;
  const go = box.querySelector('#sl-go'), stop = box.querySelector('#sl-stop'), pr = box.querySelector('#sl-pr'), res = box.querySelector('#sl-res');
  let parar = false;
  stop.onclick = () => { parar = true; };
  go.onclick = async () => {
    parar = false; go.style.display = 'none'; stop.style.display = ''; res.innerHTML = '';
    const r = await comprobarEnlaces(items, (h, t) => { pr.textContent = `${h} de ${t}`; }, () => parar);
    go.style.display = ''; stop.style.display = 'none';
    pr.textContent = `Listo: ${r.hecho} de ${r.total} revisados.`;
    const f = x => `<div class="rep"><b>${esc(x.titulo)}</b>${x.et ? ' · ' + esc(x.et) : ''} · ${esc(x.texto)}<div class="muted" style="font-size:.8rem;word-break:break-all">${esc(x.u)}</div></div>`;
    res.innerHTML = `<h3>Rotos (${r.malos.length})</h3>${r.malos.length ? r.malos.map(f).join('') : '<p class="muted">Ninguno respondió con error.</p>'}
      <details><summary><b>Sin respuesta o no comprobables (${r.dudosos.length})</b></summary>${r.dudosos.map(f).join('')}</details>`;
  };
}
