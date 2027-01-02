/* Pantalla completa del reproductor con la marca de agua (la "P") incluida.
   Los videos propios (.mp4/.webm/HLS) se maximizan junto con su marco, no solo el video. */
(() => {
  const fsEl = () => document.fullscreenElement || document.webkitFullscreenElement;
  const ICON = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>';

  function mejorar(p) {
    if (p.dataset.pfs) return;
    const v = p.querySelector('video');
    if (!v) return;
    p.dataset.pfs = '1';
    // Chrome/Edge: quita el botón de pantalla completa del propio video y usamos el nuestro
    const cl = (v.getAttribute('controlslist') || 'nodownload').split(/\s+/).filter(Boolean);
    if (!cl.includes('nofullscreen')) cl.push('nofullscreen');
    v.setAttribute('controlslist', cl.join(' '));
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'pbt pfs';
    b.setAttribute('aria-label', 'Pantalla completa');
    b.title = 'Pantalla completa';
    b.innerHTML = ICON;
    p.appendChild(b);
    // Botón grande de play en el centro (estilo Netflix): aparece con el video en pausa y se oculta al reproducir
    const pp = document.createElement('button');
    pp.type = 'button';
    pp.className = 'pplay';
    pp.setAttribute('aria-label', 'Reproducir o pausar');
    pp.title = 'Reproducir / pausar';
    pp.innerHTML = '<svg class="i-play" viewBox="1.5 0 24 24" aria-hidden="true"><path fill="currentColor" d="M7 4.5v15a1 1 0 0 0 1.5.86l12.4-7.5a1 1 0 0 0 0-1.72L8.5 3.64A1 1 0 0 0 7 4.5z"/></svg><svg class="i-pause" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M7 4h3.4v16H7zM13.6 4H17v16h-3.4z"/></svg>';
    p.appendChild(pp);
    let tp;
    const sync = () => { clearTimeout(tp); tp = setTimeout(() => p.classList.toggle('paused', v.paused || v.ended), v.paused ? 180 : 0); };
    ['play', 'playing', 'pause', 'ended', 'loadedmetadata'].forEach(ev => v.addEventListener(ev, sync));
    v.addEventListener('timeupdate', () => { if (p.classList.contains('paused') !== (v.paused || v.ended)) sync(); }); // por si el navegador no avisó: el botón nunca se queda en «play» con el video andando
    p.classList.toggle('paused', v.paused);
    pp.addEventListener('click', e => {
      e.preventDefault(); e.stopPropagation();
      if (v.paused || v.ended) { if (v.ended) v.currentTime = 0; v.play().catch(() => { }); } else v.pause();
    });
    // Adelantar / atrasar 10 s (botones laterales, aviso en pantalla, teclado y doble toque)
    const mk = (cls, label, back) => {
      const k = document.createElement('button');
      k.type = 'button';
      k.className = 'pskip ' + cls;
      k.setAttribute('aria-label', label);
      k.title = label;
      k.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"' + (back ? '' : ' style="transform:scaleX(-1)"') + '><path d="M4.6 12.6A7.6 7.6 0 1 0 12 4.4" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"/><path d="M12.6 1.4 8.4 4.5l4.2 3.1" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/></svg><span>10</span>';
      k.addEventListener('click', e => { e.preventDefault(); e.stopPropagation(); saltar(v, back ? -10 : 10); });
      p.appendChild(k);
    };
    mk('pback', 'Atrasar 10 segundos', true);
    mk('pfwd', 'Adelantar 10 segundos', false);
    const h = document.createElement('div');
    h.className = 'phint';
    h.setAttribute('aria-hidden', 'true');
    p.appendChild(h);
    // Los botones aparecen al mover el mouse y se ocultan solos a los 3 s sin moverlo (también en pantalla completa)
    let idle;
    const act = () => { p.classList.add('act'); clearTimeout(idle); idle = setTimeout(() => p.classList.remove('act'), 3000); };
    p.addEventListener('pointermove', e => { if (e.pointerType === 'mouse') act(); }); // iPhone simula un «mousemove» en cada toque: por eso se mira que sea un mouse de verdad
    // Con el dedo: un toque sobre el video muestra los controles y otro los quita (también en pausa, con la clase «lim»)
    let habia = false;
    p.addEventListener('pointerdown', e => {
      if (e.pointerType !== 'touch') { p.classList.remove('lim'); act(); return; }
      habia = !p.classList.contains('lim') && (p.classList.contains('act') || p.classList.contains('paused'));
      if (e.target !== v) { p.classList.remove('lim'); act(); }
    });
    p.addEventListener('pointerup', e => {
      if (e.pointerType !== 'touch' || e.target !== v || p.classList.contains('pmo')) return;
      if (habia) { clearTimeout(idle); p.classList.remove('act'); p.classList.toggle('lim', v.paused); }
      else { p.classList.remove('lim'); act(); }
    });
    ['play', 'pause', 'ended'].forEach(ev => v.addEventListener(ev, () => p.classList.remove('lim')));
    p.addEventListener('mouseleave', () => { clearTimeout(idle); p.classList.remove('act'); });
    // Doble toque en el celular: tercio izquierdo atrasa, tercio derecho adelanta
    let lastTap = 0, lastX = 0;
    p.addEventListener('pointerup', e => {
      if (e.pointerType !== 'touch' || e.target.closest('button')) return;
      const r = p.getBoundingClientRect(), x = (e.clientX - r.left) / r.width, now = Date.now();
      if (now - lastTap < 320 && Math.abs(e.clientX - lastX) < 60 && (x < 0.35 || x > 0.65)) { saltar(v, x < 0.5 ? -10 : 10); lastTap = 0; } else { lastTap = now; lastX = e.clientX; }
    });
    flotante(p, v);
    controles(p, v); // barra propia con vista previa (miniaturas) al adelantar o atrasar
    opciones(p, v);  // chips de velocidad (1x) y temporizador (Apagar), abajo a la derecha
  }

  /* ===== Ventana flotante (picture-in-picture) y, solo en iPhone, el reproductor del sistema ===== */
  const I_PIP = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 11V6a1.5 1.5 0 0 0-1.5-1.5h-15A1.5 1.5 0 0 0 3 6v12a1.5 1.5 0 0 0 1.5 1.5H10" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/><rect x="13" y="13.5" width="8.5" height="6.5" rx="1.2" fill="currentColor"/></svg>';
  const I_SYS = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  function flotante(p, v) {
    const boton = (cls, txt, ico, f) => {
      const b = document.createElement('button');
      b.type = 'button'; b.className = 'pbt ' + cls; b.title = txt; b.setAttribute('aria-label', txt); b.innerHTML = ico;
      b.addEventListener('click', e => { e.preventDefault(); e.stopPropagation(); f(); });
      p.appendChild(b);
      return b;
    };
    const wk = () => { try { return !!(v.webkitSupportsPresentationMode && v.webkitSupportsPresentationMode('picture-in-picture')); } catch (_) { return false; } };
    const std = !!(document.pictureInPictureEnabled && v.requestPictureInPicture);
    if (std || wk()) {
      boton('ppip', 'Ventana flotante', I_PIP, () => {
        const no = () => avisoP('No se pudo abrir la ventana flotante');
        try {
          if (std) { const r = document.pictureInPictureElement === v ? document.exitPictureInPicture() : v.requestPictureInPicture(); if (r && r.catch) r.catch(no); }
          else v.webkitSetPresentationMode(v.webkitPresentationMode === 'picture-in-picture' ? 'inline' : 'picture-in-picture');
        } catch (_) { no(); }
      });
    }
    if (v.webkitEnterFullscreen) boton('pnat', 'Reproductor del iPhone, sin barras', I_SYS, () => window.__pelipeNativo && window.__pelipeNativo(v));
    // Al volver del reproductor del sistema o de la ventana flotante no deben quedar sus controles encima de los nuestros
    v.addEventListener('webkitpresentationmodechanged', () => { if (v.webkitPresentationMode === 'inline') v.controls = false; });
  }

  /* ===== Velocidad (1x) y temporizador de apagado: dos chips abajo a la derecha, justo encima de la barra (igual que en la app).
     Salen y se van junto con los controles. El temporizador es de toda la página: sigue contando al cambiar de episodio. ===== */
  const RATES = [0.5, 0.75, 1, 1.25, 1.5, 1.75, 2];
  const fmtR = r => String(r) + 'x';
  const SLP = [[0, 'Desactivado'], [-1, 'Al terminar el episodio'], [15, '15 minutos'], [30, '30 minutos'], [45, '45 minutos'], [60, '1 hora']];
  const sl = { end: 0, fin: false, t: null, w: null, iv: null };
  const estrecho = () => !!(window.matchMedia && matchMedia('(max-width:560px)').matches); // celular angosto: el chip del temporizador sin texto para no taparse con el tiempo
  const I_REL = '<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.500 2"/></svg>';
  const slLabel = () => sl.fin ? I_REL + ' Fin del ep.' : sl.end ? I_REL + ' ' + Math.max(1, Math.ceil((sl.end - Date.now()) / 60000)) + ' min' : (estrecho() ? I_REL : I_REL + ' Apagar');
  const slPaint = () => document.querySelectorAll('.pslp').forEach(b => { b.innerHTML = slLabel(); b.classList.toggle('on', !!(sl.fin || sl.end)); });
  addEventListener('resize', () => slPaint()); // al girar el celular: con o sin la palabra «Apagar»
  const avisoP = txt => document.querySelectorAll('.player').forEach(pl => {
    if (!pl.querySelector('video')) return;
    let a = pl.querySelector('.pavis');
    if (!a) { a = document.createElement('div'); a.className = 'pavis'; pl.appendChild(a); }
    a.textContent = txt; a.classList.add('on');
    clearTimeout(a._t); a._t = setTimeout(() => a.classList.remove('on'), 5000);
  });
  const slClear = () => { clearTimeout(sl.t); clearTimeout(sl.w); clearInterval(sl.iv); sl.t = sl.w = sl.iv = null; sl.end = 0; sl.fin = false; };
  const dormir = () => {
    slClear(); slPaint();
    document.querySelectorAll('video').forEach(x => { try { x.pause(); } catch (_) { } });
    avisoP('Temporizador: video en pausa');
  };
  // El siguiente episodio automático lo consulta: si el temporizador era «al terminar el episodio», se queda en pausa
  window.__pelipeStop = () => { if (!sl.fin) return false; dormir(); return true; };
  const slSet = m => {
    slClear();
    if (m === -1) { sl.fin = true; avisoP('Se apagará al terminar este episodio'); }
    else if (m > 0) {
      sl.end = Date.now() + m * 60000;
      sl.t = setTimeout(dormir, m * 60000);
      if (m > 1) sl.w = setTimeout(() => avisoP('Se apagará en 1 minuto'), m * 60000 - 60000);
      sl.iv = setInterval(slPaint, 20000);
      avisoP('Se apagará en ' + m + ' min');
    }
    slPaint();
  };
  function opciones(p, v) {
    if (p.querySelector('.popts')) return;
    const o = document.createElement('div');
    o.className = 'popts';
    o.innerHTML = '<button type="button" class="popt pvel" aria-haspopup="true" aria-label="Velocidad de reproducción"></button><button type="button" class="popt pslp" aria-haspopup="true" aria-label="Temporizador de apagado"></button><button type="button" class="popt psub" aria-haspopup="true" aria-label="Tamaño de subtítulos" title="Tamaño de subtítulos">Aa</button>';
    p.appendChild(o);
    const m = document.createElement('div');
    m.className = 'pmenu'; m.hidden = true;
    p.appendChild(m);
    const bv = o.querySelector('.pvel'), bs = o.querySelector('.pslp');
    let rate = 1;
    try { rate = Number(localStorage.getItem('pelipe:rate')) || 1; } catch (_) { }
    if (!RATES.includes(rate)) rate = 1;
    const apply = () => { try { v.defaultPlaybackRate = rate; v.playbackRate = rate; } catch (_) { } bv.textContent = fmtR(rate); bv.classList.toggle('on', rate !== 1); };
    ['loadedmetadata', 'play'].forEach(ev => v.addEventListener(ev, () => { if (v.playbackRate !== rate) { try { v.playbackRate = rate; } catch (_) { } } }));
    apply();
    bs.innerHTML = slLabel(); bs.classList.toggle('on', !!(sl.fin || sl.end));
    // al llegar al final con «Fin del episodio» (películas / último episodio) se limpia el temporizador
    v.addEventListener('ended', () => setTimeout(() => { if (sl.fin) dormir(); }, 80));
    const cerrar = () => { m.hidden = true; m.dataset.k = ''; p.classList.remove('pmo'); };
    const abrir = (k, items, cur, pick) => {
      if (!m.hidden && m.dataset.k === k) { cerrar(); return; }
      m.dataset.k = k;
      m.className = 'pmenu pm-' + k;
      m.innerHTML = items.map((it, i) => '<button type="button" class="pmi' + (it[0] === cur ? ' on' : '') + '" data-i="' + i + '">' + it[1] + '</button>').join('');
      m.hidden = false; p.classList.add('pmo');
      m.onclick = e => { const b = e.target.closest('[data-i]'); if (!b) return; e.stopPropagation(); pick(items[Number(b.dataset.i)][0]); cerrar(); };
      const f = m.querySelector('.on') || m.querySelector('.pmi'); if (f) f.focus({ preventScroll: true });
    };
    bv.addEventListener('click', e => { e.stopPropagation(); abrir('vel', RATES.map(r => [r, r === 1 ? '1x (normal)' : fmtR(r)]), rate, r => { rate = r; apply(); try { localStorage.setItem('pelipe:rate', String(r)); } catch (_) { } }); });
    bs.addEventListener('click', e => { e.stopPropagation(); abrir('slp', SLP, sl.fin ? -1 : sl.end ? -99 : 0, slSet); });
    // Tamaño de los subtítulos (se guarda): clase subz-0..3 en <html>, el CSS cambia video::cue
    const bz = o.querySelector('.psub');
    let sz = 1;
    try { const g = localStorage.getItem('pelipe:subsz'); if (g !== null && g !== '') sz = Number(g); } catch (_) { }
    if (!(sz >= 0 && sz <= 3)) sz = 1;
    const aplicaSz = () => { for (let i = 0; i < 4; i++) document.documentElement.classList.toggle('subz-' + i, i === sz); bz.classList.toggle('on', sz !== 1); };
    aplicaSz();
    bz.addEventListener('click', e => { e.stopPropagation(); abrir('sub', [[0, 'Pequeño'], [1, 'Mediano'], [2, 'Grande'], [3, 'Muy grande']], sz, r => { sz = r; aplicaSz(); try { localStorage.setItem('pelipe:subsz', String(r)); } catch (_) { } }); });
    p.addEventListener('pointerdown', e => { if (!m.hidden && !e.target.closest('.pmenu,.popts')) cerrar(); });
    p.addEventListener('keydown', e => { if (e.key === 'Escape' && !m.hidden) { e.stopPropagation(); cerrar(); (m.dataset.k === 'slp' ? bs : m.dataset.k === 'sub' ? bz : bv).focus(); } }, true);
  }
  // Mueve el video `d` segundos y muestra el aviso ⏪ 10 s / 10 s ⏩
  function saltar(v, d) {
    if (!v) return;
    const dur = isFinite(v.duration) ? v.duration : Infinity;
    v.currentTime = Math.max(0, Math.min(dur - 0.2, (v.currentTime || 0) + d));
    const h = v.closest('.player') && v.closest('.player').querySelector('.phint');
    if (!h) return;
    h.textContent = d < 0 ? '−10 s' : '+10 s';
    h.classList.remove('on');
    void h.offsetWidth;
    h.classList.add('on');
  }
  /* ===== Barra de controles propia, con vista previa (miniaturas) al adelantar o atrasar, como YouTube / Netflix =====
     Las miniaturas salen de unas "hojas" JPG que genera miniaturas.ps1 y se suben a R2 junto al video:
     Video.mp4 -> Video-thumbs-0.jpg, Video-thumbs-1.jpg ... (100 miniaturas de 192x108 por hoja, una cada 10 s).
     Si un video no tiene hojas, la barra funciona igual y solo muestra el tiempo. */
  const MT = { step: 10, w: 192, h: 108, per: 100 }; // debe coincidir con miniaturas.ps1
  const hms = s => { s = Math.max(0, Math.floor(s || 0)); const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60; return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(x).padStart(2, '0'); };
  const I_PLAY = '<svg class="i-play" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M7 4.5v15a1 1 0 0 0 1.5.86l12.4-7.5a1 1 0 0 0 0-1.72L8.5 3.64A1 1 0 0 0 7 4.5z"/></svg>';
  const I_PAUSE = '<svg class="i-pause" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M7 4h3.4v16H7zM13.6 4H17v16h-3.4z"/></svg>';
  const I_VOL = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M3 9v6h4l5 4V5L7 9z"/><path d="M15.5 8.5a5 5 0 0 1 0 7M18.2 5.8a9 9 0 0 1 0 12.4" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>';
  const I_MUTE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M3 9v6h4l5 4V5L7 9z"/><path d="M16 9.5l5 5M21 9.5l-5 5" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>';
  const SHEETS = new Map(), NOTH = new Set(); // hojas ya pedidas / videos que no tienen miniaturas
  const spriteBase = v => {
    const s = v.currentSrc || v.src || '';
    if (!/^https:\/\//i.test(s)) return '';
    try { const u = new URL(s); return /\.(mp4|m4v|webm)$/i.test(u.pathname) ? u.origin + u.pathname.replace(/\.[^./]+$/, '') + '-thumbs-' : ''; } catch (_) { return ''; }
  };
  const sheetOf = (base, i, onload) => {
    if (!base || NOTH.has(base)) return null;
    const k = base + i;
    let e = SHEETS.get(k);
    if (!e) {
      while (SHEETS.size > 14) SHEETS.delete(SHEETS.keys().next().value); // cada hoja pesa ~8 MB ya decodificada: se guardan pocas
      e = { ok: false, bad: false, img: new Image(), cbs: [] };
      e.img.onload = () => { e.ok = true; e.cbs.splice(0).forEach(f => f()); };
      e.img.onerror = () => { e.bad = true; e.cbs.length = 0; if (i === 0) NOTH.add(base); };
      e.img.src = base + i + '.jpg';
      SHEETS.set(k, e);
    }
    if (!e.ok && !e.bad && onload) e.cbs.push(onload);
    return e;
  };

  /* Dónde empiezan los créditos, sin marcarlos a mano: se miran las miniaturas del final y se busca el tramo seguido de cuadros casi negros (letras sobre fondo negro).
     Devuelve los segundos, o 0 si no se puede saber (sin miniaturas, créditos con dibujos o de colores, película muy oscura). La app usa las mismas reglas. */
  window.__pelipeCreditos = async (v, serie) => {
    const base = spriteBase(v), d = v.duration;
    if (!base || !isFinite(d) || d < 600) return 0;
    const N = Math.ceil(d / MT.step), lo = Math.ceil((d - (serie ? 300 : Math.min(900, d * 0.1))) / MT.step), cr = [], W = 96, H = 54;
    const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const g = cv.getContext('2d', { willReadFrequently: true });
    try {
      for (let h = Math.floor(lo / MT.per); h <= Math.floor((N - 1) / MT.per); h++) {
        const r = await fetch(base + h + '.jpg?cr=1'); // dirección aparte: la copia guardada por la vista previa no trae permiso para leer los píxeles
        if (!r.ok) return 0;
        const im = await createImageBitmap(await r.blob());
        const cols = Math.max(1, Math.round(im.width / MT.w)), rows = Math.max(1, Math.round(im.height / MT.h)), w = im.width / cols, a = im.height / rows;
        for (let i = Math.max(lo, h * MT.per); i < Math.min(N, (h + 1) * MT.per); i++) {
          const k = i % MT.per; if (k >= cols * rows) break;
          g.drawImage(im, (k % cols) * w, Math.floor(k / cols) * a, w, a, 0, 0, W, H);
          // Fondo negro de verdad y casi sin grises (una escena de noche sí los tiene). 2 = con letras, 1 = negro, 0 = no son créditos
          const x = g.getImageData(0, 0, W, H).data; let neg = 0, luz = 0;
          for (let j = 0; j < x.length; j += 4) { const l = x[j] * 0.3 + x[j + 1] * 0.59 + x[j + 2] * 0.11; if (l < 14) neg++; else if (l > 60) luz++; }
          neg /= W * H; luz /= W * H;
          cr[i] = neg < 0.72 || 1 - neg - luz > 0.15 ? 0 : luz >= 0.003 ? 2 : 1;
        }
        if (im.close) im.close();
      }
    } catch (_) { return 0; }
    let ini = -1, n = 0, letras = 0, hueco = 0;
    for (let i = N - 1; i >= lo; i--) { if (cr[i]) { n++; hueco = 0; if (cr[i] === 2) { letras++; ini = i; } } else if (++hueco > 3) break; }
    return n >= 6 && ini > lo && letras >= n * 0.6 && n / (N - ini) >= 0.8 ? ini * MT.step + 5 : 0;
  };

  function controles(p, v) {
    if (p.querySelector('.pbarc')) return;
    v.removeAttribute('controls'); v.controls = false;
    const bar = document.createElement('div');
    bar.className = 'pbarc';
    bar.innerHTML = '<div class="ptl" tabindex="0" role="slider" aria-label="Progreso del video" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0"><div class="ptk"><i class="pbuf"></i><i class="pplayed"></i><b class="pknob"></b></div><div class="pth" hidden><div class="pimg" hidden></div><span class="ptt">0:00</span></div></div>'
      + '<div class="prow"><button type="button" class="pbt pp2" aria-label="Reproducir o pausar"></button><span class="ptime">0:00 / 0:00</span><span class="psp"></span><button type="button" class="pbt pmu" aria-label="Silenciar"></button><input class="pvr" type="range" min="0" max="1" step="0.05" value="1" aria-label="Volumen"></div>';
    p.appendChild(bar);
    const $ = q => bar.querySelector(q);
    const tl = $('.ptl'), played = $('.pplayed'), buf = $('.pbuf'), knob = $('.pknob'), th = $('.pth'), img = $('.pimg'), tt = $('.ptt'), tm = $('.ptime'), pv = $('.pvr'), mu = $('.pmu'), pp2 = $('.pp2');
    pp2.innerHTML = I_PLAY + I_PAUSE;
    // Pantalla completa, ventana flotante y (iPhone) reproductor del sistema: en la barra, al lado del play y con su mismo diseño
    ['.ppip', '.pnat', '.pfs'].forEach(q => { const x = p.querySelector(q); if (x) pp2.after(x); });
    let scrub = false, hover = false, lastF = 0;
    const dur = () => (isFinite(v.duration) && v.duration > 0 ? v.duration : 0);
    const frac = e => { const r = tl.getBoundingClientRect(); return r.width ? Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)) : 0; };
    const paint = f => { const x = (f * 100) + '%'; played.style.width = x; knob.style.left = x; };
    const tick = () => {
      const d = dur(), t = v.currentTime || 0;
      if (!scrub) paint(d ? Math.min(1, t / d) : 0);
      let be = 0;
      try { for (let i = 0; i < v.buffered.length; i++) if (v.buffered.start(i) <= t + 0.5 && v.buffered.end(i) >= t) be = v.buffered.end(i); } catch (_) { }
      buf.style.width = d ? Math.min(100, be / d * 100) + '%' : '0';
      tm.textContent = hms(scrub ? lastF * d : t) + ' / ' + hms(d);
      tl.setAttribute('aria-valuenow', String(d ? Math.round(t / d * 100) : 0));
      tl.setAttribute('aria-valuetext', hms(t) + ' de ' + hms(d));
    };
    ['timeupdate', 'durationchange', 'loadedmetadata', 'progress', 'seeked', 'play', 'pause', 'emptied'].forEach(ev => v.addEventListener(ev, tick));
    tick();

    // Vista previa: miniatura (si hay hojas) + hora, sobre el punto de la barra
    const show = f => {
      const d = dur();
      if (!d) return;
      lastF = f;
      const t = f * d, r = tl.getBoundingClientRect(), sc = p.clientWidth >= 1100 ? 1.25 : p.clientWidth < 520 ? 0.8 : 1;
      let ok = false;
      const base = spriteBase(v);
      if (base && !NOTH.has(base)) {
        const i = Math.min(Math.floor(t / MT.step), Math.max(0, Math.ceil(d / MT.step) - 1));
        const e = sheetOf(base, Math.floor(i / MT.per), () => { if (!th.hidden) show(lastF); });
        if (e && e.ok) {
          const nw = e.img.naturalWidth, nh = e.img.naturalHeight, cols = Math.max(1, Math.round(nw / MT.w)), rows = Math.max(1, Math.round(nh / MT.h));
          const k = Math.min(i % MT.per, cols * rows - 1), c = k % cols, rw = Math.floor(k / cols);
          img.style.cssText = 'width:' + (MT.w * sc) + 'px;height:' + (MT.h * sc) + 'px;background-image:url("' + e.img.src + '");background-size:' + (nw * sc) + 'px ' + (nh * sc) + 'px;background-position:' + (-c * MT.w * sc) + 'px ' + (-rw * MT.h * sc) + 'px';
          ok = true;
        }
      }
      img.hidden = !ok;
      tt.textContent = hms(t);
      th.hidden = false;
      const w = th.offsetWidth;
      th.style.left = Math.max(w / 2, Math.min(r.width - w / 2, f * r.width)) + 'px';
    };
    const hide = () => { th.hidden = true; };
    const prefetch = () => { const b = spriteBase(v); if (b) sheetOf(b, Math.floor((v.currentTime || 0) / MT.step / MT.per)); };
    v.addEventListener('playing', () => setTimeout(prefetch, 1500), { once: true });
    tl.addEventListener('pointerenter', e => { if (e.pointerType === 'mouse') { hover = true; prefetch(); } });
    tl.addEventListener('pointerleave', () => { hover = false; if (!scrub) hide(); });
    tl.addEventListener('pointermove', e => {
      if (scrub) { const f = frac(e); paint(f); show(f); tick(); }
      else if (e.pointerType === 'mouse') show(frac(e));
    });
    tl.addEventListener('pointerdown', e => {
      if ((e.pointerType === 'mouse' && e.button !== 0) || !dur()) return;
      e.preventDefault();
      scrub = true; p.classList.add('scrub');
      try { tl.setPointerCapture(e.pointerId); } catch (_) { }
      const f = frac(e); paint(f); show(f); tick();
    });
    const fin = e => {
      if (!scrub) return;
      scrub = false; p.classList.remove('scrub');
      const d = dur();
      if (e.type === 'pointerup' && d) { try { v.currentTime = frac(e) * d; } catch (_) { } }
      if (!hover) hide();
      tick();
    };
    tl.addEventListener('pointerup', fin);
    tl.addEventListener('pointercancel', fin);

    // Reproducir / pausar: botón de la barra, un clic sobre el video (con ratón) o la barra espaciadora
    const tog = () => { if (v.paused || v.ended) { if (v.ended) v.currentTime = 0; v.play().catch(() => { }); } else v.pause(); };
    pp2.addEventListener('click', e => { e.stopPropagation(); tog(); });
    let ct = 0, pt = 'mouse';
    p.addEventListener('pointerdown', e => { pt = e.pointerType; }, true);
    p.addEventListener('click', e => {
      if (e.target !== v) return;
      if (e.detail > 1) { clearTimeout(ct); return; } // doble clic = pantalla completa (lo maneja el otro bloque)
      if (pt === 'touch') return;                      // en el celular, un toque solo muestra los controles
      ct = setTimeout(tog, 230);
    });

    // Volumen (se recuerda entre videos)
    const volIcon = () => { const off = v.muted || v.volume === 0; mu.innerHTML = off ? I_MUTE : I_VOL; mu.setAttribute('aria-label', off ? 'Activar sonido' : 'Silenciar'); pv.value = off ? 0 : v.volume; pv.style.setProperty('--v', pv.value * 100 + '%'); };
    try { const s = JSON.parse(localStorage.getItem('pelipe:vol')); if (s) { if (typeof s.v === 'number') v.volume = Math.max(0, Math.min(1, s.v)); v.muted = !!s.m; } } catch (_) { }
    v.addEventListener('volumechange', () => { volIcon(); try { localStorage.setItem('pelipe:vol', JSON.stringify({ v: v.volume, m: v.muted })); } catch (_) { } });
    volIcon();
    mu.addEventListener('click', e => { e.stopPropagation(); v.muted = !v.muted; if (!v.muted && v.volume === 0) v.volume = 0.5; });
    pv.addEventListener('input', () => { const x = Number(pv.value); v.volume = x; v.muted = x === 0; });

    // Subtítulos: mientras la barra se ve, se suben un poco para que no queden tapados
    let vis = false;
    const lift = () => {
      try {
        for (const t of v.textTracks) {
          if (t.mode !== 'showing' || !t.cues || t._lift === vis) continue;
          for (const c of t.cues) { try { c.snapToLines = true; c.line = vis ? -4 : 'auto'; } catch (_) { } }
          t._lift = vis;
        }
      } catch (_) { }
    };
    const checkVis = () => { const n = p.classList.contains('act') || p.classList.contains('paused') || p.classList.contains('scrub'); if (n !== vis) { vis = n; lift(); } };
    new MutationObserver(checkVis).observe(p, { attributes: true, attributeFilter: ['class'] });
    v.addEventListener('timeupdate', lift);
    checkVis();
  }
  // Teclado: espacio / K = pausa, M = silencio, F = pantalla completa
  document.addEventListener('keydown', e => {
    if (e.altKey || e.ctrlKey || e.metaKey) return;
    const k = String(e.key).toLowerCase();
    if (k !== ' ' && k !== 'k' && k !== 'm' && k !== 'f') return;
    const t = e.target, tag = t && t.tagName;
    if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || tag === 'BUTTON' || tag === 'A' || (t && t.isContentEditable)) return;
    if (!/^#\/ver\//.test(location.hash)) return;
    const full = fsEl(), p = full && full.classList && full.classList.contains('player') ? full : (activo && document.contains(activo) ? activo : document.querySelector('.player'));
    const b = p && p.querySelector(k === 'm' ? '.pmu' : k === 'f' ? '.pfs' : '.pp2');
    if (!b) return;
    e.preventDefault();
    b.click();
  });
  // Teclado: ← y → mueven 10 s (sobre el reproductor activo)
  let activo = null;
  document.addEventListener('pointerover', e => { const p = e.target.closest && e.target.closest('.player'); if (p && p.querySelector('video')) activo = p; });
  document.addEventListener('focusin', e => { const p = e.target.closest && e.target.closest('.player'); if (p && p.querySelector('video')) activo = p; });
  document.addEventListener('keydown', e => {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
    if (e.altKey || e.ctrlKey || e.metaKey || e.shiftKey) return;
    const t = e.target, tag = t && t.tagName;
    if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || (t && t.isContentEditable)) return;
    const full = fsEl();
    const p = full && full.classList && full.classList.contains('player') ? full : (activo && document.contains(activo) ? activo : document.querySelector('.player'));
    const v = p && p.querySelector('video');
    if (!v) return;
    e.preventDefault();
    e.stopPropagation();
    saltar(v, e.key === 'ArrowLeft' ? -10 : 10);
  }, true);
  // La "P" de marca de agua (con su play, que guiña cada par de minutos)
  const P_SVG = '<svg viewBox="168 112 236 288" aria-hidden="true"><path fill="#2ec4b6" fill-rule="evenodd" d="M168 112H292A112 112 0 0 1 292 336H240V400H168ZM240 176V272H292A48 48 0 0 0 292 176Z"/><path fill="#178a81" d="M404 224A112 112 0 0 1 292 336H240V272H292A48 48 0 0 0 340 224Z"/><path fill="#86e6dc" d="M240 112H292A112 112 0 0 1 404 224H340A48 48 0 0 0 292 176H240Z"/><path class="tri" fill="#ff5a36" d="M269 197V251L313 224Z"/></svg>';
  function marca(p) {
    if (p.querySelector('.pmark')) return;
    const m = document.createElement('span');
    m.className = 'pmark';
    m.setAttribute('aria-hidden', 'true');
    m.innerHTML = P_SVG;
    p.appendChild(m);
  }
  function guinar() {
    document.querySelectorAll('.pmark').forEach(m => {
      m.classList.remove('wink');
      void m.getBoundingClientRect(); // reinicia la animación
      m.classList.add('wink');
      setTimeout(() => m.classList.remove('wink'), 900);
    });
  }
  // La "P" del logo de la página también guiña (primero a los 6 s y luego cada 40 s)
  function guinarLogo() {
    document.querySelectorAll('.logo-p').forEach(m => {
      m.classList.remove('wink');
      void m.getBoundingClientRect();
      m.classList.add('wink');
      setTimeout(() => m.classList.remove('wink'), 900);
    });
  }
  setTimeout(guinarLogo, 6000);
  setInterval(guinarLogo, 40000);
  setTimeout(guinar, 15000);          // primer guiño poco después de abrir el video
  setInterval(guinar, 120000);        // luego cada 2 minutos
  const buscar = () => document.querySelectorAll('.player').forEach(p => { marca(p); mejorar(p); });
  new MutationObserver(buscar).observe(document.documentElement, { childList: true, subtree: true });
  buscar();

  // Pantalla completa "de página": se maximiza TODA la página (no solo el reproductor) y el reproductor se estira con CSS
  // (html.pfs-on). Así, al cambiar de episodio y dibujarse un reproductor nuevo, la pantalla completa NO se pierde (como en Netflix).
  const raiz = document.documentElement;
  const bloquear = () => { try { screen.orientation.lock('landscape').catch(() => { }); } catch (_) { } };
  // iPhone: solo deja maximizar el video, y ahí hacen falta los controles del sistema (se quitan al salir)
  const nativoFs = v => { if (!v || !v.webkitEnterFullscreen) return; v.controls = true; v.addEventListener('webkitendfullscreen', () => { v.controls = false; }, { once: true }); try { v.webkitEnterFullscreen(); } catch (_) { } };
  const entrarFs = v => {
    const rq = raiz.requestFullscreen || raiz.webkitRequestFullscreen;
    // iPhone: Safari solo maximiza el video pelado, sin nuestros botones (por eso no servía «Saltar intro»).
    // En su lugar el reproductor llena la página con CSS, con todos los botones; el del sistema queda a un toque (.pnat).
    if (!rq) { raiz.classList.add('pfs-on', 'pfs-sim'); return; }
    raiz.classList.add('pfs-on');
    let r;
    try { r = rq.call(raiz); } catch (_) { r = null; }
    // En Android, Chrome muestra su propio aviso («Arrastra el dedo…») justo donde van los botones y la página no puede quitarlo: se esconden los controles y salen al tocar
    if (matchMedia('(pointer:coarse)').matches && v && !v.paused) setTimeout(() => { const p = v.closest('.player'); if (p) p.classList.remove('act'); }, 250);
    if (r && r.then) r.then(bloquear).catch(() => { raiz.classList.remove('pfs-on'); nativoFs(v); });
    else if (!r && !fsEl()) setTimeout(() => { if (!fsEl()) raiz.classList.remove('pfs-on'); }, 600);
  };
  window.__pelipeNativo = nativoFs;
  const salirFs = () => {
    raiz.classList.remove('pfs-on', 'pfs-sim');
    if (fsEl()) { try { (document.exitFullscreen || document.webkitExitFullscreen).call(document); } catch (_) { } }
  };
  document.addEventListener('click', e => {
    const b = e.target.closest && e.target.closest('.pfs');
    if (!b) return;
    e.preventDefault();
    e.stopPropagation();
    const p = b.closest('.player'), v = p.querySelector('video');
    if (fsEl() || raiz.classList.contains('pfs-on')) { salirFs(); return; }
    entrarFs(v);
  }, true);
  // Si se sale de la pantalla completa (Esc, gesto del celular) se quita el modo; si se deja la página del video, se sale también
  const finFs = () => { if (!fsEl()) { raiz.classList.remove('pfs-on'); try { screen.orientation.unlock(); } catch (_) { } } };
  document.addEventListener('fullscreenchange', finFs);
  document.addEventListener('webkitfullscreenchange', finFs);
  addEventListener('hashchange', () => { if (raiz.classList.contains('pfs-on') && !/^#\/ver\//.test(location.hash)) salirFs(); });

  // Doble clic sobre el video: el navegador maximiza solo el <video> (se pierden la P y la caja de siguiente episodio).
  // Lo desviamos a nuestro botón, que maximiza el reproductor completo.
  document.addEventListener('dblclick', e => {
    const v = e.target && e.target.closest && e.target.closest('.player video');
    if (!v) return;
    const b = v.closest('.player').querySelector('.pfs');
    if (!b) return;
    e.preventDefault();
    e.stopPropagation();
    b.click();
  }, true);
  // Red de seguridad: si algo maximiza solo el <video> (menú del navegador, extensiones), se pasa a pantalla completa de página
  document.addEventListener('fullscreenchange', () => {
    const f = fsEl();
    if (f && f.tagName === 'VIDEO' && f.closest && f.closest('.player')) {
      raiz.classList.add('pfs-on');
      const rq = raiz.requestFullscreen || raiz.webkitRequestFullscreen;
      try { const r = rq.call(raiz); if (r && r.catch) r.catch(() => { raiz.classList.remove('pfs-on'); }); } catch (_) { raiz.classList.remove('pfs-on'); }
    }
  });
})();


/* Navidad: luces + nieve sobre el logo (del 20 de noviembre al 31 de diciembre, desde 2027; ?navidad=1 la fuerza y ?navidad=0 la apaga) */
(function () {
  const f = location.search + location.hash;
  const d = new Date(), m = d.getMonth() + 1, dia = d.getDate();
  let on = d.getFullYear() > 2026 && ((m === 11 && dia >= 20) || m === 12);
  if (/navidad=1/.test(f)) on = true;
  if (/navidad=0/.test(f)) on = false;
  if (!on) return;
  document.documentElement.classList.add('navidad');
  const COL = ['#ff3b3b', '#3bd15f', '#ffd23b', '#3b9bff', '#ff8a3d'];
  let flakes = [], cv = null, cx = null, anim = 0;
  function luces(lg) {
    let s = lg.querySelector('.xm-lights');
    if (!s) { s = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); s.setAttribute('class', 'xm-lights'); s.setAttribute('aria-hidden', 'true'); lg.insertBefore(s, lg.firstChild); }
    const w = lg.offsetWidth, h = 34, n = Math.max(5, Math.round(w / 30));
    s.setAttribute('viewBox', '0 0 ' + w + ' ' + h); s.style.width = w + 'px'; s.style.height = h + 'px';
    let t = '<path class="xm-wire" d="M0 4 Q ' + w / 2 + ' 26 ' + w + ' 4"/>';
    for (let i = 0; i <= n; i++) {
      const k = i / n, x = k * w, y = (1 - k) * (1 - k) * 4 + 2 * (1 - k) * k * 26 + k * k * 4, c = COL[i % 5];
      t += '<g class="xm-bulb"><line x1="' + x + '" y1="' + y + '" x2="' + x + '" y2="' + (y + 3) + '" stroke="#1f4a2c" stroke-width="2.5"/><ellipse cx="' + x + '" cy="' + (y + 8) + '" rx="3.6" ry="5" fill="' + c + '"/><ellipse cx="' + x + '" cy="' + (y + 8) + '" rx="8" ry="9.5" fill="' + c + '" opacity=".25"/></g>';
    }
    s.innerHTML = t;
  }
  function nieve(lg) {
    if (!cv) { cv = document.createElement('canvas'); cv.className = 'xm-snow'; cv.setAttribute('aria-hidden', 'true'); lg.appendChild(cv); cx = cv.getContext('2d'); }
    cv.style.left = '-14px'; cv.style.top = '-6px';
    cv.width = lg.offsetWidth + 28; cv.height = lg.offsetHeight + 12;
    flakes = Array.from({ length: 22 }, () => ({ x: Math.random() * cv.width, y: Math.random() * cv.height, r: 0.9 + Math.random() * 1.9, v: 0.25 + Math.random() * 0.7, a: Math.random() * 6 }));
    if (!anim && !matchMedia('(prefers-reduced-motion:reduce)').matches) { anim = 1; loop(); }
  }
  function loop() {
    if (!cv || !cv.isConnected) { anim = 0; return; }
    if (!document.hidden) {
      cx.clearRect(0, 0, cv.width, cv.height); cx.fillStyle = 'rgba(255,255,255,.9)';
      for (const p of flakes) { p.y += p.v; p.a += 0.03; p.x += Math.sin(p.a) * 0.35; if (p.y > cv.height) { p.y = -3; p.x = Math.random() * cv.width; } cx.beginPath(); cx.arc(p.x, p.y, p.r, 0, 7); cx.fill(); }
    }
    requestAnimationFrame(loop);
  }
  function montar() {
    const lg = document.querySelector('header .logo') || document.querySelector('.logo');
    if (!lg || !lg.offsetWidth) return;
    luces(lg); nieve(lg);
  }
  window.addEventListener('load', montar);
  window.addEventListener('resize', () => { clearTimeout(montar.t); montar.t = setTimeout(montar, 200); });
  setTimeout(montar, 300);
})();
