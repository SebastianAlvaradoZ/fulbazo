import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, Timestamp } from 'firebase-admin/firestore';
import { onDocumentUpdated, onDocumentWritten } from 'firebase-functions/v2/firestore';
import { closePendingParticipation } from './match-cancellation.js';

import { processAccountDeletion } from './account-deletion.js';

initializeApp();

const region = process.env.FULBAZO_FUNCTIONS_REGION || 'us-central1';

export const closeCancelledMatchParticipation = onDocumentUpdated(
  { document: 'partidos/{matchId}', region, retry: true },
  async (event) => {
    if (event.data?.before.get('estado') === 'CANCELLED' ||
        event.data?.after.get('estado') !== 'CANCELLED') return;
    await closePendingParticipation(getFirestore(), event.params.matchId);
  },
);

export const processAccountDeletionRequest = onDocumentWritten(
  { document: 'solicitudesBorrado/{uid}', region, retry: true },
  async (event) => {
    const before = event.data?.before;
    const after = event.data?.after;
    const state = after?.get('estado');
    const queued = state === 'PENDING' && before?.get('estado') !== 'PENDING';
    const retry = after?.get('reintentarEn');
    const lastRetry = before?.get('reintentarEn');
    const resumed = state === 'CLEANING' && retry instanceof Timestamp &&
      (!(lastRetry instanceof Timestamp) || !retry.isEqual(lastRetry));
    if (queued || resumed) await processAccountDeletion(getFirestore(), getAuth(), event.params.uid);
  },
);
