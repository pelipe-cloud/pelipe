// Inicio de sesión con Google + guardado en la nube (Firebase Auth y Firestore).
// Si no hay configuración de Firebase, `Cloud.enabled` queda en false y el sitio
// funciona igual, guardando favoritas y listas solo en el navegador.
const V = '10.14.1';
const cfg = (window.CONFIG || {}).FIREBASE;
let enabled = !!(cfg && cfg.apiKey);
let auth, db, fb = {};

// Firebase se carga en segundo plano: la página se pinta sin esperar a que termine (antes bloqueaba todo el sitio).
// `ready` se resuelve en true cuando Firebase quedó listo, o en false si no pudo cargarse.
const ready = (async () => {
  if (!enabled) return false;
  try {
    const [app, a, f] = await Promise.all([
      import(`https://www.gstatic.com/firebasejs/${V}/firebase-app.js`),
      import(`https://www.gstatic.com/firebasejs/${V}/firebase-auth.js`),
      import(`https://www.gstatic.com/firebasejs/${V}/firebase-firestore.js`)
    ]);
    const inst = app.initializeApp(cfg);
    auth = a.getAuth(inst);
    db = f.getFirestore(inst);
    fb = { ...a, ...f };
    return true;
  } catch (e) {
    console.error('Firebase no pudo cargarse:', e);
    enabled = false;
    return false;
  }
})();

const listeners = [];

export const Cloud = {
  get enabled() { return enabled; },
  ready,
  onUser(cb) { listeners.push(cb); return ready.then(ok => ok ? fb.onAuthStateChanged(auth, cb) : undefined); },
  // Si la persona ya reaccionó como visitante (sesión anónima), se vincula su cuenta de Google
  // a esa misma sesión para conservar sus reacciones.
  async signIn() {
    if (!fb.GoogleAuthProvider) await ready; // solo espera si Firebase aún no terminó de cargar
    const prov = new fb.GoogleAuthProvider();
    const cu = auth.currentUser;
    if (cu && cu.isAnonymous) {
      try {
        const r = await fb.linkWithPopup(cu, prov);
        listeners.forEach(f => f(r.user)); // vincular no dispara onAuthStateChanged
        return r;
      } catch (e) {
        if (e.code !== 'auth/credential-already-in-use') throw e;
      }
    }
    return fb.signInWithPopup(auth, prov);
  },
  signOut() { return fb.signOut(auth); },

  // Reacciones: una por persona (visitante anónimo o con Google), en peliculas/{id}/votos/{uid}
  currentUid() { return auth && auth.currentUser ? auth.currentUser.uid : null; },
  async ensureUid() {
    if (auth.authStateReady) await auth.authStateReady(); // primero se recupera la sesión guardada: así nunca se crea una de visitante encima de una cuenta
    if (auth.currentUser) return auth.currentUser.uid;
    return (await fb.signInAnonymously(auth)).user.uid;
  },
  async getVote(peli, uid) {
    const s = await fb.getDoc(fb.doc(db, 'peliculas', peli, 'votos', uid));
    return s.exists() ? s.data().tipo : null;
  },
  setVote(peli, uid, tipo) { return fb.setDoc(fb.doc(db, 'peliculas', peli, 'votos', uid), { tipo, t: Date.now() }); },
  removeVote(peli, uid) { return fb.deleteDoc(fb.doc(db, 'peliculas', peli, 'votos', uid)); },
  async countVotes(peli, tipos) {
    const col = fb.collection(db, 'peliculas', peli, 'votos');
    const r = await Promise.all(tipos.map(t => fb.getCountFromServer(fb.query(col, fb.where('tipo', '==', t)))));
    return Object.fromEntries(tipos.map((t, i) => [t, r[i].data().count]));
  },

  // Total de reacciones de una película (o solo las posteriores a `since`, en ms) — para los rankings
  async countAll(peli, since) {
    const col = fb.collection(db, 'peliculas', peli, 'votos');
    return (await fb.getCountFromServer(since ? fb.query(col, fb.where('t', '>=', since)) : col)).data().count;
  },

  // Pie del sitio: presencia (visitas recientes) y totales
  beat(uid) { return fb.setDoc(fb.doc(db, 'presencia', uid), { t: fb.serverTimestamp() }); },
  async countOnline(min) {
    const q = fb.query(fb.collection(db, 'presencia'), fb.where('t', '>=', fb.Timestamp.fromMillis(Date.now() - min * 60000)));
    return (await fb.getCountFromServer(q)).data().count;
  },
  async countPeliculas() { return (await fb.getCountFromServer(fb.collection(db, 'peliculas'))).data().count; },
  async countReacciones() { return (await fb.getCountFromServer(fb.collectionGroup(db, 'votos'))).data().count; },

  async load(uid) {
    const s = await fb.getDoc(fb.doc(db, 'users', uid));
    return s.exists() ? s.data() : null;
  },
  // merge: true conserva los campos que la web no maneja (p. ej. "logros", que también escribe la app/TV)
  save(uid, data) { return fb.setDoc(fb.doc(db, 'users', uid), data, { merge: true }); },
  // Logros: cada equipo escribe solo su parte en logros.dev.<equipo>; días y medallas se unen
  saveLogros(uid, logros) { return fb.setDoc(fb.doc(db, 'users', uid), { logros }, { merge: true }); },
  // Solicitudes de películas/series (para el aviso «Ya está»): mismo campo que usa la app/TV
  savePedidos(uid, pedidos) { return fb.setDoc(fb.doc(db, 'users', uid), { pedidos }, { merge: true }); },
  // Perfil (apodo, animalito y título): mismos campos que la app/TV (users/{uid}.apodo / avatar / titulo)
  savePerfil(uid, p) { return fb.setDoc(fb.doc(db, 'users', uid), { apodo: p.apodo || '', avatar: p.avatar || '', titulo: p.titulo || '' }, { merge: true }); },

  // Catálogo propio (colección "peliculas": lectura pública, escritura solo administradores)
  async listPeliculas() {
    const s = await fb.getDocs(fb.collection(db, 'peliculas'));
    return s.docs.map(d => ({ id: d.id, ...d.data() }));
  },
  async getPelicula(id) {
    const s = await fb.getDoc(fb.doc(db, 'peliculas', id));
    return s.exists() ? { id: s.id, ...s.data() } : null;
  },
  savePelicula(id, d) { return fb.setDoc(fb.doc(db, 'peliculas', id), d); },
  // Fija un título en el primer lugar del banner del inicio (campo `fijado` = fecha); t = 0 lo quita
  setFijado(id, t) { return fb.updateDoc(fb.doc(db, 'peliculas', id), { fijado: t ? t : fb.deleteField() }); },
  deletePelicula(id) { return fb.deleteDoc(fb.doc(db, 'peliculas', id)); },

  // Reportes de problemas (video, audio, subtítulos): uno por persona y película
  sendReporte(id, d) { return fb.setDoc(fb.doc(db, 'reportes', id), { ...d, t: fb.serverTimestamp() }); },
  async listReportes(email) {
    const col = fb.collection(db, 'reportes');
    const s = await fb.getDocs(email ? fb.query(col, fb.where('por', '==', email)) : col);
    return s.docs.map(d => ({ id: d.id, ...d.data() }));
  },
  // Solicitudes de películas/series: las crea cualquier visita (web o app); solo el administrador las lee.
  // id = uid_clave: pedir dos veces lo mismo no crea dos registros
  sendSolicitud(uid, d) { return fb.setDoc(fb.doc(db, 'solicitudes', uid + '_' + d.k), { ...d, uid, t: fb.serverTimestamp() }); },
  async listSolicitudes() {
    const s = await fb.getDocs(fb.query(fb.collection(db, 'solicitudes'), fb.orderBy('t', 'desc'), fb.limit(500)));
    return s.docs.map(d => ({ id: d.id, ...d.data() }));
  },
  setSolicitudHecha(id, hecha) { return fb.updateDoc(fb.doc(db, 'solicitudes', id), { hecha: !!hecha }); },
  deleteSolicitud(id) { return fb.deleteDoc(fb.doc(db, 'solicitudes', id)); },
  // Registro de errores de reproducción (la app escribe, solo el administrador lee)
  async listErrores() {
    const s = await fb.getDocs(fb.query(fb.collection(db, 'errores'), fb.orderBy('t', 'desc'), fb.limit(300)));
    return s.docs.map(d => ({ id: d.id, ...d.data() }));
  },
  // Ver juntos (salas): ver sala.js
  salaCrear(c, d) { return fb.setDoc(fb.doc(db, 'salas', c), { ...d, creada: fb.serverTimestamp(), t: fb.serverTimestamp() }); },
  async salaLeer(c) { const s = await fb.getDoc(fb.doc(db, 'salas', c)); return s.exists() ? s.data() : null; },
  salaEstado(c, d) { return fb.updateDoc(fb.doc(db, 'salas', c), { ...d, t: fb.serverTimestamp() }); },
  salaOir(c, cb, mal) { return fb.onSnapshot(fb.doc(db, 'salas', c), s => cb(s.exists() ? s.data() : null), mal); },
  salaGente(c, uid, d) { return fb.setDoc(fb.doc(db, 'salas', c, 'gente', uid), { ...d, t: fb.serverTimestamp() }); },
  async salaMiHora(c, uid) { const s = await fb.getDocFromServer(fb.doc(db, 'salas', c, 'gente', uid)); return s.exists() ? s.data().t : null; },
  salaIrse(c, uid) { return fb.deleteDoc(fb.doc(db, 'salas', c, 'gente', uid)); },
  salaOirGente(c, cb) { return fb.onSnapshot(fb.collection(db, 'salas', c, 'gente'), s => cb(s.docs.map(d => ({ id: d.id, ...d.data() }))), () => { }); },
  salaMsg(c, d) { return fb.addDoc(fb.collection(db, 'salas', c, 'msg'), { ...d, t: fb.serverTimestamp() }); },
  salaOirMsg(c, cb) { return fb.onSnapshot(fb.query(fb.collection(db, 'salas', c, 'msg'), fb.orderBy('t', 'desc'), fb.limit(20)), s => cb(s.docChanges().filter(x => x.type === 'added').map(x => ({ id: x.doc.id, ...x.doc.data() })).reverse()), () => { }); },
  // Búsquedas sin resultado (anónimas): van en la misma colección «vistas», con el campo `busca`, para no tocar las reglas
  sendBusqueda(d) { return fb.addDoc(fb.collection(db, 'vistas'), d); },
  // Estadísticas de visualización (la app escribe, solo el administrador lee)
  async listVistas(dias) {
    const desde = Date.now() - (dias || 30) * 86400000;
    const s = await fb.getDocs(fb.query(fb.collection(db, 'vistas'), fb.where('t', '>=', desde), fb.orderBy('t', 'desc'), fb.limit(5000)));
    return s.docs.map(d => ({ id: d.id, ...d.data() }));
  },
  deleteError(id) { return fb.deleteDoc(fb.doc(db, 'errores', id)); },
  deleteReporte(id) { return fb.deleteDoc(fb.doc(db, 'reportes', id)); },

  // Borradores: solo los ve el administrador (y el editor dueño); la película pasa a "peliculas" al publicarse
  async listBorradores(email) {
    const col = fb.collection(db, 'borradores');
    const q = email ? fb.query(col, fb.where('por', '==', email)) : col;
    return (await fb.getDocs(q)).docs.map(d => ({ id: d.id, ...d.data() }));
  },
  async getBorrador(id) {
    const s = await fb.getDoc(fb.doc(db, 'borradores', id));
    return s.exists() ? { id: s.id, ...s.data() } : null;
  },
  saveBorrador(id, d) { return fb.setDoc(fb.doc(db, 'borradores', id), d); },
  deleteBorrador(id) { return fb.deleteDoc(fb.doc(db, 'borradores', id)); },

  // Editores: personas a quienes el administrador da permiso para publicar (colección "editores", id = correo en minúsculas)
  async isEditor(email) {
    const s = await fb.getDoc(fb.doc(db, 'editores', email));
    return s.exists();
  },
  async listEditores() {
    const s = await fb.getDocs(fb.collection(db, 'editores'));
    return s.docs.map(d => ({ id: d.id, ...d.data() }));
  },
  addEditor(email, por) { return fb.setDoc(fb.doc(db, 'editores', email), { email, agregado: Date.now(), por }); },
  removeEditor(email) { return fb.deleteDoc(fb.doc(db, 'editores', email)); }
};

// Cualquier llamada a la nube espera a que Firebase esté listo (las que ya son síncronas se dejan igual)
for (const k of Object.keys(Cloud)) {
  const f = Cloud[k];
  if (typeof f !== 'function' || ['onUser', 'currentUid', 'signIn'].includes(k)) continue;
  Cloud[k] = async (...a) => { await ready; return f.apply(Cloud, a); };
}
