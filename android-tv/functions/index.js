// Avisa por push al celular cuando se publica una película o serie nueva (documento nuevo en "peliculas").
// Los celulares con la app 2.65+ están suscritos al tema "novedades".
const { onDocumentCreated } = require('firebase-functions/v2/firestore');
const admin = require('firebase-admin');
admin.initializeApp();

const SITIO = 'https://pelipe.online';

// 2.88: espera a que el título YA esté en el catalogo.json del sitio (lo que ve el inicio de la web y de la app), no un tiempo fijo.
// Revisa cada 15 s (hasta ~8 min). Si no aparece, no avisa: la revisión periódica de la app lo avisará cuando ya esté visible.
async function esperarEnCatalogo(id) {
  const fin = Date.now() + 8 * 60 * 1000;
  while (Date.now() < fin) {
    try {
      const r = await fetch(SITIO + '/catalogo.json?t=' + Date.now(), { headers: { 'Cache-Control': 'no-cache' } });
      if (r.ok) {
        const txt = await r.text();
        if (txt.includes('"' + id + '"')) return true;
      }
    } catch (e) { /* sin red un momento: se reintenta */ }
    await new Promise((res) => setTimeout(res, 15000));
  }
  return false;
}

exports.avisarNuevo = onDocumentCreated({ document: 'peliculas/{id}', timeoutSeconds: 540 }, async (ev) => {
  const d = ev.data && ev.data.data();
  if (!d) return;
  if (d.publicarEn && Number(d.publicarEn) > Date.now()) return; // programadas: no avisar todavía
  if (!(await esperarEnCatalogo(ev.params.id))) return;
  // margen para que el CDN del sitio ya sirva el archivo nuevo a todos
  await new Promise((r) => setTimeout(r, 20000));
  await admin.messaging().send({
    topic: 'novedades',
    data: { id: ev.params.id, titulo: String(d.titulo || d.nombre || 'Nuevo título'), img: String(d.fondo || d.poster || '') },
    android: { priority: 'high' },
  });
});
