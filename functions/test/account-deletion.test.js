import assert from 'node:assert/strict';
import { after, test } from 'node:test';
import { setTimeout as wait } from 'node:timers/promises';
import { deleteApp, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, Timestamp } from 'firebase-admin/firestore';
import { POLICY, processAccountDeletion } from '../account-deletion.js';

const projectId = 'demo-fulbazo';
assert.ok(process.env.FIRESTORE_EMULATOR_HOST && process.env.FIREBASE_AUTH_EMULATOR_HOST);
const app = initializeApp({ projectId }, 'account-deletion-tests');
const db = getFirestore(app);
const auth = getAuth(app);
const credentials = (uid) => ({ email: `${uid}@example.invalid`, password: 'solo-emulador-123' });
const config = db.doc('configuracion/eliminarCuenta');
const job = (uid) => db.doc(`solicitudesBorrado/${uid}`);

after(async () => { await deleteApp(app); });

async function disposable(uid) {
  await auth.createUser({ uid, ...credentials(uid) });
  const profile = db.doc(`usuarios/${uid}`);
  await profile.set({ apodo: uid });
  await profile.collection('privado').doc('datos').set({ correo: credentials(uid).email });
  return profile;
}

async function signIn(uid) {
  const response = await fetch(`http://${process.env.FIREBASE_AUTH_EMULATOR_HOST}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=demo-key`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...credentials(uid), returnSecureToken: true }),
  });
  return response;
}

async function requestWithToken(uid, token) {
  const database = `projects/${projectId}/databases/(default)`;
  return fetch(`http://${process.env.FIRESTORE_EMULATOR_HOST}/v1/${database}/documents:commit`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ writes: [{
      update: {
        name: `${database}/documents/solicitudesBorrado/${uid}`,
        fields: { estado: { stringValue: 'PENDING' } },
      },
      updateTransforms: [{ fieldPath: 'creadaEn', setToServerValue: 'REQUEST_TIME' }],
    }] }),
  });
}

async function waitFor(ref, status) {
  const deadline = Date.now() + 60_000;
  while (Date.now() < deadline) {
    if ((await ref.get()).get('estado') === status) return;
    await wait(400);
  }
  assert.equal((await ref.get()).get('estado'), status);
}

test('dos cuentas: solo el titular puede solicitar borrado y la otra cuenta se conserva', async () => {
  const deleting = 'borrado-propio';
  const other = 'borrado-control';
  const [profile, otherProfile] = await Promise.all([disposable(deleting), disposable(other)]);
  const future = Timestamp.fromMillis(Date.now() + 86_400_000);
  const hosted = db.doc('partidos/borrado-host');
  const joined = db.doc('partidos/borrado-player');
  const friend = db.doc('amistades/borrado-amistad');
  const group = db.doc('grupos/borrado-grupo-ajeno');
  const ownGroup = db.doc('grupos/borrado-grupo-propio');
  const invitation = db.doc('invitaciones/borrado-host-control');
  const outgoing = db.doc('solicitudes/borrado-player-pending');
  const nickname = db.doc('apodos/borrado-propio');
  const selfStats = db.doc(`estadisticas/${deleting}`);
  const batch = db.batch();
  batch.set(hosted, { anfitrionId: deleting, jugadores: [deleting, other], fechaHora: future, estado: 'FULL', cupos: 2 });
  batch.set(joined, { anfitrionId: other, jugadores: [other, deleting], fechaHora: future, estado: 'FULL', cupos: 2 });
  batch.set(friend, { miembros: [deleting, other] });
  batch.set(group, { duenoId: other, miembros: [deleting, other] });
  batch.set(ownGroup, { duenoId: deleting, miembros: [other] });
  batch.set(invitation, { partidoId: hosted.id, deId: other, paraId: 'tercero', estado: 'PENDING' });
  batch.set(outgoing, { partidoId: joined.id, anfitrionId: other, usuarioId: deleting, estado: 'PENDING' });
  batch.set(nickname, { uid: deleting });
  batch.set(selfStats, { habilidadesCampo: {} });
  batch.set(config, { habilitado: true, politica: POLICY });
  await batch.commit();

  const otherToken = (await (await signIn(other)).json()).idToken;
  assert.equal((await requestWithToken(deleting, otherToken)).status, 403);
  const ownToken = (await (await signIn(deleting)).json()).idToken;
  const requested = await requestWithToken(deleting, ownToken);
  assert.equal(requested.status, 200, await requested.text());
  await waitFor(job(deleting), 'DONE');

  assert.equal((await signIn(deleting)).status, 400);
  await assert.rejects(auth.getUser(deleting), { code: 'auth/user-not-found' });
  assert.equal((await signIn(other)).status, 200);
  assert.ok((await otherProfile.get()).exists);
  const removed = [profile, profile.collection('privado').doc('datos'), friend, ownGroup, outgoing, nickname, selfStats];
  for (const record of removed) assert.equal((await record.get()).exists, false);
  assert.deepEqual((await group.get()).get('miembros'), [other]);
  assert.equal((await hosted.get()).get('estado'), 'CANCELLED');
  assert.equal((await hosted.get()).get('anfitrionId'), 'jugador-eliminado');
  assert.equal((await invitation.get()).get('estado'), 'CANCELLED');
  assert.deepEqual((await joined.get()).get('jugadores'), [other]);
  assert.equal((await joined.get()).get('estado'), 'OPEN');

  await processAccountDeletion(db, auth, deleting);
  assert.equal((await job(deleting).get()).get('estado'), 'DONE');
});

test('la política y el historial bloquean el proceso sin bloquear la cuenta ni borrar datos', async () => {
  const uid = 'borrado-historial';
  const profile = await disposable(uid);
  const comment = db.doc('comentarios/borrado-historico');
  await comment.set({ autorId: uid, jugadorId: 'borrado-control', texto: 'Historial sintético' });
  // Solo se admiten solicitudes de clientes con una política autorizada.
  await config.set({ habilitado: true });
  const token = (await (await signIn(uid)).json()).idToken;
  assert.equal((await requestWithToken(uid, token)).status, 403);
  await config.set({ habilitado: true, politica: POLICY });
  const response = await requestWithToken(uid, token);
  assert.equal(response.status, 200, await response.text());
  await waitFor(job(uid), 'BLOCKED_HISTORY');
  assert.equal((await signIn(uid)).status, 200);
  assert.ok((await profile.get()).exists);
  assert.ok((await comment.get()).exists);
});

test('una interrupción antes de borrar Auth se puede reintentar', async () => {
  const uid = 'borrado-reintento';
  const profile = await disposable(uid);
  const cutoff = Timestamp.now();
  // Retoma una tarea admitida previamente, sin disparar en paralelo el trigger.
  await job(uid).set({ estado: 'CLEANING', corte: cutoff, creadaEn: cutoff });
  await assert.rejects(processAccountDeletion(db, {
    updateUser: (...args) => auth.updateUser(...args),
    revokeRefreshTokens: (...args) => auth.revokeRefreshTokens(...args),
    deleteUser: async () => { throw new Error('fallo sintético'); },
  }, uid), /fallo sintético/);
  assert.equal((await auth.getUser(uid)).disabled, true);
  assert.equal((await profile.get()).exists, false);
  assert.equal((await job(uid).get()).get('estado'), 'CLEANING');

  await job(uid).update({ reintentarEn: Timestamp.now() });
  await waitFor(job(uid), 'DONE');
  await assert.rejects(auth.getUser(uid), { code: 'auth/user-not-found' });
  assert.equal((await job(uid).get()).get('estado'), 'DONE');
});

test('un partido histórico basta para impedir cambios de perfil y de historial', async () => {
  const uid = 'borrado-partido-pasado';
  const profile = await disposable(uid);
  const past = db.doc('partidos/borrado-partido-pasado');
  await past.set({
    anfitrionId: uid, jugadores: [uid, 'borrado-control'],
    fechaHora: Timestamp.fromMillis(Date.now() - 86_400_000), estado: 'FINISHED', cupos: 2,
  });
  const token = (await (await signIn(uid)).json()).idToken;
  const response = await requestWithToken(uid, token);
  assert.equal(response.status, 200, await response.text());
  await waitFor(job(uid), 'BLOCKED_HISTORY');
  assert.equal((await signIn(uid)).status, 200);
  assert.ok((await profile.get()).exists);
  assert.deepEqual((await past.get()).get('jugadores'), [uid, 'borrado-control']);
});

test('Auth de prueba emite un enlace de recuperación y permite cambiar la contraseña', async () => {
  const uid = 'recuperacion-auth';
  await disposable(uid);
  const base = `http://${process.env.FIREBASE_AUTH_EMULATOR_HOST}`;
  const post = (action, body) => fetch(
    `${base}/identitytoolkit.googleapis.com/v1/accounts:${action}?key=demo-key`,
    { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) },
  );
  const email = credentials(uid).email;
  const sent = await post('sendOobCode', { requestType: 'PASSWORD_RESET', email });
  assert.equal(sent.status, 200, await sent.text());
  const codes = await (await fetch(`${base}/emulator/v1/projects/${projectId}/oobCodes`)).json();
  const reset = codes.oobCodes.find((entry) => entry.email === email && entry.requestType === 'PASSWORD_RESET');
  assert.ok(reset?.oobCode);
  const newPassword = 'nueva-clave-solo-emulador-123';
  const change = await post('resetPassword', { oobCode: reset.oobCode, newPassword });
  assert.equal(change.status, 200, await change.text());
  assert.equal((await signIn(uid)).status, 400);
  const recovered = await post('signInWithPassword', { email, password: newPassword, returnSecureToken: true });
  assert.equal(recovered.status, 200);
});
