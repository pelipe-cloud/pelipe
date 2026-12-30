/* Ver juntos: una sala con código de 6 números. Todos ven el mismo video a la vez; cualquiera puede pausar o adelantar.
   Firestore: salas/{codigo} (estado), salas/{codigo}/gente/{uid} (quién está) y salas/{codigo}/msg (mensajes y reacciones). */
import { ic } from './iconos.js';
import { cineSvg } from './cine.js';
const RE = { risa: ic('risa', '#2ec4b6'), amor: ic('corazonL', '#f33e58'), wow: ic('wow', '#2ec4b6'), triste: ic('triste', '#2ec4b6') };
const HORAS = 12; // una sala vieja ya no se puede usar
let C, esc, toast, modal, cerrarModal, nombreDe, epHref, sesion, avatarDe, animales; // lo que presta app.js
let S = null; // sala actual
export function iniciar(x) { ({ Cloud: C, esc, toast, modal, cerrarModal, nombreDe, epHref, sesion, avatarDe, animales } = x); }
// Dentro de la app del celular (SalaActivity, 3.06+): solo se ve la sala, sin menú ni ficha, y al salir se vuelve a la app
export const enApp = (() => { try { return !!window.PelipeSala && typeof window.PelipeSala.cerrar === 'function'; } catch { return false; } })();
if (enApp) document.documentElement.classList.add('enapp');
export const cerrarApp = () => { if (enApp) try { window.PelipeSala.cerrar(); } catch { } };
export const activa = () => !!S;
export const codigo = () => S ? S.code : '';
export const estado = () => S ? { code: S.code, peli: S.peli, creada: ms(S.st.creada) || Date.now() } : null;

const ahora = () => Date.now() + (S ? S.off : 0);
const ms = t => t && typeof t.toMillis === 'function' ? t.toMillis() : Number(t) || 0;
const enlace = c => location.origin + location.pathname.replace(/index\.html$/, '') + '#/sala/' + c;
// El animalito viaja delante del nombre («🦊 Kevin»), así sale igual en la lista, el chat y los avisos. Nombre de hasta 16 letras: junto con el animalito no pasa de 20
const EMO = /^((?:\p{Extended_Pictographic}[\uFE0F\u200D]*)+)\s*/u;
const limpioNombre = s => String(s || '').replace(EMO, '').replace(/\s+/g, ' ').trim().slice(0, 16).trim();
const azar = () => animales[Math.floor(Math.random() * animales.length)];
// Animalito: el elegido en la sala, si no el del perfil (con o sin sesión) y, si no tiene, uno al azar que se le queda guardado
function avatar() {
  let a = ''; try { a = sessionStorage.getItem('pelipe:salaav') || avatarDe() || localStorage.getItem('pelipe:salaav') || ''; } catch { a = avatarDe(); }
  if (!a) { a = azar(); try { localStorage.setItem('pelipe:salaav', a); } catch { } }
  return a;
}
const ponerAvatar = a => { try { sessionStorage.setItem('pelipe:salaav', a); localStorage.setItem('pelipe:salaav', a); } catch { } };
const conAv = n => avatar() + ' ' + limpioNombre(n);
const parte = t => { const m = EMO.exec(t || ''); return m ? [m[1], t.slice(m[0].length)] : ['', t || '']; };
const quien = t => { const [a, n] = parte(t); return `${a ? `<span class="sala-a">${cineSvg(a) || a}</span>` : ''}${esc(n || 'Invitado')}`; };
const botonAv = () => `<button type="button" class="sala-av" data-av title="Cambiar animalito" aria-label="Cambiar animalito">${cineSvg(avatar()) || avatar()}</button>`;
const cablearAv = x => { const b = x.querySelector('[data-av]'); if (b) b.onclick = e => { e.stopPropagation(); let a = azar(); while (a === b.textContent) a = azar(); b.textContent = a; b.dataset.nuevo = a; }; return () => { if (b && b.dataset.nuevo) ponerAvatar(b.dataset.nuevo); }; };
// Nombre: el que se puso a mano en esta visita, si no el de la cuenta (apodo o nombre) y, sin sesión, el último que escribió
const leerNombre = () => { let v = ''; try { v = sessionStorage.getItem('pelipe:salanom') || ''; } catch { } return limpioNombre(v) || limpioNombre(nombreDe()) || guardado(); };
const guardado = () => { try { return limpioNombre(localStorage.getItem('pelipe:salanom')); } catch { return ''; } };
const guardar = n => { try { localStorage.setItem('pelipe:salanom', n); sessionStorage.setItem('pelipe:salanom', n); } catch { } };
const recordar = c => { try { c ? sessionStorage.setItem('pelipe:sala', c) : sessionStorage.removeItem('pelipe:sala'); } catch { } };

async function reloj(code, uid, nombre) { // diferencia entre la hora de este equipo y la del servidor
  const a = Date.now();
  await C.salaGente(code, uid, { nombre });
  const t = ms(await C.salaMiHora(code, uid)), b = Date.now();
  return t ? t - (a + b) / 2 : 0;
}

async function conectar(code, uid, nombre, st, dueno, pide) { // pide: falta que diga su nombre (entró con el enlace); mientras tanto no sale en la lista
  salir(true);
  S = { code, uid, nombre, st, dueno, peli: st.peli, off: 0, gente: [], msgs: [], bajas: [], mudo: 0, gesto: dueno, pide: !!pide, nav: '', desde: 0, ctx: null };
  document.documentElement.classList.add('consala');
  S.off = await reloj(code, uid, pide ? '' : nombre).catch(() => 0);
  S.desde = ahora() - 1500;
  recordar(code);
  const s = S;
  s.bajas.push(C.salaOir(code, d => { if (S === s) d ? llegaEstado(d) : (toast('La sala se cerró.'), salir(), cerrarApp()); }, () => { if (S === s) toast('Se perdió la conexión con la sala.'); }));
  s.bajas.push(C.salaOirGente(code, l => { if (S !== s) return; s.gente = l.filter(x => !ms(x.t) || ahora() - ms(x.t) < 150000); pintaGente(); }));
  s.bajas.push(C.salaOirMsg(code, l => { if (S === s) l.forEach(llegaMsg); }));
  const lat = setInterval(() => { C.salaGente(code, uid, { nombre: s.pide ? '' : s.nombre }).catch(() => { }); }, 60000), dr = setInterval(deriva, 4000);
  s.bajas.push(() => { clearInterval(lat); clearInterval(dr); });
}

export function salir(callado) {
  if (!S) return;
  const s = S; S = null;
  document.documentElement.classList.remove('consala');
  s.bajas.forEach(f => { try { f(); } catch { } });
  C.salaIrse(s.code, s.uid).catch(() => { });
  recordar('');
  document.querySelectorAll('.sala,.psala,.psala-in,.psala-b,.psala-v').forEach(x => x.remove());
  if (!callado) toast('Saliste de la sala.');
}
// Al cerrar o recargar, el navegador pausa el video: esa pausa no es para los demás
let yendose = 0; const meVoy = () => { yendose = Date.now(); clearTimeout(tEnv); };
addEventListener('beforeunload', meVoy); addEventListener('pageshow', () => { yendose = 0; });
addEventListener('pagehide', () => { meVoy(); if (S) C.salaIrse(S.code, S.uid).catch(() => { }); });

/** Entrar con el enlace (#/sala/123456) o escribiendo el código. */
let entrando = null; // la ficha puede pedir entrar dos veces mientras carga la sesión: se usa la misma entrada
export function entrar(code, nombre) {
  if (entrando) return entrando;
  entrando = entrar0(code, nombre).finally(() => { entrando = null; });
  return entrando;
}
async function entrar0(code, nombre) {
  code = String(code || '').replace(/\D/g, '');
  if (code.length !== 6) { toast('El código tiene 6 números.'); return false; }
  try {
    if (!nombre) await Promise.race([sesion, new Promise(r => setTimeout(r, 6000))]); // espera la cuenta para tomar su nombre
    const uid = await C.ensureUid(), st = await C.salaLeer(code);
    if (!st || Date.now() - ms(st.creada) > HORAS * 3600000) { toast('Esa sala no existe o ya terminó.'); return false; }
    const n = limpioNombre(nombre) || leerNombre();
    await conectar(code, uid, n && conAv(n), st, st.host === uid, !n); // sin nombre: se le pregunta antes de entrar
    S.gesto = false;
    S.nav = st.ep || '';
    const [t, e] = String(st.ep || '').split('x');
    const h = '#/ver/' + encodeURIComponent(st.peli) + (e ? `?t=${t}&e=${e}` : '');
    if (location.hash === h) dispatchEvent(new HashChangeEvent('hashchange')); else location.hash = h;
    return true;
  } catch (e) { toast(e && e.code === 'permission-denied' ? 'Las salas aún no están activadas.' : 'No se pudo entrar a la sala.'); return false; }
}

/** Al recargar la página dentro de una sala, se vuelve a entrar. */
export async function reanudar() {
  let c = ''; try { c = sessionStorage.getItem('pelipe:sala') || ''; } catch { }
  if (!c || S) return;
  if (!/^#\/ver\//.test(location.hash) || !await entrar(c)) recordar('');
}

async function crear(p, ep, nombre) {
  nombre = conAv(nombre);
  const uid = await C.ensureUid(), v = document.querySelector('.player video');
  const st = { peli: String(p.id), titulo: String(p.titulo || '').slice(0, 200), ep: ep ? ep.t + 'x' + ep.e : '', play: !!v && !v.paused, pos: v ? Math.round(v.currentTime * 10) / 10 : 0, host: uid, por: uid, nombre };
  let code = '';
  for (let i = 0; i < 4 && !code; i++) {
    const c = String(100000 + Math.floor(Math.random() * 900000));
    try { await C.salaCrear(c, st); code = c; } catch (e) { if (i === 3) throw e; } // código ocupado: se prueba otro
  }
  await conectar(code, uid, nombre, { ...st, t: Date.now() }, true);
}

async function copiar(t) {
  try { await navigator.clipboard.writeText(t); return true; } catch { }
  const i = document.createElement('textarea'); i.value = t; i.readOnly = true; i.style.cssText = 'position:fixed;top:0;opacity:0'; // navegadores sin permiso de portapapeles y la app
  document.body.appendChild(i); i.select(); i.setSelectionRange(0, t.length);
  let ok = false; try { ok = document.execCommand('copy'); } catch { }
  i.remove(); return ok;
}
const copiarCodigo = async () => { if (S) toast(await copiar(S.code) ? 'Código copiado: ' + S.code : 'Tu código es ' + S.code); };
/** Recién creada la sala: el código en grande, listo para copiar o compartir. */
function salaLista() {
  modal(`<div class="panel sala-d sala-ok"><h2>Sala creada</h2><p class="muted">Pásales este código a tus amigos. Lo escriben en «Ver juntos», o entran directo con el enlace.</p>
    <button type="button" class="sala-cod" data-cod title="Copiar código">${esc(S.code.slice(0, 3))} ${esc(S.code.slice(3))}</button>
    <div class="sala-u"><button type="button" class="btn" data-cod>${ic('copiar')} <span>Copiar código</span></button><button type="button" class="btn ghost" data-env>${ic('compartir')} Enviar enlace</button></div></div>`);
  const x = document.querySelector('.sala-ok'), t = x.querySelector('.btn span');
  x.onclick = async e => {
    if (e.target.closest('[data-cod]')) { await copiarCodigo(); t.textContent = '¡Copiado!'; setTimeout(() => { t.textContent = 'Copiar código'; }, 2000); }
    else if (e.target.closest('[data-env]')) invitar();
  };
}

export async function invitar() {
  if (!S) return;
  const u = enlace(S.code), txt = `Veamos «${S.st.titulo || 'una película'}» juntos en Pelipe. Código ${S.code}`;
  if (enApp) { try { window.PelipeSala.compartir(txt + ' ' + u); return; } catch { } }
  if (navigator.share) { try { await navigator.share({ title: 'Ver juntos en Pelipe', text: txt, url: u }); return; } catch (e) { if (e && e.name === 'AbortError') return; } }
  if (/; wv\)|PelipeApp/.test(navigator.userAgent)) { location.href = 'https://wa.me/?text=' + encodeURIComponent(txt + ' ' + u); return; }
  if (await copiar(txt + ' ' + u)) toast('Enlace copiado. Pégalo en WhatsApp.'); else { modal(`<div class="panel"><h2>Invitar</h2><p style="margin-top:8px">Comparte este enlace:</p><input readonly value="${esc(u)}" onfocus="this.select()"></div>`); }
}

/** Botón «Ver juntos» de la ficha. */
export function dialogo(p, ep) {
  if (S) { invitar(); return; }
  modal(`<div class="panel sala-d"><h2>Ver juntos</h2><p class="muted" style="margin:6px 0 14px">Crea una sala e invita a tus amigos. Todos ven <b>${esc(p.titulo)}</b> al mismo tiempo.</p>
    <label for="sl-n">Tu nombre y animalito</label><div class="sala-u sala-id">${botonAv()}<input id="sl-n" maxlength="16" autocomplete="nickname" value="${esc(leerNombre())}" placeholder="Cómo te verán"></div>
    <button class="btn" id="sl-c" type="button">Crear sala</button>
    <p class="muted" style="margin:18px 0 6px">¿Te pasaron un código?</p>
    <div class="sala-u"><input id="sl-k" inputmode="numeric" maxlength="7" placeholder="6 números" aria-label="Código de la sala"><button class="btn ghost" id="sl-e" type="button">Unirme</button></div></div>`);
  const $ = i => document.getElementById(i), fijaAv = cablearAv(document.querySelector('.sala-d'));
  const nom = () => { const n = limpioNombre($('sl-n').value); if (!n) { toast('Escribe tu nombre.'); $('sl-n').focus(); return ''; } guardar(n); fijaAv(); return n; };
  $('sl-c').onclick = async e => {
    const n = nom(), b = e.currentTarget; if (!n) return;
    b.disabled = true; b.textContent = 'Creando…';
    try { await crear(p, ep, n); cerrarModal(); if (S && ultimo) montar(ultimo); if (S) salaLista(); }
    catch (er) { b.disabled = false; b.textContent = 'Crear sala'; toast(er && er.code === 'permission-denied' ? 'Falta publicar las reglas de las salas en Firebase.' : 'No se pudo crear la sala.'); }
  };
  $('sl-e').onclick = async e => { const n = nom(), b = e.currentTarget; if (!n) return; b.disabled = true; if (await entrar($('sl-k').value, n)) cerrarModal(); b.disabled = false; };
}

/* ---------- sincronía ---------- */
let ultimo = null;
const video = () => S && S.ctx && S.ctx.v && S.ctx.v.isConnected ? S.ctx.v : null;
const esperado = st => (Number(st.pos) || 0) + (st.play ? Math.max(0, (ahora() - (ms(st.t) || ahora())) / 1000) : 0);
const silenciar = (t = 1500) => { S.mudo = Date.now() + t; };

function llegaEstado(d) {
  const antes = S.st;
  S.st = d;
  if (!ms(d.t)) return; // eco local, todavía sin la hora del servidor
  if (d.por === S.uid) return;
  if (d.ep && S.ctx && d.ep !== S.ctx.ep) { // alguien cambió de episodio
    S.nav = d.ep; const [t, e] = d.ep.split('x');
    location.hash = epHref(S.peli, t, e);
    return;
  }
  if (antes && antes.play !== d.play) nota(`${d.nombre || 'Alguien'} ${d.play ? 'le dio play' : 'pausó'}`);
  else if (antes && Math.abs(esperado(d) - esperado(antes)) > 4) nota(`${d.nombre || 'Alguien'} movió el video`);
  aplicar();
}
function aplicar() {
  const v = video(), st = S && S.st;
  if (!v || !S.gesto || !st) return;
  if (v.readyState < 1) { v.addEventListener('loadedmetadata', () => { if (S) aplicar(); }, { once: true }); return; }
  const x = esperado(st), d = isFinite(v.duration) ? v.duration : Infinity;
  if (x >= d - 1) return;
  // se silencia solo si de verdad se mueve algo: si no, un play dado justo después de crear la sala no llegaba a los demás
  if (Math.abs(v.currentTime - x) > (st.play ? 1.5 : 0.6)) { silenciar(); v.currentTime = x; }
  if (st.play ? v.paused : !v.paused) silenciar();
  if (st.play && v.paused) v.play().catch(e => { if (e && e.name === 'NotAllowedError' && S) { S.gesto = false; puerta(); } });
  else if (!st.play && !v.paused) v.pause();
}
function deriva() { // cada 4 s: si alguien se quedó atrás (internet lento), se pone al día
  const v = video(), st = S && S.st;
  if (!v || !S.gesto || !st || !ms(st.t) || v.seeking || document.hidden || Date.now() < S.mudo || v.ended) return;
  const x = esperado(st);
  if (isFinite(v.duration) && x > v.duration - 1) return;
  if (st.play && (v.paused || (v.readyState >= 3 && Math.abs(v.currentTime - x) > 2.5))) aplicar();
}
let tEnv = 0;
function enviar() {
  clearTimeout(tEnv);
  tEnv = setTimeout(() => {
    const v = video();
    if (!v || !S.gesto) return;
    const st = { ep: S.ctx.ep, play: !v.paused, pos: Math.round(v.currentTime * 10) / 10, por: S.uid, nombre: S.nombre };
    S.st = { ...S.st, ...st, t: ahora() };
    C.salaEstado(S.code, st).catch(() => toast('No se pudo avisar a la sala.'));
  }, 250);
}

/** Llamar cada vez que la ficha pinta un reproductor. ctx: { p, ep: {t,e}|null } */
export function montar(ctx) {
  ultimo = ctx;
  if (!S) return;
  if (String(ctx.p.id) !== S.peli) { salir(); return; }
  const pl = document.querySelector('.theater .player'), v = pl && pl.querySelector('video');
  if (!v) return;
  const ep = ctx.ep ? ctx.ep.t + 'x' + ctx.ep.e : '';
  S.ctx = { v, ep, iba: Number(ctx.iba) || 0 };
  const mio = v;
  const sigo = () => S && S.ctx && S.ctx.v === mio;
  const local = e => {
    if (!sigo() || !S.gesto || Date.now() < S.mudo || mio.ended || mio._recarga || !mio.isConnected || Date.now() - yendose < 3000) return;
    if (e.type === 'pause' && (mio.seeking || document.hidden)) return; // al cambiar de app el celular pausa solo: no se pausa a los demás
    enviar();
  };
  ['play', 'pause', 'seeked'].forEach(x => v.addEventListener(x, local));
  v.addEventListener('ratechange', () => { if (sigo() && v.playbackRate !== 1) v.playbackRate = 1; });
  panel(pl); 
  if (S.st.ep !== ep && S.nav !== ep) { // yo cambié de episodio
    S.st = { ...S.st, ep, pos: 0, play: true, t: ahora() };
    C.salaEstado(S.code, { ep, pos: 0, play: true, por: S.uid, nombre: S.nombre }).catch(() => { });
  }
  S.nav = '';
  if (S.gesto) aplicar(); else puerta();
}
document.addEventListener('visibilitychange', () => { if (!document.hidden && S) { silenciar(); setTimeout(() => { if (S) aplicar(); }, 300); } });

/* ---------- pantalla ---------- */
function puerta() { // los navegadores piden un toque antes de reproducir con sonido
  const pl = document.querySelector('.theater .player');
  if (!pl || pl.querySelector('.psala-in')) return;
  const f = document.createElement('form');
  f.className = 'psala-in'; f.noValidate = true;
  f.innerHTML = (S.pide ? `<label for="sl-p">¿Cómo te llamas?</label><div class="sala-u sala-id">${botonAv()}<input id="sl-p" maxlength="16" autocomplete="nickname" placeholder="Tu nombre"></div>` : '')
    + `<button type="submit"><b>${ic('grupo')} Entrar a la sala</b></button><span>${S.pide ? 'Así te verán los demás' : 'Toca para ver con los demás'}</span>`;
  // que los toques y las teclas no lleguen al reproductor (espacio = pausa, f = pantalla completa…)
  ['pointerdown', 'pointerup', 'click', 'dblclick', 'keydown'].forEach(x => f.addEventListener(x, e => e.stopPropagation()));
  const fijaAv = cablearAv(f);
  f.onsubmit = e => {
    e.preventDefault(); if (!S) { f.remove(); return; }
    if (S.pide) {
      const i = f.querySelector('input'), n = limpioNombre(i.value);
      if (!n) { toast('Escribe tu nombre.'); i.focus(); return; }
      S.pide = false; fijaAv(); ponerNombre(n);
    }
    f.remove();
    const v = video(); if (!v) return;
    silenciar(2500); S.gesto = true;
    // Si no hay nadie más, la sala «siguió corriendo» sola: se retoma donde esta persona iba (o donde quedó), no en la hora que marque el reloj
    if (!S.gente.some(x => x.id !== S.uid && x.nombre)) {
      const pos = v.currentTime > 3 ? v.currentTime : S.ctx.iba || Number(S.st.pos) || 0, st = { ep: S.ctx.ep, play: true, pos: Math.round(pos * 10) / 10, por: S.uid, nombre: S.nombre };
      S.st = { ...S.st, ...st, t: ahora() }; C.salaEstado(S.code, st).catch(() => { });
    }
    v.play().then(() => { if (S) aplicar(); }).catch(() => { if (S) aplicar(); });
  };
  pl.appendChild(f);
}
function ponerNombre(n) {
  guardar(n); n = S.nombre = conAv(n);
  S.gente = S.gente.map(x => x.id === S.uid ? { ...x, nombre: n } : x); pintaGente();
  C.salaGente(S.code, S.uid, { nombre: n }).catch(() => toast('No se pudo guardar tu nombre.'));
}
function cambiarNombre() {
  modal(`<form class="panel sala-d" id="sl-f"><h2>Tu nombre y animalito</h2><div class="sala-u sala-id" style="margin-top:12px">${botonAv()}<input id="sl-n2" maxlength="16" autocomplete="nickname" value="${esc(parte(S.nombre)[1])}" aria-label="Tu nombre"></div><button class="btn">Guardar</button></form>`);
  const f = document.getElementById('sl-f'), i = document.getElementById('sl-n2'), fijaAv = cablearAv(f); i.focus(); i.select();
  f.onsubmit = e => { e.preventDefault(); const n = limpioNombre(i.value); if (!n) { toast('Escribe tu nombre.'); return; } fijaAv(); if (S) ponerNombre(n); cerrarModal(); };
}
const botones = () => Object.entries(RE).map(([k, e]) => `<button type="button" data-re="${k}" aria-label="Reacción ${k}">${e}</button>`).join('');
const forma = () => '<form><input maxlength="200" placeholder="Escribe un mensaje" aria-label="Mensaje" autocomplete="off"><button class="btn sm">Enviar</button></form>';
function cablear(x) {
  x.addEventListener('click', e => {
    const r = e.target.closest('[data-re]'); if (r && S) { manda({ r: r.dataset.re, txt: '' }); return; }
    if (e.target.closest('[data-inv]')) invitar();
    if (e.target.closest('[data-cod]')) copiarCodigo();
    if (e.target.closest('[data-sal]')) { salir(); cerrarApp(); }
    if (e.target.closest('[data-nom]') && S && !S.pide) cambiarNombre();
  });
  x.addEventListener('submit', e => { e.preventDefault(); const i = e.target.querySelector('input'), t = i.value.trim(); if (t && S) { manda({ r: '', txt: t.slice(0, 200) }); i.value = ''; } });
}
let ultMsg = 0;
function manda(m) {
  if (S.pide) { toast('Primero escribe tu nombre y entra a la sala.'); const i = document.querySelector('.psala-in input'); if (i) i.focus(); return; }
  if (Date.now() - ultMsg < 400) return; ultMsg = Date.now();
  C.salaMsg(S.code, { uid: S.uid, nombre: S.nombre, ...m }).catch(() => toast('No se envió. Intenta de nuevo.'));
}
function panel(pl) {
  document.querySelectorAll('.sala,.psala,.psala-b,.psala-v').forEach(x => x.remove());
  const d = document.createElement('section');
  d.className = 'sala';
  d.innerHTML = `<div class="sala-h"><b>${ic('grupo')} Viendo juntos</b><button type="button" class="sala-c muted" data-cod title="Copiar código">Código ${esc(S.code)} ${ic('copiar')}</button><span class="sala-b"><button class="btn sm" type="button" data-inv>Invitar</button><button class="btn ghost sm" type="button" data-sal>Salir</button></span></div>
    <div class="sala-g"></div><div class="sala-r">${botones()}</div><div class="sala-m" aria-live="polite"></div>${forma()}`;
  pl.after(d); cablear(d);
  // Dentro del video (sirve también en pantalla completa): botón, barra para reaccionar y globos
  const b = document.createElement('button');
  b.type = 'button'; b.className = 'ptop psala-b'; b.title = 'Reaccionar y escribir'; b.setAttribute('aria-label', b.title);
  b.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 4H4a1.5 1.5 0 0 0-1.5 1.5v10A1.5 1.5 0 0 0 4 17h3v3.5L11.5 17H20a1.5 1.5 0 0 0 1.5-1.5v-10A1.5 1.5 0 0 0 20 4z" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/></svg>';
  const bar = document.createElement('div');
  bar.className = 'psala'; bar.hidden = true; bar.innerHTML = `<div class="sala-r">${botones()}<button type="button" class="psala-x" data-cx aria-label="Cerrar">✕</button></div>${forma()}`;
  ['pointerdown', 'pointerup', 'click', 'dblclick', 'keydown'].forEach(x => bar.addEventListener(x, e => e.stopPropagation()));
  // El panel no se queda pegado sobre el video: se cierra con ✕, Esc, al tocar el video, al enviar o a los 5 s sin usarlo (mientras se escribe, no)
  let tb = 0; const cerrar = () => { clearTimeout(tb); bar.hidden = true; const i = bar.querySelector('input'); if (document.activeElement === i) i.blur(); };
  const espera = (t = 5000) => { clearTimeout(tb); tb = setTimeout(() => { const i = bar.querySelector('input'); if (i.value.trim()) espera(); else cerrar(); }, t); };
  b.onclick = e => { e.stopPropagation(); if (bar.hidden) { bar.hidden = false; espera(); } else cerrar(); };
  ['pointermove', 'pointerdown', 'input', 'focusin'].forEach(x => bar.addEventListener(x, () => espera()));
  bar.addEventListener('click', e => { if (e.target.closest('[data-cx]')) cerrar(); else if (e.target.closest('[data-re]')) espera(1500); });
  bar.addEventListener('submit', () => setTimeout(cerrar, 0));
  bar.addEventListener('keydown', e => { if (e.key === 'Escape') { e.preventDefault(); cerrar(); } });
  if (panel.fuera) document.removeEventListener('pointerdown', panel.fuera, true);
  // el clic que cierra el panel no cuenta como clic en el video: si no, pausaba a toda la sala
  const tragar = () => { const f = e => { if (e.target && e.target.tagName === 'VIDEO') { e.stopPropagation(); e.preventDefault(); } }; document.addEventListener('click', f, true); setTimeout(() => document.removeEventListener('click', f, true), 700); };
  panel.fuera = e => { if (!bar.isConnected) { document.removeEventListener('pointerdown', panel.fuera, true); return; } if (!bar.hidden && !bar.contains(e.target) && !b.contains(e.target)) { if (e.target.tagName === 'VIDEO') tragar(); cerrar(); } };
  document.addEventListener('pointerdown', panel.fuera, true);
  const vv = document.createElement('div'); vv.className = 'psala-v';
  pl.append(vv, b, bar); cablear(bar);
  pintaGente(); S.msgs.slice(-20).forEach(fila);
}
function pintaGente() {
  const g = document.querySelector('.sala-g');
  if (!g || !S) return;
  g.innerHTML = S.gente.filter(x => x.nombre || x.id === S.uid).map(x => x.id === S.uid
    ? `<button type="button" class="sala-p yo" data-nom title="Cambiar tu nombre">${x.nombre ? quien(x.nombre) + ' (tú) ' + ic('lapiz') : 'Entrando…'}</button>`
    : `<span class="sala-p">${quien(x.nombre)}</span>`).join('') || '<span class="muted">Conectando…</span>';
}
function fila(m) {
  const c = document.querySelector('.sala-m'); if (!c) return;
  const p = document.createElement('p');
  if (m.sis) { p.className = 'sis'; p.textContent = m.sis; } else { const b = document.createElement('b'); b.innerHTML = quien(m.nombre); if (m.r) { p.append(b, ' '); p.insertAdjacentHTML('beforeend', RE[m.r] || ''); } else p.append(b, ' ' + m.txt); }
  c.appendChild(p); while (c.children.length > 40) c.firstChild.remove();
  c.scrollTop = c.scrollHeight;
}
const nota = t => { const m = { sis: t }; S.msgs.push(m); fila(m); globo(t, true); };
function globo(t, sis, solo) {
  const vv = document.querySelector('.psala-v'); if (!vv) return;
  const x = document.createElement('div');
  x.className = solo ? 'gl' : 'gm' + (sis ? ' sis' : ''); if (solo) x.innerHTML = t; else x.textContent = t; // solo = una reacción (icono nuestro)
  if (solo) x.style.left = 8 + Math.random() * 60 + '%';
  vv.appendChild(x); setTimeout(() => x.remove(), solo ? 2600 : 5000);
}
function llegaMsg(m) {
  if (ms(m.t) && ms(m.t) < S.desde) return; // lo de antes de entrar no se muestra
  if (S.msgs.some(x => x.id && x.id === m.id)) return;
  S.msgs.push(m); if (S.msgs.length > 60) S.msgs.shift();
  fila(m);
  if (m.r) globo(RE[m.r] || '', false, true); else if (m.uid !== S.uid) globo(`${m.nombre}: ${m.txt}`);
}
