// Avisa por push al celular cuando se publica una película o serie nueva (documento nuevo en "peliculas").
// Los celulares con la app 2.65+ están suscritos al tema "novedades".
const { onDocumentCreated } = require('firebase-functions/v2/firestore');
const admin = require('firebase-admin');
admin.initializeApp();

exports.avisarNuevo = onDocumentCreated('peliculas/{id}', async (ev) => {
  const d = ev.data && ev.data.data();
  if (!d) return;
  if (d.publicarEn && Number(d.publicarEn) > Date.now()) return; // programadas: no avisar todavía
  await admin.messaging().send({
    topic: 'novedades',
    data: { id: ev.params.id, titulo: String(d.titulo || d.nombre || 'Nuevo título'), img: String(d.fondo || d.poster || '') },
    android: { priority: 'high' },
  });
});
