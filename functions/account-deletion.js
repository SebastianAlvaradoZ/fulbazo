import { FieldValue, Timestamp } from 'firebase-admin/firestore';
import { closePendingParticipation } from './match-cancellation.js';

export const POLICY = 'solo-sin-historial-v1';
const PAGE = 100;
const linkQueries = [
  ['apodos', 'uid'], ['amistades', 'miembros', 'array-contains'],
  ['solicitudesAmistad', 'deId'], ['solicitudesAmistad', 'paraId'],
  ['grupos', 'duenoId'],
  ['solicitudes', 'usuarioId'], ['solicitudes', 'anfitrionId'],
  ['invitaciones', 'deId'], ['invitaciones', 'paraId'],
];
const isGameLink = ([name]) => name === 'solicitudes' || name === 'invitaciones';
const historicalQueries = [
  ['comentarios', 'autorId'], ['comentarios', 'jugadorId'],
  ['calificaciones', 'evaluadorId'], ['calificaciones', 'evaluadoId'],
  ['reportes', 'reportadoPor'],
];

const byUser = (db, uid, [collection, field, op = '==']) => db.collection(collection).where(field, op, uid);
const gamesFor = (db, uid) => [
  byUser(db, uid, ['partidos', 'anfitrionId']),
  byUser(db, uid, ['partidos', 'jugadores', 'array-contains']),
];
const future = (match, cutoff) =>
  ['OPEN', 'FULL', 'CANCELLED'].includes(match.get('estado')) &&
  match.get('fechaHora') instanceof Timestamp && match.get('fechaHora').toMillis() > cutoff.toMillis();

async function* pages(query) {
  let next = query.limit(PAGE);
  while (true) {
    const page = await next.get();
    yield page.docs;
    if (page.size < PAGE) return;
    next = query.startAfter(page.docs.at(-1)).limit(PAGE);
  }
}

async function hasHistory(db, uid, cutoff) {
  const collections = await db.doc(`usuarios/${uid}`).listCollections();
  if (collections.some((collection) => collection.id !== 'privado')) return true;
  const history = await Promise.all(historicalQueries.map((spec) => byUser(db, uid, spec).limit(1).get()));
  if (history.some((query) => !query.empty) || (await db.doc(`resumenesIA/${uid}`).get()).exists) return true;
  for (const query of gamesFor(db, uid)) {
    for await (const page of pages(query)) {
      if (page.some((game) => !future(game, cutoff))) return true;
    }
  }
  for (const spec of linkQueries.filter(isGameLink)) {
    for await (const page of pages(byUser(db, uid, spec))) {
      const ids = [...new Set(page.map((doc) => doc.get('partidoId')).filter(
        (id) => typeof id === 'string' && id && !id.includes('/'),
      ))];
      if (page.some((doc) => !ids.includes(doc.get('partidoId')))) return true;
      if (ids.length && (await db.getAll(...ids.map((id) => db.doc(`partidos/${id}`))))
        .some((game) => !future(game, cutoff))) return true;
    }
  }
  return false;
}

async function removeMatches(db, uid) {
  for (const query of gamesFor(db, uid)) {
    for await (const page of pages(query)) {
      for (const record of page) {
        const cancel = await db.runTransaction(async (tx) => {
          const match = await tx.get(record.ref);
          if (!match.exists) return false;
          // Si el partido ya empezó antes de esta escritura, se requiere revisión.
          if (!future(match, Timestamp.now())) throw new Error('account-deletion-match-needs-review');
          const players = match.get('jugadores').filter((player) => player !== uid);
          if (match.get('anfitrionId') === uid) {
            tx.update(match.ref, { anfitrionId: 'jugador-eliminado', jugadores: players, estado: 'CANCELLED' });
            return true;
          }
          if (players.length !== match.get('jugadores').length) {
            tx.update(match.ref, { jugadores: players, estado: match.get('estado') === 'FULL' ? 'OPEN' : match.get('estado') });
          }
          return false;
        });
        if (cancel) await closePendingParticipation(db, record.id);
      }
    }
  }
}

async function removeRelations(db, uid) {
  for (const spec of linkQueries) {
    const query = byUser(db, uid, spec).limit(PAGE);
    while (true) {
      const removed = await db.runTransaction(async (tx) => {
        const snapshot = await tx.get(query);
        if (isGameLink(spec) && !snapshot.empty) {
          const games = [...new Set(snapshot.docs.map((doc) => doc.get('partidoId')))];
          const matches = await tx.getAll(...games.map((id) => db.doc(`partidos/${id}`)));
          const now = Timestamp.now();
          if (matches.some((game) => !future(game, now))) throw new Error('account-deletion-link-needs-review');
        }
        for (const doc of snapshot.docs) tx.delete(doc.ref);
        return snapshot.size;
      });
      if (removed < PAGE) break;
    }
  }
  for await (const page of pages(byUser(db, uid, ['grupos', 'miembros', 'array-contains']))) {
    const batch = db.batch();
    for (const group of page) batch.update(group.ref, { miembros: FieldValue.arrayRemove(uid) });
    await batch.commit();
  }
}

async function ignoreMissingUser(action) {
  try {
    await action();
  } catch (error) {
    if (error.code !== 'auth/user-not-found') throw error;
  }
}

export async function processAccountDeletion(db, auth, uid) {
  const jobs = db.collection('solicitudesBorrado');
  const job = jobs.doc(uid);
  const config = db.doc('configuracion/eliminarCuenta');
  const cutoff = await db.runTransaction(async (tx) => {
    const current = await tx.get(job);
    if (current.get('estado') === 'CLEANING') return current.get('corte');
    if (current.get('estado') !== 'PENDING') return null;
    const flags = await tx.get(config);
    if (flags.get('habilitado') !== true || flags.get('politica') !== POLICY) {
      tx.update(job, { estado: 'BLOCKED_POLICY' });
      return null;
    }
    const stableCutoff = current.get('creadaEn');
    if (!(stableCutoff instanceof Timestamp)) throw new Error('account-deletion-invalid-request');
    return stableCutoff;
  });
  if (!cutoff) return;

  const state = (await job.get()).get('estado');
  if (state !== 'PENDING' && state !== 'CLEANING') return;
  if (state === 'PENDING') {
    const blocked = await hasHistory(db, uid, Timestamp.now());
    const proceed = await db.runTransaction(async (tx) => {
      const current = await tx.get(job);
      if (current.get('estado') !== 'PENDING') return current.get('estado') === 'CLEANING';
      if (blocked) {
        tx.update(job, { estado: 'BLOCKED_HISTORY', actualizadoEn: FieldValue.serverTimestamp() });
        return false;
      }
      tx.update(job, { estado: 'CLEANING', corte: cutoff, actualizadoEn: FieldValue.serverTimestamp() });
      return true;
    });
    if (!proceed) return;
  }

  await ignoreMissingUser(() => auth.updateUser(uid, { disabled: true }));
  await ignoreMissingUser(() => auth.revokeRefreshTokens(uid));
  await removeMatches(db, uid);
  await removeRelations(db, uid);
  const profile = db.doc(`usuarios/${uid}`);
  await db.recursiveDelete(profile.collection('privado'));
  await profile.delete();
  await db.doc(`estadisticas/${uid}`).delete();
  await ignoreMissingUser(() => auth.deleteUser(uid));
  await db.runTransaction(async (tx) => {
    if ((await tx.get(job)).get('estado') === 'CLEANING') {
      tx.update(job, { estado: 'DONE', completadaEn: FieldValue.serverTimestamp() });
    }
  });
}
