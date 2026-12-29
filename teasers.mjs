// Crea teasers de 10 s (sin audio, 720p, ~2 MB) para las peliculas/series que aun no tienen,
// y los sube a R2 en teasers/<id>.mp4. Solo lee el trozo necesario del video, no lo baja entero.
// 2.98: si el video de origen es HDR (BT.2020 con PQ o HLG: Dolby Vision / HDR10) se pasa a SDR (BT.709) con tone-mapping.
// Un teaser que sale marcado HDR va a tirones en el Chromecast / TV Box, asi que nunca se sube uno marcado HDR.
import { execFileSync } from 'node:child_process';
import { mkdirSync, existsSync, statSync, unlinkSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const BASE = 'https://pelipe.online/catalogo.json';
const MEDIA = 'https://media.pelipe.online/teasers/';
const MAX = parseInt(process.env.MAX || '40', 10);
const SEG = 10, DESDE = 0.25;
const SOLO = (process.env.SOLO || '').toLowerCase();
const REHACER_HDR = process.env.REHACER_HDR === '1'; // tambien rehace los teasers ya subidos que estan marcados HDR
const directo = (u) => /\.(mp4|m4v|webm|mkv|mov|m3u8)(\?|$)/i.test(u || '') || /^https:\/\/(media\.pelipe\.online|[a-z0-9-]+\.r2\.dev)\//i.test(u || '');
const esHdr = (t) => /smpte2084|arib-std-b67/i.test(t || '');

function transferencia(u) {
  try {
    return execFileSync('ffprobe', ['-v', 'error', '-select_streams', 'v:0', '-show_entries', 'stream=color_transfer', '-of', 'default=nw=1:nk=1', u], { timeout: 90000 }).toString().trim().split('\n')[0];
  } catch { return ''; }
}

// Crea out (SEG s, 1280x720, sin audio) desde la URL u a partir del segundo ini. Devuelve 'sdr', 'hdr->sdr' o 'hdr->etiqueta' (sin tone-mapping).
export function crearTeaser(u, ini, out) {
  const ct = transferencia(u);
  const hdr = esHdr(ct);
  const base = 'scale=1280:720:force_original_aspect_ratio=increase,crop=1280:720,setsar=1';
  const fades = `fade=t=in:st=0:d=0.5,fade=t=out:st=${SEG - 0.7}:d=0.7`;
  const enc = ['-c:v', 'libx264', '-preset', 'veryfast', '-crf', '26', '-maxrate', '1600k', '-bufsize', '3200k', '-pix_fmt', 'yuv420p', '-movflags', '+faststart'];
  const tags = ['-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', '-color_range', 'tv'];
  const run = (vf, extra) => execFileSync('ffmpeg', ['-y', '-v', 'error', '-ss', String(ini), '-i', u, '-t', String(SEG), '-an', '-sn', '-dn', '-vf', vf, ...enc, ...extra, out], { timeout: 240000 });
  let modo = 'sdr';
  if (hdr) {
    const tin = /arib/i.test(ct) ? 'arib-std-b67' : 'smpte2084';
    const tm = `zscale=tin=${tin}:min=bt2020nc:pin=bt2020:rin=tv:t=linear:npl=100,format=gbrpf32le,zscale=p=bt709,tonemap=tonemap=hable:desat=0,zscale=t=bt709:m=bt709:r=tv`;
    try { run(`${base},${tm},format=yuv420p,${fades}`, tags); modo = 'hdr->sdr'; }
    catch { run(`${base},format=yuv420p,${fades}`, tags); modo = 'hdr->etiqueta'; } // sin zscale: colores algo apagados, pero ya sin la marca HDR
  } else run(`${base},format=yuv420p,${fades}`, []);
  if (!existsSync(out) || statSync(out).size < 20000) throw new Error('salida vacia');
  if (esHdr(transferencia(out))) { try { unlinkSync(out); } catch { } throw new Error('el teaser sigue marcado HDR'); }
  return modo;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const cat = await (await fetch(BASE + '?t=' + Date.now())).json();
  const todos = (cat.peliculas || []).filter((p) => p.id);
  let lista = todos.slice();
  if (SOLO) lista = lista.filter((p) => (p.titulo || '').toLowerCase().includes(SOLO));

  function origenes(p) {
    let srv = [];
    if (p.tipo === 'serie') {
      for (const t of p.temporadas || []) {
        for (const e of t.episodios || []) srv = srv.concat(e.servidores || []);
        if (srv.length) break;
      }
    } else srv = p.servidores || [];
    const r = srv.filter((x) => x && directo(x.u)).map((x) => x.u);
    if (directo(p.url)) r.push(p.url);
    return [...new Set(r)].map((u) => { try { const h = new URL(u); h.hash = ''; return h.href; } catch { return u; } });
  }

  // 'no' = no existe, 'ok' = existe y esta bien, 'hdr' = existe pero esta marcado HDR (solo se mira con REHACER_HDR=1)
  async function estado(id, mirarHdr = true) {
    let existe = false;
    try { const r = await fetch(MEDIA + id + '.mp4?c=' + Date.now(), { method: 'HEAD' }); existe = r.ok && Number(r.headers.get('content-length') || 0) > 20000; } catch { }
    if (!existe) return 'no';
    if (REHACER_HDR && mirarHdr && esHdr(transferencia(MEDIA + id + '.mp4?c=' + Date.now()))) return 'hdr';
    return 'ok';
  }

  // Azar para que un titulo con problemas no bloquee a los demas
  lista.sort(() => Math.random() - 0.5);
  mkdirSync('out', { recursive: true });
  let hechos = 0, fallos = 0, aSdr = 0;
  const problemas = [];
  for (const p of lista) {
    if (hechos >= MAX) break;
    const est = await estado(p.id);
    if (est === 'ok') continue;
    const us = origenes(p);
    if (!us.length) { problemas.push(`${p.titulo} [${p.id}]: sin enlace de video directo`); continue; }
    let ok = false, motivo = '';
    for (const u of us) {
      try {
        let dur = parseFloat(execFileSync('ffprobe', ['-v', 'error', '-show_entries', 'format=duration', '-of', 'default=nw=1:nk=1', u], { timeout: 90000 }).toString());
        if (!(dur > 0)) dur = 0;
        const ini = dur > 60 ? Math.max(5, Math.floor(dur * DESDE)) : 0;
        const out = `out/${p.id}.mp4`;
        const modo = crearTeaser(u, ini, out);
        if (modo !== 'sdr') aSdr++;
        console.log('ok', p.titulo, (statSync(out).size / 1048576).toFixed(1) + ' MB', modo === 'sdr' ? '' : '[' + modo + ']', est === 'hdr' ? '(reemplaza uno HDR)' : '');
        ok = true;
        break;
      } catch (e) {
        motivo = String((e.stderr && e.stderr.toString()) || e.message).trim().split('\n').slice(-1)[0].slice(0, 160);
      }
    }
    if (ok) hechos++;
    else { fallos++; problemas.push(`${p.titulo} [${p.id}]: ${motivo}`); }
  }
  // Lista de titulos que tienen teaser (teasers/index.json): la app la usa para saber cuales mostrar
  try {
    const ids = [];
    for (let i = 0; i < todos.length; i += 10) {
      const si = await Promise.all(todos.slice(i, i + 10).map(async (p) => existsSync(`out/${p.id}.mp4`) || (await estado(p.id, false)) !== 'no'));
      si.forEach((v, k) => { if (v) ids.push(todos[i + k].id); });
    }
    if (ids.length) writeFileSync('out/index.json', JSON.stringify({ ids, t: Date.now() }));
    console.log(`Indice de teasers: ${ids.length} de ${todos.length} titulos`);
    const sin = todos.filter((p) => !ids.includes(p.id));
    if (sin.length) console.log('SIN TEASER: ' + sin.map((p) => p.titulo).join(', '));
  } catch (e) { console.log('No se pudo escribir el indice:', e.message); }
  console.log(`Teasers creados: ${hechos} (HDR pasados a SDR: ${aSdr}), fallos: ${fallos}`);
  if (problemas.length) console.log('PROBLEMAS:\n- ' + problemas.join('\n- '));
}
