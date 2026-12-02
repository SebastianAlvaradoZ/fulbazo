import { initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { onDocumentUpdated } from 'firebase-functions/v2/firestore';
import { closePendingParticipation } from './match-cancellation.js';

initializeApp();

export const closeCancelledMatchParticipation = onDocumentUpdated(
  { document: 'partidos/{matchId}', retry: true },
  async (event) => {
    if (event.data?.before.get('estado') === 'CANCELLED' ||
        event.data?.after.get('estado') !== 'CANCELLED') return;
    await closePendingParticipation(getFirestore(), event.params.matchId);
  },
);
