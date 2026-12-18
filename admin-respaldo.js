// Copia de seguridad (solo administrador): descarga un archivo con el catálogo y datos del panel.
// Uso:  import { respaldoPage, respaldoAviso } from './admin-respaldo.js';
const KEY = 'pelipe_respaldo_ultimo';
const DIAS_AVISO = 7;

const ultimo = () => { try { return Number(localStorage.getItem(KEY)) || 0; } catch { return 0; } };
const marca = () => { try { localStorage.setItem(KEY, String(Date.now())); } catch { } };
const hace = t => {
  if (!t) return 'nunca';
  const d = Math.floor((Date.now() - t) / 86400000);
  return d <= 0 ? 'hoy' : d === 1 ? 'ayer' : `hace ${d} días`;
};

// Franja de aviso arriba de las páginas de administrador si la última copia es vieja
export function respaldoAviso(box) {
  const t = ultimo();
  if (t && Date.now() - t < DIAS_AVISO * 86400000) return;
  const w = box.querySelector('.wrap') || box;
  const a = document.createElement('div');
  a.className = 'notice';
  a.style.cssText = 'margin:0 0 14px;padding:10px 14px;border:1px solid var(--sec,#2ec4b6);border-radius:10px';
  a.innerHTML = `Tu última copia de seguridad: <b>${hace(t)}</b>. <a href="#/respaldo">Descargar copia ahora</a>`;
  w.insertBefore(a, w.firstChild);
}

// loaders = { peliculas, editores, reportes, borradores } (funciones async que devuelven listas)
export function respaldoPage(box, loaders, o = {}) {
  const esc = o.esc || (s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])));
  box.innerHTML = `<div class="wrap admin"><h1>Copia de seguridad</h1>
    <p class="muted" style="max-width:70ch;margin:6px 0 16px">Descarga un archivo con todo el catálogo (películas y series con sus episodios), editores, reportes y borradores. Guárdalo en tu PC y en otro lugar (disco externo o nube). Última copia: <b id="rs-ult">${esc(hace(ultimo()))}</b>.</p>
    <section class="panel wide"><h2>Descargar ahora</h2>
      <p><button class="btn" id="rs-go">Descargar copia</button> <span id="rs-st" class="muted"></span></p>
      <p class="muted" style="font-size:.85rem;max-width:70ch">No incluye las listas, favoritos ni el progreso de cada persona (Firestore no deja leerlos desde aquí). Para eso usa la exportación de Firestore en Google Cloud. El archivo sirve para volver a cargar el catálogo si se daña.</p></section>
    <section class="panel wide"><h2>Restaurar</h2>
      <p class="muted" style="font-size:.85rem;max-width:70ch">Por seguridad la restauración no se hace desde esta página: si algún día la necesitas, avísame y te preparo el paso con tu archivo.</p></section></div>`;
  const go = box.querySelector('#rs-go'), st = box.querySelector('#rs-st');
  go.onclick = async () => {
    go.disabled = true; st.textContent = 'Leyendo…';
    try {
      const out = { app: 'pelipe', version: 1, fecha: new Date().toISOString(), colecciones: {} };
      const res = [];
      for (const k of ['peliculas', 'editores', 'reportes', 'borradores']) {
        st.textContent = 'Leyendo ' + k + '…';
        try { out.colecciones[k] = await loaders[k](); } catch (e) { out.colecciones[k] = []; res.push(k + ': ' + (e.code || e.message)); }
      }
      const blob = new Blob([JSON.stringify(out)], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'pelipe-respaldo-' + new Date().toISOString().slice(0, 10) + '.json';
      document.body.appendChild(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(a.href), 4000);
      if (!res.length) marca();
      const n = Object.entries(out.colecciones).map(([k, v]) => `${k}: ${v.length}`).join(' · ');
      st.textContent = 'Listo. ' + n + (res.length ? ' · No se pudo leer: ' + res.join(', ') : '');
      box.querySelector('#rs-ult').textContent = hace(ultimo());
    } catch (e) { st.textContent = 'No se pudo: ' + (e.code || e.message); }
    go.disabled = false;
  };
}
