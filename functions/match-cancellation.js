import { FieldValue } from 'firebase-admin/firestore';

const PAGE_SIZE = 200;

export async function closePendingParticipation(db, matchId) {
  const match = db.collection('partidos').doc(matchId);
  for (const collection of ['solicitudes', 'invitaciones']) {
    const pending = db.collection(collection)
      .where('partidoId', '==', matchId)
      .where('estado', '==', 'PENDING')
      .limit(PAGE_SIZE);
    while (await db.runTransaction(async (transaction) => {
      if ((await transaction.get(match)).get('estado') !== 'CANCELLED') return false;
      const page = await transaction.get(pending);
      for (const document of page.docs) {
        transaction.update(document.ref, {
          estado: 'CANCELLED',
          cerradoEn: FieldValue.serverTimestamp(),
        });
      }
      return page.size === PAGE_SIZE;
    })) {
      // Las filas cerradas salen de la consulta. Un reintento continúa con las que quedan.
    }
  }
}
