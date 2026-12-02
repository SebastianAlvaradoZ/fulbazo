import assert from 'node:assert/strict';
import { after, test } from 'node:test';
import { setTimeout as wait } from 'node:timers/promises';
import { deleteApp, initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { inventoryAccountDeletion } from '../account-deletion-inventory.js';
import { closePendingParticipation } from '../match-cancellation.js';

assert.ok(process.env.FIRESTORE_EMULATOR_HOST, 'Las pruebas requieren Firestore Emulator');
const app = initializeApp({ projectId: 'demo-fulbazo' });
const db = getFirestore(app);
after(async () => { await deleteApp(app); });

test('el disparador cierra varias páginas y conserva los registros ya contestados', async () => {
  const match = db.doc('partidos/cancelacion-integracion');
  await match.set({ estado: 'OPEN' });

  const batch = db.batch();
  const pending = Array.from({ length: 201 }, (_, index) => db.doc(`solicitudes/cierre-${index}`));
  const invitation = db.doc('invitaciones/cierre-pendiente');
  for (const ref of [...pending, invitation]) {
    batch.set(ref, { partidoId: match.id, estado: 'PENDING' });
  }
  const accepted = db.doc('invitaciones/cierre-aceptada');
  batch.set(accepted, { partidoId: match.id, estado: 'ACCEPTED' });
  await batch.commit();

  await match.update({ estado: 'CANCELLED' });
  const deadline = Date.now() + 60_000;
  let remaining;
  do {
    remaining = await Promise.all(['solicitudes', 'invitaciones'].map(async (collection) => {
      const result = await db.collection(collection).where('partidoId', '==', match.id)
        .where('estado', '==', 'PENDING').count().get();
      return result.data().count;
    }));
    if (remaining.every((count) => count === 0)) break;
    await wait(500);
  } while (Date.now() < deadline);

  assert.deepEqual(remaining, [0, 0]);
  const closed = await invitation.get();
  assert.equal(closed.get('estado'), 'CANCELLED');
  assert.ok(closed.get('cerradoEn'));
  assert.equal((await accepted.get()).get('estado'), 'ACCEPTED');
  await closePendingParticipation(db, match.id);
  assert.ok(closed.get('cerradoEn').isEqual((await invitation.get()).get('cerradoEn')));
});

test('el inventario de borrado cuenta relaciones sin cambiar los datos', async () => {
  const uid = 'inventario-cuenta';
  const profile = db.doc(`usuarios/${uid}`);
  const privateData = profile.collection('privado').doc('datos');
  const comment = db.doc('comentarios/inventario-comentario');
  await Promise.all([
    profile.set({ apodo: 'Solo para pruebas' }),
    privateData.set({ correo: 'test@example.invalid' }),
    comment.set({ autorId: uid, jugadorId: 'otra-cuenta', texto: 'Comentario de prueba' }),
    db.doc('grupos/inventario-grupo').set({ duenoId: 'otra-cuenta', miembros: [uid] }),
  ]);

  const counts = await inventoryAccountDeletion(db, uid);
  assert.equal(counts.perfil, 1);
  assert.equal(counts.datosPrivados, 1);
  assert.equal(counts.comentariosEscritos, 1);
  assert.equal(counts.gruposConParticipacion, 1);
  assert.equal(counts.comentariosRecibidos, 0);
  assert.equal((await privateData.get()).get('correo'), 'test@example.invalid');
  assert.ok((await comment.get()).exists);
});
