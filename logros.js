import { ic } from './iconos.js';
import { CINE, cineSvg } from './cine.js';
// Logros por visualización (web): suma el tiempo realmente reproducido, sube de nivel y desbloquea medallas.
// Mismas reglas, niveles y medallas que la app. Los datos se guardan en este navegador (localStorage "pelipe:logros").
// Se sincroniza con la cuenta: cloudOut() y mergeCloud() (users/{uid}.logros) y el perfil con apodo / avatar / titulo (mismos campos que la app).
const KEY = 'pelipe:logros';
const LV_H = [0, 1, 3, 6, 12, 25, 50, 100, 175, 250, 400, 600];
const LV_N = ['Espectador', 'Curioso', 'Aficionado', 'Habitual', 'Fanático', 'Cinéfilo', 'Maratonista', 'Veterano', 'Leyenda', 'Maestro', 'Titán', 'Inmortal'];
// id, emoji, nombre, descripción, tipo, meta  (h horas · s racha · n noctámbulo · e madrugador · d horas en un día · m películas · p episodios · c series completas)
export const DEFS = [
  ['h1', '🎟', 'Primera función', 'Ve 1 hora en total', 'h', 1],
  ['h2', '🥤', 'Dos horas', 'Ve 2 horas en total', 'h', 2],
  ['h3', '🍫', 'Tres horas', 'Ve 3 horas en total', 'h', 3],
  ['h5', '🍩', 'Cinco horas', 'Ve 5 horas en total', 'h', 5],
  ['h8', '🥪', 'Una jornada', 'Ve 8 horas en total', 'h', 8],
  ['h10', '🍿', 'Diez horas', 'Ve 10 horas en total', 'h', 10],
  ['h12', '🌗', 'Medio día', 'Ve 12 horas en total', 'h', 12],
  ['h15', '🍪', 'Quince horas', 'Ve 15 horas en total', 'h', 15],
  ['h20', '🥳', 'Veinte horas', 'Ve 20 horas en total', 'h', 20],
  ['h25', '🎯', 'Veinticinco horas', 'Ve 25 horas en total', 'h', 25],
  ['h35', '🎲', 'Treinta y cinco horas', 'Ve 35 horas en total', 'h', 35],
  ['h40', '🕹', 'Semana laboral', 'Ve 40 horas en total', 'h', 40],
  ['h50', '📺', 'Media centena', 'Ve 50 horas en total', 'h', 50],
  ['h60', '🍹', 'Sesenta horas', 'Ve 60 horas en total', 'h', 60],
  ['h75', '🎠', 'Setenta y cinco horas', 'Ve 75 horas en total', 'h', 75],
  ['h90', '🧩', 'Noventa horas', 'Ve 90 horas en total', 'h', 90],
  ['h100', '🕓', '100 horas', 'Ve 100 horas en total', 'h', 100],
  ['h125', '🎡', 'Ciento veinticinco horas', 'Ve 125 horas en total', 'h', 125],
  ['h150', '🌈', 'Ciento cincuenta horas', 'Ve 150 horas en total', 'h', 150],
  ['h200', '🏄', 'Doscientas horas', 'Ve 200 horas en total', 'h', 200],
  ['h250', '⭐', '250 horas', 'Ve 250 horas en total', 'h', 250],
  ['h300', '🔭', 'Trescientas horas', 'Ve 300 horas en total', 'h', 300],
  ['h350', '🧭', 'Trescientas cincuenta horas', 'Ve 350 horas en total', 'h', 350],
  ['h400', '🛰', 'Cuatrocientas horas', 'Ve 400 horas en total', 'h', 400],
  ['h500', '👑', '500 horas', 'Ve 500 horas en total', 'h', 500],
  ['h600', '🌌', 'Seiscientas horas', 'Ve 600 horas en total', 'h', 600],
  ['h700', '🔱', 'Setecientas horas', 'Ve 700 horas en total', 'h', 700],
  ['h750', '🚀', '750 horas', 'Ve 750 horas en total', 'h', 750],
  ['h800', '🏔', 'Ochocientas horas', 'Ve 800 horas en total', 'h', 800],
  ['h1000', '💎', 'Mil horas', 'Ve 1000 horas en total', 'h', 1000],
  ['h1200', '🧿', 'Mil doscientas horas', 'Ve 1200 horas en total', 'h', 1200],
  ['h1500', '🦄', 'Mil quinientas horas', 'Ve 1500 horas en total', 'h', 1500],
  ['h1750', '🐉', 'Mil setecientas cincuenta horas', 'Ve 1750 horas en total', 'h', 1750],
  ['h2000', '🌞', 'Dos mil horas', 'Ve 2000 horas en total', 'h', 2000],
  ['h2500', '🏰', 'Dos mil quinientas horas', 'Ve 2500 horas en total', 'h', 2500],
  ['h3000', '⚜', 'Tres mil horas', 'Ve 3000 horas en total', 'h', 3000],
  ['h4000', '🗿', 'Cuatro mil horas', 'Ve 4000 horas en total', 'h', 4000],
  ['h5000', '♾', 'Cinco mil horas', 'Ve 5000 horas en total', 'h', 5000],
  ['s2', '🌱', 'Racha de 2', 'Ve al menos 10 min durante 2 días seguidos', 's', 2],
  ['s3', '🔥', 'Racha de 3', 'Ve al menos 10 min durante 3 días seguidos', 's', 3],
  ['s5', '🌿', 'Racha de 5', 'Ve al menos 10 min durante 5 días seguidos', 's', 5],
  ['s7', '🔥', 'Racha de 7', 'Ve al menos 10 min durante 7 días seguidos', 's', 7],
  ['s10', '🍀', 'Racha de 10', 'Ve al menos 10 min durante 10 días seguidos', 's', 10],
  ['s14', '⚡', 'Racha de 14', 'Ve al menos 10 min durante 14 días seguidos', 's', 14],
  ['s21', '🌸', 'Tres semanas seguidas', 'Ve al menos 10 min durante 21 días seguidos', 's', 21],
  ['s30', '🌋', 'Racha de 30', 'Ve al menos 10 min durante 30 días seguidos', 's', 30],
  ['s45', '🌻', 'Racha de 45', 'Ve al menos 10 min durante 45 días seguidos', 's', 45],
  ['s60', '🌟', 'Racha de 60', 'Ve al menos 10 min durante 60 días seguidos', 's', 60],
  ['s75', '🌳', 'Racha de 75', 'Ve al menos 10 min durante 75 días seguidos', 's', 75],
  ['s100', '💯', 'Racha de 100', 'Ve al menos 10 min durante 100 días seguidos', 's', 100],
  ['s120', '🏹', 'Racha de 120', 'Ve al menos 10 min durante 120 días seguidos', 's', 120],
  ['s150', '🧗', 'Racha de 150', 'Ve al menos 10 min durante 150 días seguidos', 's', 150],
  ['s180', '⛰', 'Medio año seguido', 'Ve al menos 10 min durante 180 días seguidos', 's', 180],
  ['s200', '🎪', 'Racha de 200', 'Ve al menos 10 min durante 200 días seguidos', 's', 200],
  ['s250', '🛡', 'Racha de 250', 'Ve al menos 10 min durante 250 días seguidos', 's', 250],
  ['s300', '⚔', 'Racha de 300', 'Ve al menos 10 min durante 300 días seguidos', 's', 300],
  ['s365', '🌍', 'Un año seguido', 'Ve al menos 10 min durante 365 días seguidos', 's', 365],
  ['s500', '🏯', 'Racha de 500', 'Ve al menos 10 min durante 500 días seguidos', 's', 500],
  ['s730', '🗽', 'Dos años seguidos', 'Ve al menos 10 min durante 730 días seguidos', 's', 730],
  ['n10', '🌙', 'Noctámbulo', 'Ve 10 min pasada la 1 a. m.', 'n', 10],
  ['n30', '🌃', 'Trasnochador', 'Ve 30 min en total pasada la 1 a. m.', 'n', 30],
  ['n60', '🦉', 'Búho', 'Ve 60 min en total pasada la 1 a. m.', 'n', 60],
  ['n120', '🦇', 'Murciélago', 'Ve 2 horas en total pasada la 1 a. m.', 'n', 120],
  ['n240', '🧛', 'Vampiro', 'Ve 4 horas en total pasada la 1 a. m.', 'n', 240],
  ['n600', '🌑', 'Medianoche eterna', 'Ve 10 horas en total pasada la 1 a. m.', 'n', 600],
  ['n1200', '👻', 'Fantasma', 'Ve 20 horas en total pasada la 1 a. m.', 'n', 1200],
  ['e10', '🌅', 'Madrugador', 'Ve 10 min entre las 5 y las 7 a. m.', 'e', 10],
  ['e30', '☕', 'Café temprano', 'Ve 30 min en total entre las 5 y las 7 a. m.', 'e', 30],
  ['e60', '🐓', 'Gallo', 'Ve 60 min en total entre las 5 y las 7 a. m.', 'e', 60],
  ['e120', '🥐', 'Desayuno de cine', 'Ve 2 horas en total entre las 5 y las 7 a. m.', 'e', 120],
  ['e240', '🌄', 'Amanecer', 'Ve 4 horas en total entre las 5 y las 7 a. m.', 'e', 240],
  ['e600', '🐤', 'Pájaro madrugador', 'Ve 10 horas en total entre las 5 y las 7 a. m.', 'e', 600],
  ['e1200', '☀', 'Rey del alba', 'Ve 20 horas en total entre las 5 y las 7 a. m.', 'e', 1200],
  ['d1', '🍔', 'Un ratito', 'Ve 1 hora en un solo día', 'd', 1],
  ['d2', '🍟', 'Doble función', 'Ve 2 horas en un solo día', 'd', 2],
  ['d3', '🍕', 'Tarde de sofá', 'Ve 3 horas en un solo día', 'd', 3],
  ['d4', '🍗', 'Tarde larga', 'Ve 4 horas en un solo día', 'd', 4],
  ['d5', '🧸', 'Cinco de corrido', 'Ve 5 horas en un solo día', 'd', 5],
  ['d6', '🛋', 'Maratón', 'Ve 6 horas en un solo día', 'd', 6],
  ['d8', '🛏', 'Jornada completa', 'Ve 8 horas en un solo día', 'd', 8],
  ['d10', '🛌', 'Maratón extremo', 'Ve 10 horas en un solo día', 'd', 10],
  ['d12', '🧟', 'Medio día pegado', 'Ve 12 horas en un solo día', 'd', 12],
  ['d14', '🥴', 'Zombi de pantalla', 'Ve 14 horas en un solo día', 'd', 14],
  ['d16', '😵', 'Sin parpadear', 'Ve 16 horas en un solo día', 'd', 16],
  ['m1', '🎬', 'Primera película', 'Termina 1 película', 'm', 1],
  ['m2', '🎦', 'Dos películas', 'Termina 2 películas', 'm', 2],
  ['m3', '🎭', 'Tres películas', 'Termina 3 películas', 'm', 3],
  ['m5', '🎥', 'Cinco películas', 'Termina 5 películas', 'm', 5],
  ['m10', '🎞', 'Diez películas', 'Termina 10 películas', 'm', 10],
  ['m15', '🎫', 'Quince películas', 'Termina 15 películas', 'm', 15],
  ['m20', '🎤', 'Veinte películas', 'Termina 20 películas', 'm', 20],
  ['m25', '📽', 'Veinticinco películas', 'Termina 25 películas', 'm', 25],
  ['m30', '🎼', 'Treinta películas', 'Termina 30 películas', 'm', 30],
  ['m40', '🎨', 'Cuarenta películas', 'Termina 40 películas', 'm', 40],
  ['m50', '🏆', 'Cincuenta películas', 'Termina 50 películas', 'm', 50],
  ['m60', '🧨', 'Sesenta películas', 'Termina 60 películas', 'm', 60],
  ['m75', '🏟', 'Setenta y cinco películas', 'Termina 75 películas', 'm', 75],
  ['m100', '🎖', 'Cien películas', 'Termina 100 películas', 'm', 100],
  ['m150', '🏺', 'Ciento cincuenta películas', 'Termina 150 películas', 'm', 150],
  ['m200', '🏛', 'Doscientas películas', 'Termina 200 películas', 'm', 200],
  ['m250', '🗺', 'Doscientas cincuenta películas', 'Termina 250 películas', 'm', 250],
  ['m300', '🕍', 'Trescientas películas', 'Termina 300 películas', 'm', 300],
  ['m400', '🗼', 'Cuatrocientas películas', 'Termina 400 películas', 'm', 400],
  ['m500', '🌐', 'Quinientas películas', 'Termina 500 películas', 'm', 500],
  ['m750', '💫', 'Setecientas cincuenta películas', 'Termina 750 películas', 'm', 750],
  ['m1000', '🔮', 'Mil películas', 'Termina 1000 películas', 'm', 1000],
  ['p5', '📎', 'Cinco episodios', 'Termina 5 episodios', 'p', 5],
  ['p10', '📼', 'Diez episodios', 'Termina 10 episodios', 'p', 10],
  ['p15', '📌', 'Quince episodios', 'Termina 15 episodios', 'p', 15],
  ['p20', '📍', 'Veinte episodios', 'Termina 20 episodios', 'p', 20],
  ['p25', '💿', 'Veinticinco episodios', 'Termina 25 episodios', 'p', 25],
  ['p30', '📆', 'Treinta episodios', 'Termina 30 episodios', 'p', 30],
  ['p40', '📅', 'Cuarenta episodios', 'Termina 40 episodios', 'p', 40],
  ['p50', '📚', 'Cincuenta episodios', 'Termina 50 episodios', 'p', 50],
  ['p60', '🗒', 'Sesenta episodios', 'Termina 60 episodios', 'p', 60],
  ['p75', '📓', 'Setenta y cinco episodios', 'Termina 75 episodios', 'p', 75],
  ['p100', '📀', 'Cien episodios', 'Termina 100 episodios', 'p', 100],
  ['p150', '📖', 'Ciento cincuenta episodios', 'Termina 150 episodios', 'p', 150],
  ['p200', '🗂', 'Doscientos episodios', 'Termina 200 episodios', 'p', 200],
  ['p300', '📒', 'Trescientos episodios', 'Termina 300 episodios', 'p', 300],
  ['p400', '📕', 'Cuatrocientos episodios', 'Termina 400 episodios', 'p', 400],
  ['p500', '🏅', 'Quinientos episodios', 'Termina 500 episodios', 'p', 500],
  ['p750', '📗', 'Setecientos cincuenta episodios', 'Termina 750 episodios', 'p', 750],
  ['p1000', '🥇', 'Mil episodios', 'Termina 1000 episodios', 'p', 1000],
  ['p1500', '📘', 'Mil quinientos episodios', 'Termina 1500 episodios', 'p', 1500],
  ['p2000', '📙', 'Dos mil episodios', 'Termina 2000 episodios', 'p', 2000],
  ['p2500', '🎗', 'Dos mil quinientos episodios', 'Termina 2500 episodios', 'p', 2500],
  ['p3000', '🥈', 'Tres mil episodios', 'Termina 3000 episodios', 'p', 3000],
  ['p5000', '🧬', 'Cinco mil episodios', 'Termina 5000 episodios', 'p', 5000],
  ['c1', '✅', 'Serie completa', 'Termina una serie hasta su último episodio', 'c', 1],
  ['c2', '🧩', 'Dos series completas', 'Termina 2 series hasta su último episodio', 'c', 2],
  ['c3', '🎓', 'Tres series completas', 'Termina 3 series hasta su último episodio', 'c', 3],
  ['c5', '🏁', 'Cinco series completas', 'Termina 5 series hasta su último episodio', 'c', 5],
  ['c7', '🚩', 'Siete series completas', 'Termina 7 series hasta su último episodio', 'c', 7],
  ['c10', '🌠', 'Diez series completas', 'Termina 10 series hasta su último episodio', 'c', 10],
  ['c15', '🧱', 'Quince series', 'Termina 15 series hasta su último episodio', 'c', 15],
  ['c20', '🔑', 'Veinte series', 'Termina 20 series hasta su último episodio', 'c', 20],
  ['c25', '🪐', 'Veinticinco series', 'Termina 25 series hasta su último episodio', 'c', 25],
  ['c35', '🧲', 'Treinta y cinco series', 'Termina 35 series hasta su último episodio', 'c', 35],
  ['c50', '🛸', 'Cincuenta series', 'Termina 50 series hasta su último episodio', 'c', 50],
  ['c75', '🔝', 'Setenta y cinco series', 'Termina 75 series hasta su último episodio', 'c', 75],
  ['c100', '🌌', 'Cien series completas', 'Termina 100 series hasta su último episodio', 'c', 100],
  ['t1', '💡', 'Memoria de cine', 'Acierta las 3 preguntas de una trivia', 't', 1],
  ['t5', '🧠', 'Buena memoria', 'Acierta completas 5 trivias', 't', 5],
  ['t15', '🎬', 'Crítico de cine', 'Acierta completas 15 trivias', 't', 15],
  ['t40', '📽', 'Enciclopedia del cine', 'Acierta completas 40 trivias', 't', 40],
];
const SUM = ['ms', 'nightMs', 'earlyMs', 'mv', 'ep', 'sd', 'tr'];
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
    case 't': return sum(s, 'tr');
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

/* ---------- confeti ---------- */
// Sin argumento cae por toda la pantalla; con un <canvas> cae solo dentro de él (tarjeta de «TU Pelipe»)
export function confeti(en) {
  try {
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const c = en || document.createElement('canvas');
    if (en) { c.width = c.offsetWidth; c.height = c.offsetHeight; }
    else {
      c.style.cssText = 'position:fixed;left:0;top:0;width:100%;height:100%;z-index:10001;pointer-events:none';
      c.width = innerWidth; c.height = innerHeight;
      document.body.appendChild(c);
    }
    const g = c.getContext('2d'), col = ['#ff5a36', '#7fe3d9', '#2ec4b6', '#ffffff', '#c77dff', '#ffd08a'];
    const ps = Array.from({ length: en ? 70 : 150 }, () => ({
      x: c.width * (en ? Math.random() : 0.15 + Math.random() * 0.7), y: -20 - Math.random() * c.height * (en ? 0.7 : 0.4),
      vx: (Math.random() - 0.5) * 5, vy: (2 + Math.random() * 5) * (en ? 0.5 : 1), w: 6 + Math.random() * 7, h: 4 + Math.random() * 6,
      r: Math.random() * 6, vr: (Math.random() - 0.5) * 0.4, c: col[Math.floor(Math.random() * col.length)]
    }));
    const t0 = performance.now();
    (function f(t) {
      const k = t - t0;
      g.clearRect(0, 0, c.width, c.height);
      g.globalAlpha = Math.max(0, Math.min(1, (3400 - k) / 800));
      for (const p of ps) {
        p.x += p.vx; p.y += p.vy; p.vy += 0.05; p.r += p.vr;
        g.save(); g.translate(p.x, p.y); g.rotate(p.r); g.fillStyle = p.c; g.fillRect(-p.w / 2, -p.h / 2, p.w, p.h); g.restore();
      }
      if (k < 3400) requestAnimationFrame(f); else c.remove();
    })(t0);
  } catch { }
}

/* ---------- aviso ---------- */
let toastQ = [], toastOn = false;
function showToast(d, head) {
  toastQ.push([d, head || 'LOGRO DESBLOQUEADO']);
  if (toastOn) return;
  toastOn = true;
  const next = () => {
    const q = toastQ.shift();
    if (!q) { toastOn = false; return; }
    const x = q[0];
    let el = document.getElementById('lgtoast');
    if (!el) { el = document.createElement('div'); el.id = 'lgtoast'; document.body.appendChild(el); }
    el.innerHTML = `<small></small><b></b><span></span>`;
    el.querySelector('small').textContent = q[1];
    el.querySelector('b').textContent = x[1] + '  ' + x[2];
    el.querySelector('span').textContent = x[3];
    el.classList.add('show');
    confeti();
    setTimeout(() => { el.classList.remove('show'); setTimeout(next, 400); }, 5000);
  };
  next();
}

// si se desbloquean muchos de golpe (logros nuevos que ya cumplías), un solo aviso en vez de una cola larga
function anunciar(n) {
  if (!n || !n.length) return;
  if (n.length > 3) showToast(['lote', '🏆', n.length + ' logros desbloqueados', 'Míralos en Logros']);
  else n.forEach(d => showToast(d));
}

/* ---------- registro del tiempo ---------- */
// «Tu año en Pelipe»: s.yr = { y: año, b: totales con los que empezó ese año }; s.prev = resumen del año anterior ya cerrado.
// Pelipe nació en 2026, así que ese año parte de cero.
let genero = '';
export const setGenero = g => { genero = String(g || ''); };
const totales = s => Object.fromEntries(['ms', 'mv', 'ep', 'sd'].map(k => [k, sum(s, k)]));
const anoDe = s => Object.fromEntries(Object.entries(totales(s)).map(([k, v]) => [k, Math.max(0, v - (Number(s.yr.b && s.yr.b[k]) || 0))]));
function ano(s) {
  const y = new Date().getFullYear();
  if (s.yr && s.yr.y === y) return;
  if (s.yr) s.prev = { y: s.yr.y, ...anoDe(s), max: s.yr.max || 0 };
  s.yr = y === 2026 ? { y, b: {}, max: Number(s.maxDayMs) || 0 } : { y, b: totales(s), max: 0, ...(s.prev || sum(s, 'ms') ? {} : { n: 1 }) }; // n = equipo nuevo: falta descontar lo que traiga la cuenta
}
function add(ms) {
  const s = load();
  ano(s);
  s.ms = (Number(s.ms) || 0) + ms;
  const today = dayNum();
  if (s.dn !== today) { s.dn = today; s.dayMs = 0; }
  s.dayMs = (Number(s.dayMs) || 0) + ms;
  s.yr.max = Math.max(Number(s.yr.max) || 0, s.dayMs);
  if (genero) { s.gen = s.gen || {}; s.gen[genero] = (Number(s.gen[genero]) || 0) + ms; }
  if (s.dayMs > (Number(s.maxDayMs) || 0)) s.maxDayMs = s.dayMs;
  const hr = new Date().getHours();
  if (hr >= 1 && hr < 5) s.nightMs = (Number(s.nightMs) || 0) + ms;
  if (hr >= 5 && hr < 7) s.earlyMs = (Number(s.earlyMs) || 0) + ms;
  if (s.dayMs >= 600000) {
    s.days = Array.isArray(s.days) ? s.days : [];
    if (!s.days.includes(today)) s.days = [...s.days, today].slice(-800);
    s.best = Math.max(Number(s.best) || 0, streak(s.days, today));
  }
  const n = check(s);
  store(s);
  anunciar(n);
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
  anunciar(n);
  schedule();
}

/** Trivia con las 3 correctas. Cada película cuenta una sola vez. */
export function trivia(id) {
  const s = load();
  s.trv = Array.isArray(s.trv) ? s.trv : [];
  if (s.trv.includes(String(id))) return;
  s.trv.push(String(id));
  s.tr = (Number(s.tr) || 0) + 1;
  const n = check(s);
  store(s);
  anunciar(n);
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
  ano(s);
  if (s.yr.n) { for (const k of ['ms', 'mv', 'ep', 'sd']) s.yr.b[k] = (Number(s.yr.b[k]) || 0) + (oth[k] || 0); delete s.yr.n; }
  s.maxDayMs = Math.max(Number(s.maxDayMs) || 0, Number(c.maxDayMs) || 0);
  s.days = [...new Set([...(s.days || []), ...(c.days || []).map(Number)])].sort((a, b) => a - b).slice(-800);
  s.best = Math.max(Number(s.best) || 0, streak(s.days, dayNum()));
  s.un = s.un || {};
  for (const [k, t] of Object.entries(c.un || {})) if (!s.un[k] || (t && t < s.un[k])) s.un[k] = t;
  const n = check(s);
  store(s);
  // las medallas que ya se ganaron en la app/TV se marcan sin aviso ni confeti
  schedule();
}


/* ---------- datos para mostrar ---------- */
const fmtH = h => h < 1 ? Math.round(h * 60) + ' min' : (h < 10 ? h.toFixed(1) : String(Math.round(h))) + ' h';
const fmtVal = (t, v) => (t === 'h' || t === 'd') ? fmtH(v) : (t === 'n' || t === 'e') ? Math.round(v) + ' min' : t === 's' ? Math.round(v) + ' días' : String(Math.round(v));
const esc = x => String(x).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const levelIdx = () => { const h = sum(load(), 'ms') / 3600000; let lv = 0; LV_H.forEach((x, i) => { if (h >= x) lv = i; }); return lv; };
const has = id => !!(load().un || {})[id];

/** Datos de «Tu año en Pelipe». En enero (hasta que vuelva a ver algo o hasta el 10) sigue siendo el del año que terminó. */
export function anual() {
  flush();
  const s = load(), hoy = new Date();
  if (!s.yr) s.yr = { y: hoy.getFullYear(), b: {}, max: Number(s.maxDayMs) || 0 };
  const y = hoy.getMonth() === 0 ? hoy.getFullYear() - 1 : hoy.getFullYear();
  const d = s.yr.y === y ? { ...anoDe(s), max: s.yr.max || 0 } : s.prev && s.prev.y === y ? s.prev : null;
  if (!d) return null;
  const dias = (s.days || []).map(n => new Date(n * 864e5)).filter(x => x.getUTCFullYear() === y);
  const mes = Array(12).fill(0); dias.forEach(x => mes[x.getUTCMonth()]++);
  const nums = dias.map(x => Math.round(x / 864e5)).sort((a, b) => a - b);
  let racha = 0, r = 0; nums.forEach((n, i) => { r = i && n === nums[i - 1] + 1 ? r + 1 : 1; racha = Math.max(racha, r); });
  const g = Object.entries(s.gen || {}).sort((a, b) => b[1] - a[1])[0];
  const lv = resumen(), medallas = Object.values(s.un || {}).filter(t => new Date(Number(t)).getFullYear() === y).length;
  return { y, horas: d.ms / 3600000, mv: d.mv, ep: d.ep, series: d.sd, dias: dias.length, mes: dias.length ? mes.indexOf(Math.max(...mes)) : -1, racha, maraton: (d.max || 0) / 3600000, genero: g ? g[0] : '', medallas, nivel: lv.nivel, nivelNombre: lv.nombre };
}
export const horasTxt = h => fmtH(h);

export function resumen() {
  flush();
  const s = load();
  const h = sum(s, 'ms') / 3600000;
  const lv = levelIdx();
  const max = lv >= LV_H.length - 1;
  return {
    nivel: lv + 1, nombre: LV_N[lv], horas: h,
    pct: max ? 1 : (h - LV_H[lv]) / (LV_H[lv + 1] - LV_H[lv]),
    sig: max ? 'Nivel máximo' : `${fmtH(h)} de ${LV_H[lv + 1]} h para ${LV_N[lv + 1]}`,
    desbloqueados: Object.keys(s.un || {}).length
  };
}

/* ---------- perfil: apodo, animalito y título (premios de los logros) ---------- */
const KEYP = 'pelipe:perfil';
export const AV = ["🦊", "🐼", "🐨", "🦁", "🐯", "🐸", "🐵", "🐙", "🦄", "🐧", "🐢", "🦉", "🐬", "🦖", "🐰", "🐻", "🦋", "🐳", "🦔", "🐲", "🐶", "🐱", "🐭", "🐹", "🐮", "🐷", "🐔", "🐦", "🐤", "🦆", "🦅", "🦇", "🐺", "🐗", "🐴", "🐝", "🐌", "🐞", "🐜", "🐍", "🦎", "🦕", "🦑", "🦐", "🦀", "🐡", "🐠", "🐟", "🐋", "🦈", "🐊", "🐅", "🐆", "🦓", "🦍", "🐘", "🦛", "🦏", "🐪", "🐫", "🦒", "🦘", "🐃", "🐂", "🐄", "🐎", "🐖", "🐏", "🐑", "🦙", "🐐", "🦌", "🐕", "🐈", "🦃", "🦚", "🦜", "🦢", "🦩", "🐇", "🦝", "🦨", "🦡", "🦫", "🦦", "🦥", "🐁", "🐀", "🦭", "🪲", "🦂", "🦗", "🪱", "🦟"];
// Animalitos que solo se consiguen con un logro: [emoji, id del logro]
const EXC = [['🐿', 's7'], ['🪼', 'n60'], ['🪿', 'e60'], ['🦬', 'm50'], ['🦧', 'p200'], ['🦤', 'c3'], ['🦣', 'h250'], ['🐉', 'h1000']];
const nameOf = id => (DEFS.find(d => d[0] === id) || [])[2] || id;
const loadP = () => { try { return JSON.parse(localStorage.getItem(KEYP)) || {}; } catch { return {}; } };
const storeP = p => { try { localStorage.setItem(KEYP, JSON.stringify(p)); } catch { } };
const FIELDS = ['apodo', 'avatar', 'titulo'];
let perfilFn = null, perfilT = null;
const listeners = [];
export const onPerfil = fn => { listeners.push(fn); };
const emit = () => listeners.forEach(f => { try { f(); } catch { } });
function schedP() {
  if (!perfilFn) return;
  clearTimeout(perfilT);
  perfilT = setTimeout(async () => {
    const p = loadP();
    if (!p.dirty) return;
    const sent = { apodo: p.apodo || '', avatar: p.avatar || '', titulo: p.titulo || '' };
    try {
      await perfilFn(sent);
      const q = loadP();
      if (FIELDS.every(k => (q[k] || '') === sent[k])) { q.dirty = false; storeP(q); } // si cambió mientras se subía, sigue pendiente
      else schedP();
    } catch { /* sin permiso o sin red: se queda en este navegador y se reintenta en la próxima carga */ }
  }, 1500);
}
// fn({apodo, avatar, titulo}) guarda esos campos en users/{uid}; null al cerrar sesión
export function setPerfilSync(fn) { perfilFn = fn; if (fn && loadP().dirty) schedP(); else clearTimeout(perfilT); }
// Al traer la cuenta: se adoptan el apodo, animalito y título de la nube (los que puso la app o la TV), salvo cambios locales sin subir
export function mergePerfil(doc) {
  if (!doc || typeof doc !== 'object') return;
  const p = loadP();
  if (p.dirty) { schedP(); return; }
  let ch = false;
  for (const k of FIELDS) if (typeof doc[k] === 'string' && doc[k] !== (p[k] || '')) { p[k] = doc[k]; ch = true; }
  if (ch) { storeP(p); emit(); }
}
const marcoDe = lv => lv >= 11 ? ['#c77dff', 'Marco violeta'] : lv >= 9 ? ['#2ec4b6', 'Marco turquesa'] : lv >= 7 ? ['#ffc83d', 'Marco oro'] : lv >= 5 ? ['#c0c8d4', 'Marco plata'] : lv >= 3 ? ['#cd7f32', 'Marco bronce'] : ['', ''];
export function titulos() {
  const out = [];
  for (let i = 1; i <= levelIdx(); i++) out.push(LV_N[i]);
  const un = load().un || {};
  for (const d of DEFS) if (un[d[0]] && !out.includes(d[2])) out.push(d[2]);
  return out;
}
export function perfil() {
  const p = loadP(), lv = levelIdx(), m = marcoDe(lv);
  return { apodo: p.apodo || '', avatar: p.avatar || '', titulo: p.titulo || '', marco: m[0], marcoNombre: m[1], nivel: lv + 1 };
}
function setPerfil(cambios) {
  const p = loadP();
  for (const k of FIELDS) if (k in cambios) p[k] = String(cambios[k] || '');
  p.dirty = true;
  storeP(p);
  emit();
  schedP();
}
// Emoji del animalito con su marco de color (para la cabecera y el perfil)
export function avatarHtml(px) {
  const q = perfil();
  if (!q.avatar) return '';
  return `<span class="avemo" style="--px:${px || 30}px${q.marco ? ';--mc:' + q.marco : ''}" title="${esc(q.marcoNombre)}">${cineSvg(q.avatar) || esc(q.avatar)}</span>`;
}

// Al abrir Logros: si subiste de nivel desde la última vez, confeti y aviso
function avisarNivel() {
  const lv = levelIdx();
  let seen = -1;
  try { const v = localStorage.getItem('pelipe:lv_seen'); seen = v == null ? -1 : Number(v); localStorage.setItem('pelipe:lv_seen', String(lv)); } catch { }
  if (seen >= 0 && lv > seen) showToast(['', '🎉', `¡Subiste al nivel ${lv + 1}!`, LV_N[lv]], 'NUEVO NIVEL');
}

/* ---------- ventana «Personalizar» ---------- */
const LIM_T = 50; // títulos visibles antes del botón «Ver más logros»
export function personalizar(nombre, alCerrar) {
  document.getElementById('lgpers')?.remove();
  const ov = document.createElement('div');
  ov.id = 'lgpers'; ov.className = 'lgp-ov'; ov.setAttribute('role', 'dialog'); ov.setAttribute('aria-modal', 'true'); ov.setAttribute('aria-label', 'Personalizar');
  const box = document.createElement('div');
  box.className = 'lgp-box';
  ov.appendChild(box);
  const aviso = t => {
    let a = box.querySelector('.lgp-msg');
    if (!a) { a = document.createElement('div'); a.className = 'lgp-msg'; box.appendChild(a); }
    a.textContent = t; a.classList.add('on');
    clearTimeout(a._t); a._t = setTimeout(() => a.classList.remove('on'), 2600);
  };
  // Elegir NO cierra la ventana: solo se marca la opción (se cierra con «Cerrar», Esc o tocando fuera)
  const marca = () => {
    const q = perfil(), tits = ['', ...titulos()];
    box.querySelectorAll('[data-t]').forEach(b => b.classList.toggle('sel', tits[Number(b.dataset.t)] === q.titulo));
    box.querySelectorAll('[data-x]').forEach(b => b.classList.toggle('sel', has(EXC[Number(b.dataset.x)][1]) && EXC[Number(b.dataset.x)][0] === q.avatar));
    box.querySelectorAll('[data-ci]').forEach(b => { const c = CINE[Number(b.dataset.ci)]; b.classList.toggle('sel', has(c[3]) && c[0] === q.avatar); });
    box.querySelectorAll('[data-n]').forEach(b => b.classList.toggle('sel', AV[Number(b.dataset.n)] === q.avatar));
  };
  let cierra;
  const tecla = e => { if (e.key === 'Escape') cierra(); };
  cierra = () => { document.removeEventListener('keydown', tecla); ov.remove(); document.documentElement.classList.remove('lgp-open'); emit(); if (alCerrar) alCerrar(); };
  const q0 = perfil(), tits = ['', ...titulos()];
  box.innerHTML = `<h2>Personalizar</h2>
    <p class="muted lgp-info">${q0.marcoNombre ? esc(q0.marcoNombre) + ' (por tu nivel: ' + esc(LV_N[q0.nivel - 1]) + ')' : 'El marco del animalito se desbloquea al llegar al nivel 4 (Habitual).'}</p>
    <label class="lgp-nick">Apodo <input type="text" maxlength="20" placeholder="${esc(nombre || 'Tu apodo')}" value="${esc(q0.apodo)}" autocomplete="off"></label>
    <h3>Título bajo tu nombre</h3>
    <div class="lgp-tit">${tits.map((t, i) => `<button type="button" class="lgp-c${t === q0.titulo ? ' sel' : ''}" data-t="${i}"${i >= LIM_T && tits.indexOf(q0.titulo) < LIM_T ? ' style="display:none" data-mas="1"' : ''}>${t ? esc(t) : 'Sin título'}</button>`).join('')}${tits.length > LIM_T && tits.indexOf(q0.titulo) < LIM_T ? `<button type="button" class="btn ghost sm" data-vermas>Ver más logros (${tits.length - LIM_T})</button>` : ''}</div>
    <h3>Avatares de cine</h3>
    <p class="muted lgp-info">Cada uno se gana con un logro. Toca uno con candado para ver cuál.</p>
    <div class="lgp-cine">${CINE.map((c, i) => { const ok = has(c[3]); return `<button type="button" class="lgp-c lgp-ci${ok && c[0] === q0.avatar ? ' sel' : ''}${ok ? '' : ' lock'}" data-ci="${i}" aria-label="${ok ? c[2] : 'Bloqueado: ' + c[2] + ', logro ' + esc(nameOf(c[3]))}"><span class="cv">${cineSvg(c[0])}</span>${ok ? '' : `<span class="cl">${ic('candado')}</span>`}<span>${c[2]}</span></button>`; }).join('')}</div>
    <h3>Animalito</h3>
    <p class="muted lgp-info">Los de la primera fila se consiguen con logros (con candado = aún bloqueado).</p>
    <div class="lgp-av">${EXC.map((e, i) => { const ok = has(e[1]); return `<button type="button" class="lgp-c lgp-a${ok && e[0] === q0.avatar ? ' sel' : ''}${ok ? '' : ' lock'}" data-x="${i}" aria-label="${ok ? esc(e[0]) : 'Bloqueado: logro ' + esc(nameOf(e[1]))}">${ok ? e[0] : ic('candado')}</button>`; }).join('')}${AV.map((e, i) => `<button type="button" class="lgp-c lgp-a${e === q0.avatar ? ' sel' : ''}" data-n="${i}">${e}</button>`).join('')}</div>
    <div class="lgp-foot"><button type="button" class="btn" data-ok>Cerrar</button></div>`;
  const vm = box.querySelector('[data-vermas]');
  if (vm) vm.addEventListener('click', () => {
    box.querySelectorAll('[data-mas]').forEach(x => { x.style.display = ''; });
    const first = box.querySelector('[data-mas]');
    vm.remove();
    if (first) first.focus({ preventScroll: false });
  });
  const inp = box.querySelector('.lgp-nick input');
  let tn;
  inp.addEventListener('input', () => { clearTimeout(tn); tn = setTimeout(() => setPerfil({ apodo: inp.value.trim().slice(0, 20) }), 500); });
  box.querySelectorAll('[data-t]').forEach(b => b.addEventListener('click', () => { setPerfil({ titulo: tits[Number(b.dataset.t)] }); marca(); }));
  box.querySelectorAll('[data-x]').forEach(b => b.addEventListener('click', () => {
    const e = EXC[Number(b.dataset.x)];
    if (!has(e[1])) { aviso(`Se desbloquea con el logro «${nameOf(e[1])}»`); return; }
    setPerfil({ avatar: e[0] }); marca();
  }));
  box.querySelectorAll('[data-ci]').forEach(b => b.addEventListener('click', () => {
    const c = CINE[Number(b.dataset.ci)], d = DEFS.find(x => x[0] === c[3]);
    if (!has(c[3])) { aviso(`${c[2]}: se desbloquea con el logro «${nameOf(c[3])}»${d ? ' (' + d[3].charAt(0).toLowerCase() + d[3].slice(1) + ')' : ''}`); return; }
    setPerfil({ avatar: c[0] }); marca();
  }));
  box.querySelectorAll('[data-n]').forEach(b => b.addEventListener('click', () => { setPerfil({ avatar: AV[Number(b.dataset.n)] }); marca(); }));
  box.querySelector('[data-ok]').addEventListener('click', () => cierra());
  document.addEventListener('keydown', tecla);
  ov.addEventListener('pointerdown', e => { if (e.target === ov) cierra(); });
  document.body.appendChild(ov);
  document.documentElement.classList.add('lgp-open');
  const f = box.querySelector('.lgp-c.sel') || box.querySelector('[data-ok]');
  if (f) f.focus({ preventScroll: true });
}

export function render(box, o = {}) {
  flush();
  avisarNivel();
  const s = load(), r = resumen(), un = s.un || {};
  const racha = streak(s.days, dayNum());
  const q = perfil();
  const nombre = q.apodo || o.nombre || '';
  const cells = DEFS.map(d => {
    const ok = !!un[d[0]], v = value(s, d[4]), pct = Math.max(2, Math.min(100, v / d[5] * 100));
    const info = `${ok ? d[1] + ' ' : ''}${d[2]} — ${d[3]}\n${ok ? 'Desbloqueada' : 'Progreso: ' + fmtVal(d[4], v) + ' de ' + fmtVal(d[4], d[5])}`;
    return `<button type="button" class="lgm${ok ? ' ok' : ''}" data-info="${esc(info)}"><i>${ok ? d[1] : ic('candado')}</i><b>${esc(d[2])}</b>${ok ? '' : `<u><s style="width:${pct}%"></s></u>`}</button>`;
  }).join('');
  box.innerHTML = `<div class="wrap lg">
    <h1>Logros</h1>
    <div class="lg-prof">
      ${q.avatar ? avatarHtml(54) : `<span class="avemo" style="--px:54px">${ic('persona')}</span>`}
      <div class="lg-who"><b>${esc(nombre || 'Invitado')}</b>${q.titulo ? `<small>${esc(q.titulo)}</small>` : '<small class="muted">Sin título</small>'}</div>
      <button type="button" class="btn ghost sm" id="lg-pers">${ic('lapiz')} Personalizar</button>
    </div>
    ${o.logged === false ? '<p class="muted lg-sync">Inicia sesión para que tu apodo, animalito y título se vean también en la app y la TV.</p>' : ''}
    <div class="lg-head"><span class="lg-pill">Nivel ${r.nivel} · ${esc(r.nombre)}</span><div class="lg-bar"><s style="width:${Math.max(3, Math.round(r.pct * 100))}%"></s></div><small class="muted">${esc(r.sig)} · ${r.desbloqueados} de ${DEFS.length} logros</small></div>
    <div class="lg-stats">
      <div><b>${fmtH(r.horas)}</b><small>tiempo visto</small></div>
      <div><b>${sum(s, 'mv')}</b><small>películas</small></div>
      <div><b>${sum(s, 'ep')}</b><small>episodios</small></div>
      <div><b>${racha}</b><small>días de racha</small></div>
    </div>
    ${(Number(s.maxDayMs) || 0) > 0 ? `<p class="muted lg-extra">Mayor maratón: <b>${fmtH((Number(s.maxDayMs) || 0) / 3600000)}</b> en un día</p>` : ''}
    <div class="lg-grid">${cells}</div>
    <p class="lg-detail" id="lgd">Toca una medalla para ver cómo se gana.</p>
  </div>`;
  const d = box.querySelector('#lgd');
  box.querySelectorAll('.lgm').forEach(b => {
    const show = () => { d.textContent = b.dataset.info; };
    b.addEventListener('click', show); b.addEventListener('focus', show);
  });
  box.querySelector('#lg-pers').addEventListener('click', () => personalizar(o.nombre, () => { if (box.querySelector('#lgd')) render(box, o); }));
}
