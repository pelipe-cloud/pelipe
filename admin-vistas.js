// Estadísticas de visualización (solo administrador). La app Android escribe en «vistas»; aquí se resumen.
export function vistasPage(box, list, { esc, dias }) {
  // «Lo que buscan y no encuentran»: vienen mezcladas en la misma colección, con el campo `busca`
  const llano = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
  const bq = {};
  list.filter(r => r.busca).forEach(r => { const k = llano(r.busca), o = bq[k] || (bq[k] = { t: r.busca, n: 0, u: 0, e: {} }); o.n++; o.u = Math.max(o.u, Number(r.t) || 0); o.e[r.equipo || '?'] = 1; });
  const busq = Object.values(bq).sort((a, b) => b.n - a.n || b.u - a.u).slice(0, 40);
  list = list.filter(r => !r.busca);
  const por = {}, horas = Array(24).fill(0), sem = Array(7).fill(0);
  let min = 0;
  list.forEach(r => {
    const k = r.peli || '?';
    const o = por[k] || (por[k] = { t: r.titulo || k, n: 0, m: 0 });
    o.n++; o.m += Number(r.min) || 0; min += Number(r.min) || 0;
    if (r.hora >= 0 && r.hora < 24) horas[r.hora]++;
    if (r.dia >= 0 && r.dia < 7) sem[r.dia]++;
  });
  const top = Object.values(por).sort((a, b) => b.n - a.n || b.m - a.m).slice(0, 15);
  const mx = Math.max(1, ...horas), ms = Math.max(1, ...sem), mt = Math.max(1, ...top.map(x => x.n));
  const bar = (v, m) => `<span style="display:inline-block;height:10px;width:${Math.round(v / m * 100)}%;min-width:${v ? 3 : 0}px;background:var(--accent,#2dd4bf);border-radius:4px"></span>`;
  const DN = ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb'];
  const eq = {}; list.forEach(r => { const e = r.equipo || '?'; eq[e] = (eq[e] || 0) + 1; });
  box.innerHTML = `<div class="wrap admin"><h1>Estadísticas de visualización</h1>
    <p class="muted" style="max-width:70ch;margin:6px 0 16px">Últimos ${dias} días. Cada sesión de reproducción con 3 minutos o más cuenta una vista (anónimo, sin perfiles infantiles).</p>
    <section class="panel wide"><h2>Resumen</h2>
      <div><b>${list.length}</b> sesiones · <b>${Math.round(min / 60)}</b> horas vistas · <b>${Object.keys(por).length}</b> títulos distintos</div>
      <div class="muted">${Object.entries(eq).map(([k, v]) => `${esc(k)}: ${v}`).join(' · ')}</div></section>
    <section class="panel wide"><h2>Más vistos</h2>${top.length ? top.map((x, i) => `<div style="display:grid;grid-template-columns:2ch 1fr 6ch;gap:8px;align-items:center"><span class="muted">${i + 1}</span><span>${esc(x.t)} ${bar(x.n, mt)}</span><b>×${x.n}</b></div><div class="muted" style="font-size:.78rem;margin:0 0 4px 2ch">${x.m} min en total</div>`).join('') : '<p class="muted">Aún no hay datos.</p>'}</section>
    <section class="panel wide"><h2>Lo que buscan y no encuentran</h2><p class="muted" style="margin:0 0 8px">Búsquedas de la web y la app sin ningún resultado. Sirve para saber qué subir.</p>${busq.length ? busq.map((x, i) => `<div style="display:grid;grid-template-columns:3ch 1fr auto 5ch;gap:8px;align-items:center;padding:3px 0"><span class="muted">${i + 1}</span><a href="https://www.themoviedb.org/search?query=${encodeURIComponent(x.t)}" target="_blank" rel="noopener">${esc(x.t)}</a><small class="muted">${esc(Object.keys(x.e).join(', '))} · ${new Date(x.u).toLocaleDateString('es', { day: 'numeric', month: 'short' })}</small><b>×${x.n}</b></div>`).join('') : '<p class="muted">Todavía no hay ninguna.</p>'}</section>
    <section class="panel wide"><h2>Horas pico (hora local de quien ve)</h2>${horas.map((v, h) => `<div style="display:grid;grid-template-columns:5ch 1fr 5ch;gap:8px;align-items:center"><span class="muted">${String(h).padStart(2, '0')}:00</span><span>${bar(v, mx)}</span><span>${v}</span></div>`).join('')}</section>
    <section class="panel wide"><h2>Días de la semana</h2>${sem.map((v, d) => `<div style="display:grid;grid-template-columns:5ch 1fr 5ch;gap:8px;align-items:center"><span class="muted">${DN[d]}</span><span>${bar(v, ms)}</span><span>${v}</span></div>`).join('')}</section></div>`;
}
