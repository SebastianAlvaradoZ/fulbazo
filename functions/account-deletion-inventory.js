// Inventario de solo lectura para preparar un futuro procesador de eliminación.
// Devuelve recuentos de relaciones, sin nombres, texto ni identificadores de documentos.
export async function inventoryAccountDeletion(db, uid) {
  if (typeof uid !== 'string' || !uid || uid.includes('/')) throw new TypeError('UID inválido');

  const direct = {
    perfil: `usuarios/${uid}`,
    datosPrivados: `usuarios/${uid}/privado/datos`,
    autoevaluacion: `estadisticas/${uid}`,
    resumenPropio: `resumenesIA/${uid}`,
  };
  const relations = {
    apodos: ['apodos', 'uid', '=='],
    amistades: ['amistades', 'miembros', 'array-contains'],
    solicitudesAmistadEntrantes: ['solicitudesAmistad', 'paraId', '=='],
    solicitudesAmistadSalientes: ['solicitudesAmistad', 'deId', '=='],
    gruposPropios: ['grupos', 'duenoId', '=='],
    gruposConParticipacion: ['grupos', 'miembros', 'array-contains'],
    partidosOrganizados: ['partidos', 'anfitrionId', '=='],
    partidosConParticipacion: ['partidos', 'jugadores', 'array-contains'],
    solicitudesPropias: ['solicitudes', 'usuarioId', '=='],
    solicitudesRecibidas: ['solicitudes', 'anfitrionId', '=='],
    invitacionesEntrantes: ['invitaciones', 'paraId', '=='],
    invitacionesSalientes: ['invitaciones', 'deId', '=='],
    comentariosEscritos: ['comentarios', 'autorId', '=='],
    comentariosRecibidos: ['comentarios', 'jugadorId', '=='],
    valoracionesEmitidas: ['calificaciones', 'evaluadorId', '=='],
    valoracionesRecibidas: ['calificaciones', 'evaluadoId', '=='],
    reportesEmitidos: ['reportes', 'reportadoPor', '=='],
  };
  const counts = await Promise.all([
    ...Object.entries(direct).map(async ([key, path]) => [key, Number((await db.doc(path).get()).exists)]),
    ...Object.entries(relations).map(async ([key, [path, field, op]]) => {
      const snapshot = await db.collection(path).where(field, op, uid).count().get();
      return [key, snapshot.data().count];
    }),
  ]);
  return Object.fromEntries(counts);
}
