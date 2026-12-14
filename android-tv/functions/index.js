// Avisa por push al celular cuando se publica una película o serie nueva (documento nuevo en "peliculas").
// Los celulares con la app 2.65+ están suscritos al tema "novedades".
const { onDocumentCreated } = require('firebase-functions/v2/firestore');
const admin = require('firebase-admin');
admin.initializeApp();

exports.avisarNuevo = onDocumentCreated({ document: 'peliculas/{id}', timeoutSeconds: 180 }, async (ev) => {
  const d = ev.data && ev.data.data();
  if (!d) return;
  if (d.publicarEn && Number(d.publicarEn) > Date.now()) return; // programadas: no avisar todavía
  // 2.69: espera ~100 s para que el catálogo del sitio ya incluya el título cuando llegue el aviso (antes llegaba antes y no se veía)
  await new Promise((r) => setTimeout(r, 100000));
  await admin.messaging().send({
    topic: 'novedades',
    data: { id: ev.params.id, titulo: String(d.titulo || d.nombre || 'Nuevo título'), img: String(d.fondo || d.poster || '') },
    android: { priority: 'high' },
  });
});
