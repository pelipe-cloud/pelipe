/* Final del video: «Porque viste esto, te puede interesar…» y, en películas, una trivia a un lado de los créditos.
   Las preguntas salen solas de los datos de TMDB que guarda build.mjs (`fic` y `rep` en catalogo.json); no hay que escribir nada.
   La persona puede ignorarla (los créditos siguen), saltarla o cerrarla. */
import { ic } from './iconos.js';
const lim = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
const mezcla = a => { a = [...a]; for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
const actores = p => ((p.fic && p.fic.c) || []).map(x => x[0]);

/** Hasta 3 preguntas de la película p: [{ q, ops: [3 textos], ok: índice }]. cat = catálogo completo. */
export function preguntas(p, cat) {
  const f = p.fic || {}, dir = f.d || [], act = actores(p), y = Number(p.anio) || 0, hoy = new Date().getFullYear();
  const otras = mezcla((cat || []).filter(x => x.id !== p.id && x.tipo !== 'serie'));
  const anim = /animaci/.test(lim(p.generos)); // en animación no se pregunta por actores: quien la ve doblada no los conoce
  const mia = new Set([...dir, ...act, ...String(p.rep || '').split(', ')].map(lim)), out = [];
  const una = (q, bien, mal) => {
    const m = [...new Set(mal.filter(x => x && lim(x) !== lim(bien)))].slice(0, 2);
    if (!bien || m.length < 2) return;
    const ops = mezcla([bien, ...m]);
    out.push({ q, ops, ok: ops.indexOf(bien) });
  };
  if (dir[0]) una(`¿Quién dirigió ${p.titulo}?`, dir[0], otras.flatMap(x => (x.fic && x.fic.d) || []).filter(x => !mia.has(lim(x))));
  if (y > 1900) una('¿En qué año se estrenó?', String(y), mezcla([y - 1, y - 2, y - 3, y + 1, y + 2, y + 3].filter(x => x <= hoy)).map(String));
  if (!anim) {
    const per = mezcla((f.c || []).slice(0, 4).filter(x => x[1]))[0];
    if (per) una(`¿Quién interpreta a ${per[1]}?`, per[0], mezcla(act.filter(x => x !== per[0])));
    const fuera = otras.flatMap(actores).find(x => !mia.has(lim(x)));
    if (fuera) una(`¿Quién NO actúa en ${p.titulo}?`, fuera, mezcla(act.slice(0, 5)));
    const enOtra = mezcla(act.slice(0, 4)).map(a => [a, otras.find(x => String(x.rep || '').split(', ').includes(a))]).find(x => x[1]);
    if (enOtra) una(`¿En cuál de estas también actúa ${enOtra[0]}?`, enOtra[1].titulo, otras.filter(x => x.rep && !x.rep.split(', ').includes(enOtra[0])).map(x => x.titulo));
  }
  const igual = y && otras.find(x => Number(x.anio) === y);
  if (igual) una(`¿Cuál se estrenó el mismo año que ${p.titulo}?`, igual.titulo, otras.filter(x => Number(x.anio) && Math.abs(Number(x.anio) - y) >= 3).map(x => x.titulo));
  return mezcla(out).slice(0, 3);
}

/** o: { p, recs: [{titulo, poster, href}], cat, trivia, desde, vivo(), esc, alGanar(), alAbrir() } */
export function cierre(v, o) {
  const pl = v.closest('.player');
  if (!pl) return;
  const esc = o.esc;
  let box = null, cerrado = false, qs = null, jugada = false, auto = 0, busco = false;
  // Cuándo sale: donde se marcó en el panel; si no, donde se detectan los créditos; y si no se puede saber, en el último 5 % (entre 3 y 7 minutos)
  const marca = () => { const c = Number(o.desde); return c > 30 && c < v.duration - 3 ? c : 0; };
  const inicio = () => { const d = v.duration; return marca() || auto || (o.serie ? d - 60 : d > 3600 ? d - Math.max(180, Math.min(420, d * 0.05)) : d * 0.95); };
  const quitar = () => { if (box) { box.remove(); box = null; } };
  const caja = () => box.querySelector('.pf-t');
  const pintaRecs = () => o.recs.length ? `<div class="pf-r"><small>Porque viste ${esc(o.p.titulo)}</small><b>Te puede interesar…</b><div class="pf-c">${o.recs.slice(0, 4).map(r => `<a href="${esc(r.href)}" title="${esc(r.titulo)}">${r.poster ? `<img src="${esc(r.poster)}" alt="">` : '<i></i>'}<span>${esc(r.titulo)}</span></a>`).join('')}</div></div>` : '';
  const jugar = () => {
    jugada = true;
    let n = 0, bien = 0;
    const t = caja();
    box.classList.add('jug');
    const fin = () => { box && box.classList.remove('jug'); if (t.isConnected) t.remove(); };
    const ver = () => {
      const q = qs[n];
      t.className = 'pf-t pf-q';
      t.innerHTML = `<div class="pf-h"><span>Pregunta ${n + 1} de ${qs.length}</span><button type="button" data-s>Saltar</button></div><b>${esc(q.q)}</b>${q.ops.map((x, i) => `<button type="button" class="pf-o" data-i="${i}">${esc(x)}</button>`).join('')}<p aria-live="polite"></p>`;
      t.onclick = e => {
        if (e.target.closest('[data-s]')) return fin();
        const b = e.target.closest('[data-i]');
        if (!b || t.dataset.r === String(n)) return;
        t.dataset.r = String(n);
        const ok = Number(b.dataset.i) === q.ok;
        t.querySelectorAll('.pf-o')[q.ok].classList.add('si');
        if (ok) bien++; else b.classList.add('no');
        t.querySelector('p').textContent = ok ? '¡Correcto!' : 'Era ' + q.ops[q.ok];
        setTimeout(() => {
          if (!t.isConnected) return;
          if (++n < qs.length) return ver();
          const todo = bien === qs.length && qs.length === 3;
          t.innerHTML = `<div class="pf-h"><span>Trivia terminada</span><button type="button" data-s>Cerrar</button></div><b>${bien} de ${qs.length} aciertos</b><p>${todo ? '¡Perfecto! Suma para tus logros.' : 'Acierta las 3 y ganas un logro.'}</p>`;
          if (todo && o.alGanar) o.alGanar();
        }, 1400);
      };
    };
    ver();
  };
  const mostrar = () => {
    if (o.trivia && !qs) qs = preguntas(o.p, o.cat);
    const hayT = o.trivia && qs.length >= 2 && !jugada;
    if (!hayT && !o.recs.length) { cerrado = true; return; }
    box = document.createElement('div');
    box.className = 'pfin';
    box.innerHTML = `${pintaRecs()}${hayT ? `<div class="pf-t"><button type="button" class="pf-p" data-j>${ic('bombillo')} Trivia: ${qs.length} preguntas</button></div>` : ''}<button type="button" class="pf-x" aria-label="Quitar">✕</button>`;
    ['pointerdown', 'pointerup', 'dblclick'].forEach(x => box.addEventListener(x, e => e.stopPropagation()));
    box.addEventListener('click', e => {
      e.stopPropagation();
      if (e.target.closest('.pf-x')) { cerrado = true; quitar(); }
      else if (e.target.closest('[data-j]')) jugar();
      else if (e.target.closest('a') && o.alAbrir) o.alAbrir();
    });
    pl.appendChild(box);
  };
  const rev = () => {
    if (!o.vivo()) return quitar();
    const d = v.duration;
    if (!isFinite(d) || d < 90) return;
    if (!busco && !marca() && v.currentTime > d * 0.75 && window.__pelipeCreditos) { busco = true; window.__pelipeCreditos(v, !!o.serie).then(x => { auto = x; if (x) rev(); }).catch(() => { }); }
    if (v.currentTime < inicio() - 1) { cerrado = false; quitar(); return; } // si vuelve atrás, se rearma
    if (!box && !cerrado) mostrar();
  };
  v.addEventListener('timeupdate', rev);
  v.addEventListener('seeked', rev);
  v.addEventListener('play', () => { if (box) box.classList.remove('fin'); });
  v.addEventListener('ended', () => { if (!o.vivo()) return; if (!box) mostrar(); if (box) box.classList.add('fin'); });
}
