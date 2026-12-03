import { after, before, beforeEach, test } from 'node:test';
import {
  assertFails, assertSucceeds, initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Timestamp, addDoc, collection, deleteDoc, doc, getDoc, getDocs, query, serverTimestamp, setDoc, updateDoc, where, writeBatch,
} from 'firebase/firestore';

let environment;
const projectId = 'demo-fulbazo';
const time = (minutes) => Timestamp.fromMillis(Date.now() + minutes * 60_000);
const signedIn = (uid, authTime = Math.floor(Date.now() / 1000)) =>
  environment.authenticatedContext(uid, { auth_time: authTime }).firestore();

before(async () => {
  environment = await initializeTestEnvironment({ projectId });
});
beforeEach(async () => {
  await environment.clearFirestore();
  await environment.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const batch = writeBatch(db);
    batch.set(doc(db, 'partidos/m1'), {
      anfitrionId: 'host', jugadores: ['host'], cupos: 2, estado: 'OPEN', fechaHora: time(60),
    });
    batch.set(doc(db, 'invitaciones/m1_ana'), {
      deId: 'host', paraId: 'ana', partidoId: 'm1', estado: 'PENDING',
    });
    batch.set(doc(db, 'invitaciones/m1_luis'), {
      deId: 'host', paraId: 'luis', partidoId: 'm1', estado: 'DECLINED',
    });
    batch.set(doc(db, 'solicitudes/m1_ana'), {
      anfitrionId: 'host', usuarioId: 'ana', partidoId: 'm1', estado: 'PENDING',
    });
    batch.set(doc(db, 'usuarios/ana/privado/datos'), { email: 'ana@example.invalid' });
    batch.set(doc(db, 'partidos/m2'), {
      anfitrionId: 'host', jugadores: ['host', 'ana'], cupos: 2, estado: 'FULL', fechaHora: time(-30),
    });
    batch.set(doc(db, 'partidos/m3'), {
      anfitrionId: 'host', jugadores: ['host', 'ana'], cupos: 2, estado: 'FULL', fechaHora: time(-95),
    });
    await batch.commit();
  });
});
after(async () => { await environment?.cleanup(); });

test('una invitación pendiente se acepta junto con el último cupo', async () => {
  const db = signedIn('ana');
  const match = doc(db, 'partidos/m1');
  const invitation = doc(db, 'invitaciones/m1_ana');
  await assertFails(updateDoc(invitation, { estado: 'ACCEPTED' }));
  await assertFails(updateDoc(match, { jugadores: ['host', 'ana'], estado: 'FULL' }));
  const batch = writeBatch(db);
  batch.update(match, { jugadores: ['host', 'ana'], estado: 'FULL' });
  batch.update(invitation, { estado: 'ACCEPTED' });
  await assertSucceeds(batch.commit());
});

test('una invitación rechazada queda cerrada', async () => {
  const db = signedIn('luis');
  const batch = writeBatch(db);
  batch.update(doc(db, 'partidos/m1'), { jugadores: ['host', 'luis'], estado: 'FULL' });
  batch.update(doc(db, 'invitaciones/m1_luis'), { estado: 'ACCEPTED' });
  await assertFails(batch.commit());
});

test('el anfitrión acepta una solicitud con una sola operación', async () => {
  const db = signedIn('host');
  const batch = writeBatch(db);
  batch.update(doc(db, 'partidos/m1'), { jugadores: ['host', 'ana'], estado: 'FULL' });
  batch.update(doc(db, 'solicitudes/m1_ana'), { estado: 'ACCEPTED' });
  await assertSucceeds(batch.commit());
});

test('solo el anfitrión cancela y los pendientes ya no ocupan cupos', async () => {
  const db = signedIn('ana');
  await assertFails(updateDoc(doc(db, 'partidos/m1'), { estado: 'CANCELLED' }));
  await assertSucceeds(updateDoc(doc(signedIn('host'), 'partidos/m1'), { estado: 'CANCELLED' }));
  const batch = writeBatch(db);
  batch.update(doc(db, 'partidos/m1'), { jugadores: ['host', 'ana'], estado: 'FULL' });
  batch.update(doc(db, 'invitaciones/m1_ana'), { estado: 'ACCEPTED' });
  await assertFails(batch.commit());
});

test('las puntuaciones requieren partido terminado y valores válidos', async () => {
  const db = signedIn('host');
  const fields = {
    SPEED: 3, TECHNIQUE: 3, PASSING: 3, SHOOTING: 3, DEFENDING: 3, STAMINA: 3, TEAMWORK: 3,
  };
  const rate = (match, skills) => setDoc(doc(db, `calificaciones/${match}_host_ana`), {
    partidoId: match, evaluadorId: 'host', evaluadoId: 'ana', rol: 'FIELD',
    habilidadesCampo: skills, habilidadesArquero: {},
  });
  await assertFails(rate('m2', fields));
  await assertFails(rate('m3', { ...fields, SPEED: 6 }));
  await assertSucceeds(rate('m3', fields));
});

test('los datos privados solo son legibles por su titular', async () => {
  await assertFails(getDoc(doc(signedIn('host'), 'usuarios/ana/privado/datos')));
  await assertSucceeds(getDoc(doc(signedIn('ana'), 'usuarios/ana/privado/datos')));
});

test('el borrado exige servicio habilitado, UID propio y sesión reciente', async () => {
  const request = (db, uid) => setDoc(doc(db, `solicitudesBorrado/${uid}`), {
    estado: 'PENDING', creadaEn: serverTimestamp(),
  });
  await assertFails(request(signedIn('ana'), 'ana'));
  await environment.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), 'configuracion/eliminarCuenta'), { habilitado: true, politica: 'solo-sin-historial-v1' });
  });
  await assertFails(request(signedIn('host'), 'ana'));
  await assertFails(request(signedIn('ana', Math.floor(Date.now() / 1000) - 600), 'ana'));
  await assertSucceeds(request(signedIn('ana'), 'ana'));
  await assertFails(request(signedIn('ana'), 'ana'));
  await assertSucceeds(getDoc(doc(signedIn('ana'), 'solicitudesBorrado/ana')));
  await assertFails(getDoc(doc(signedIn('ana'), 'usuarios/ana/privado/datos')));
  await assertFails(setDoc(doc(signedIn('host'), 'solicitudesAmistad/host_ana'), {
    deId: 'host', paraId: 'ana', estado: 'PENDING',
  }));
});

test('dos aceptaciones simultáneas no pueden ocupar el último cupo', async () => {
  await environment.withSecurityRulesDisabled(async (context) => {
    await updateDoc(doc(context.firestore(), 'invitaciones/m1_luis'), { estado: 'PENDING' });
  });
  const accept = (uid) => {
    const db = signedIn(uid);
    const batch = writeBatch(db);
    batch.update(doc(db, 'partidos/m1'), { jugadores: ['host', uid], estado: 'FULL' });
    batch.update(doc(db, `invitaciones/m1_${uid}`), { estado: 'ACCEPTED' });
    return batch.commit();
  };
  const results = await Promise.allSettled([accept('ana'), accept('luis')]);
  if (results.filter((result) => result.status === 'fulfilled').length !== 1) {
    throw new Error('Solo una aceptación debe confirmarse');
  }
  const db = signedIn('host');
  const match = await getDoc(doc(db, 'partidos/m1'));
  const invitations = await Promise.all(['ana', 'luis'].map((uid) => getDoc(doc(db, `invitaciones/m1_${uid}`))));
  if (match.data().jugadores.length !== 2 || invitations.filter((item) => item.data().estado === 'ACCEPTED').length !== 1) {
    throw new Error('La participación y la invitación deben conservar el mismo estado');
  }
});

test('el propietario no puede añadir correo al perfil público', async () => {
  const db = signedIn('ana');
  const profile = doc(db, 'usuarios/ana');
  const publicFields = { apodo: 'Ana', apodoMinusculas: 'ana', nombre: 'Ana' };
  await assertFails(setDoc(profile, { ...publicFields, correo: 'ana@example.invalid' }));
  await assertSucceeds(setDoc(profile, publicFields));
  await assertSucceeds(setDoc(doc(db, 'usuarios/ana/privado/datos'), { correo: 'ana@example.invalid' }));
});

test('el perfil puede listar las invitaciones enviadas por la propia cuenta', async () => {
  const db = signedIn('host');
  const invitations = collection(db, 'invitaciones');
  await assertSucceeds(getDocs(query(invitations, where('deId', '==', 'host'))));
  await assertFails(getDocs(query(invitations, where('paraId', '==', 'ana'))));
});

test('solo el anfitrión puede reprogramar un partido futuro sin alterar sus cupos', async () => {
  const host = doc(signedIn('host'), 'partidos/m1');
  const guest = doc(signedIn('ana'), 'partidos/m1');
  await assertFails(updateDoc(guest, { fechaHora: time(90) }));
  await assertFails(updateDoc(host, { fechaHora: time(-5) }));
  await assertFails(updateDoc(host, { fechaHora: time(90), cupos: 8 }));
  await assertSucceeds(updateDoc(host, { fechaHora: time(90) }));
  await assertSucceeds(updateDoc(host, { estado: 'CANCELLED' }));
  await assertFails(updateDoc(host, { fechaHora: time(120) }));
});

test('un grupo numeroso puede recibir invitaciones sin agotar las lecturas de reglas', async () => {
  const db = signedIn('host');
  const recipients = Array.from({ length: 24 }, (_, i) => `grupo-${i}`);
  for (let i = 0; i < recipients.length; i += 5) {
    const batch = writeBatch(db);
    for (const recipient of recipients.slice(i, i + 5)) {
      batch.set(doc(db, `invitaciones/m1_${recipient}`), {
        partidoId: 'm1', deId: 'host', paraId: recipient, estado: 'PENDING',
      });
    }
    await assertSucceeds(batch.commit());
  }
  const sent = await assertSucceeds(getDocs(query(collection(db, 'invitaciones'), where('deId', '==', 'host'))));
  if (sent.size !== 26) throw new Error('Faltan invitaciones del grupo');
});

// ------------------------------------------------ Eliminar cuenta desde la app

const deletedProfile = {
  nombre: 'Jugador eliminado', apellido: '', apodo: 'Jugador eliminado',
  apodoMinusculas: 'jugador eliminado', distrito: '', foto: null, eliminado: true,
};

test('el dueño deja su perfil como "Jugador eliminado"', async () => {
  await assertSucceeds(setDoc(doc(signedIn('ana'), 'usuarios/ana'), deletedProfile));
});

test('nadie más puede marcar un perfil como eliminado', async () => {
  await assertFails(setDoc(doc(signedIn('luis'), 'usuarios/ana'), deletedProfile));
});

test('"eliminado" solo puede ser true', async () => {
  await assertFails(setDoc(doc(signedIn('ana'), 'usuarios/ana'), { ...deletedProfile, eliminado: false }));
});

test('quien envía o recibe una invitación la puede borrar', async () => {
  await assertSucceeds(deleteDoc(doc(signedIn('ana'), 'invitaciones/m1_ana')));
  await assertSucceeds(deleteDoc(doc(signedIn('host'), 'invitaciones/m1_luis')));
});

test('otro jugador no puede borrar una invitación ajena', async () => {
  await assertFails(deleteDoc(doc(signedIn('luis'), 'invitaciones/m1_ana')));
});

test('el anfitrión que elimina su cuenta cancela su partido futuro', async () => {
  await assertSucceeds(updateDoc(doc(signedIn('host'), 'partidos/m1'), { estado: 'CANCELLED' }));
});

// ------------------------------------------------ Chat del partido

const message = (autorId, texto = 'Llevo pelota') => ({ autorId, texto, enviadoEn: serverTimestamp() });

test('un jugador del partido escribe y lee el chat', async () => {
  const db = signedIn('host');
  await assertSucceeds(addDoc(collection(db, 'partidos/m1/mensajes'), message('host')));
  await assertSucceeds(getDocs(collection(db, 'partidos/m1/mensajes')));
});

test('quien no juega el partido no lee ni escribe el chat', async () => {
  const db = signedIn('luis');
  await assertFails(getDocs(collection(db, 'partidos/m1/mensajes')));
  await assertFails(addDoc(collection(db, 'partidos/m1/mensajes'), message('luis')));
});

test('no se escribe a nombre de otro ni más de 300 caracteres', async () => {
  const db = signedIn('host');
  await assertFails(addDoc(collection(db, 'partidos/m1/mensajes'), message('ana')));
  await assertFails(addDoc(collection(db, 'partidos/m1/mensajes'), message('host', 'a'.repeat(301))));
  await assertFails(addDoc(collection(db, 'partidos/m1/mensajes'), message('host', '')));
});

test('en un partido cancelado o terminado el chat es solo para leer', async () => {
  await environment.withSecurityRulesDisabled(async (context) => {
    await updateDoc(doc(context.firestore(), 'partidos/m1'), { estado: 'CANCELLED' });
  });
  await assertFails(addDoc(collection(signedIn('host'), 'partidos/m1/mensajes'), message('host')));
  // m3 empezó hace más de 90 minutos: ya terminó.
  const db = signedIn('ana');
  await assertSucceeds(getDocs(collection(db, 'partidos/m3/mensajes')));
  await assertFails(addDoc(collection(db, 'partidos/m3/mensajes'), message('ana')));
});

test('solo el anfitrión finaliza su partido y solo desde la hora de inicio', async () => {
  // m1 todavía no empieza; m2 empezó hace 30 minutos.
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m1'), { estado: 'FINISHED' }));
  await assertFails(updateDoc(doc(signedIn('ana'), 'partidos/m2'), { estado: 'FINISHED' }));
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m2'), { estado: 'FINISHED', cupos: 10 }));
  await assertSucceeds(updateDoc(doc(signedIn('host'), 'partidos/m2'), { estado: 'FINISHED' }));
  // Ya terminado: no vuelve a abrirse ni se cancela.
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m2'), { estado: 'OPEN' }));
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m2'), { estado: 'CANCELLED' }));
});

test('un partido cancelado no se puede finalizar', async () => {
  await environment.withSecurityRulesDisabled(async (context) => {
    await updateDoc(doc(context.firestore(), 'partidos/m2'), { estado: 'CANCELLED' });
  });
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m2'), { estado: 'FINISHED' }));
});

test('al finalizarlo se puede evaluar al instante y el chat queda solo para leer', async () => {
  const fields = {
    SPEED: 3, TECHNIQUE: 3, PASSING: 3, SHOOTING: 3, DEFENDING: 3, STAMINA: 3, TEAMWORK: 3,
  };
  const db = signedIn('host');
  await assertSucceeds(updateDoc(doc(db, 'partidos/m2'), { estado: 'FINISHED' }));
  await assertSucceeds(setDoc(doc(db, 'calificaciones/m2_host_ana'), {
    partidoId: 'm2', evaluadorId: 'host', evaluadoId: 'ana', rol: 'FIELD',
    habilidadesCampo: fields, habilidadesArquero: {},
  }));
  await assertFails(addDoc(collection(signedIn('ana'), 'partidos/m2/mensajes'), message('ana')));
});

test('cada uno borra sus mensajes, nadie los edita', async () => {
  await environment.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), 'partidos/m2/mensajes/x'), { autorId: 'ana', texto: 'Hola', enviadoEn: Timestamp.now() });
  });
  await assertFails(updateDoc(doc(signedIn('ana'), 'partidos/m2/mensajes/x'), { texto: 'Editado' }));
  await assertFails(deleteDoc(doc(signedIn('host'), 'partidos/m2/mensajes/x')));
  await assertSucceeds(deleteDoc(doc(signedIn('ana'), 'partidos/m2/mensajes/x')));
});

// ------------------------------------------------------------ Chats de grupos y privados

const seedSocial = () => environment.withSecurityRulesDisabled(async (context) => {
  const db = context.firestore();
  const batch = writeBatch(db);
  batch.set(doc(db, 'grupos/g1'), { duenoId: 'host', nombre: 'Pichanga', miembros: ['ana'] });
  batch.set(doc(db, 'amistades/ana_host'), { deId: 'ana', paraId: 'host', miembros: ['ana', 'host'] });
  await batch.commit();
});

test('los integrantes ven el grupo y su chat; los demás no', async () => {
  await seedSocial();
  await assertSucceeds(getDoc(doc(signedIn('ana'), 'grupos/g1')));
  await assertSucceeds(getDocs(query(collection(signedIn('ana'), 'grupos'), where('miembros', 'array-contains', 'ana'))));
  await assertFails(getDoc(doc(signedIn('luis'), 'grupos/g1')));
  await assertSucceeds(addDoc(collection(signedIn('ana'), 'grupos/g1/mensajes'), message('ana')));
  await assertSucceeds(addDoc(collection(signedIn('host'), 'grupos/g1/mensajes'), message('host')));
  await assertSucceeds(getDocs(collection(signedIn('ana'), 'grupos/g1/mensajes')));
  await assertFails(getDocs(collection(signedIn('luis'), 'grupos/g1/mensajes')));
  await assertFails(addDoc(collection(signedIn('luis'), 'grupos/g1/mensajes'), message('luis')));
});

test('un integrante no puede editar ni borrar el grupo', async () => {
  await seedSocial();
  await assertFails(updateDoc(doc(signedIn('ana'), 'grupos/g1'), { nombre: 'Mío' }));
  await assertFails(deleteDoc(doc(signedIn('ana'), 'grupos/g1')));
});

test('en el chat del grupo no se escribe a nombre de otro ni textos largos', async () => {
  await seedSocial();
  const messages = collection(signedIn('ana'), 'grupos/g1/mensajes');
  await assertFails(addDoc(messages, message('host')));
  await assertFails(addDoc(messages, message('ana', '')));
  await assertFails(addDoc(messages, message('ana', 'x'.repeat(301))));
  await assertFails(addDoc(messages, { ...message('ana'), extra: true }));
});

test('dos amigos chatean en privado; un tercero no lo ve', async () => {
  await seedSocial();
  await assertSucceeds(addDoc(collection(signedIn('ana'), 'chats/ana_host/mensajes'), message('ana')));
  await assertSucceeds(addDoc(collection(signedIn('host'), 'chats/ana_host/mensajes'), message('host')));
  await assertSucceeds(getDocs(collection(signedIn('host'), 'chats/ana_host/mensajes')));
  await assertFails(getDocs(collection(signedIn('luis'), 'chats/ana_host/mensajes')));
  await assertFails(addDoc(collection(signedIn('luis'), 'chats/ana_host/mensajes'), message('luis')));
  // Los ids van en orden alfabético: no hay un segundo chat al revés.
  await assertFails(addDoc(collection(signedIn('ana'), 'chats/host_ana/mensajes'), message('ana')));
});

test('sin amistad no hay chat privado', async () => {
  await seedSocial();
  await assertFails(addDoc(collection(signedIn('ana'), 'chats/ana_luis/mensajes'), message('ana')));
  await environment.withSecurityRulesDisabled(async (context) => {
    await deleteDoc(doc(context.firestore(), 'amistades/ana_host'));
  });
  await assertFails(getDocs(collection(signedIn('ana'), 'chats/ana_host/mensajes')));
});

test('en un chat privado cada uno borra solo sus mensajes', async () => {
  await seedSocial();
  await environment.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), 'chats/ana_host/mensajes/x'), { autorId: 'ana', texto: 'Hola', enviadoEn: Timestamp.now() });
  });
  await assertFails(updateDoc(doc(signedIn('ana'), 'chats/ana_host/mensajes/x'), { texto: 'Editado' }));
  await assertFails(deleteDoc(doc(signedIn('host'), 'chats/ana_host/mensajes/x')));
  await assertSucceeds(deleteDoc(doc(signedIn('ana'), 'chats/ana_host/mensajes/x')));
});

const teams = (extra = {}) => ({
  equipoA: [{ id: 'host', apodo: 'host', arquero: false }],
  equipoB: [{ id: 'ana', apodo: 'ana', arquero: true }],
  explicacion: 'Quedan parejos',
  generadoPorIa: true,
  generadoEn: serverTimestamp(),
  ...extra,
});

test('el anfitrión comparte los equipos y un jugador aceptado los lee', async () => {
  const host = signedIn('host');
  await assertSucceeds(setDoc(doc(host, 'partidos/m2/equipos/actual'), teams()));
  // Al volver a armarlos se reemplazan.
  await assertSucceeds(setDoc(doc(host, 'partidos/m2/equipos/actual'), teams({ explicacion: 'Otra versión' })));
  await assertSucceeds(getDoc(doc(signedIn('ana'), 'partidos/m2/equipos/actual')));
});

test('quien no juega el partido no ve los equipos', async () => {
  await assertSucceeds(setDoc(doc(signedIn('host'), 'partidos/m2/equipos/actual'), teams()));
  await assertFails(getDoc(doc(signedIn('luis'), 'partidos/m2/equipos/actual')));
});

test('un jugador aceptado no puede escribir los equipos', async () => {
  const ana = signedIn('ana');
  await assertFails(setDoc(doc(ana, 'partidos/m2/equipos/actual'), teams()));
  await assertSucceeds(setDoc(doc(signedIn('host'), 'partidos/m2/equipos/actual'), teams()));
  await assertFails(updateDoc(doc(ana, 'partidos/m2/equipos/actual'), { explicacion: 'Cambiado' }));
});

test('los equipos deben tener la forma esperada', async () => {
  const host = signedIn('host');
  const ref = doc(host, 'partidos/m2/equipos/actual');
  await assertFails(setDoc(ref, teams({ extra: 1 })));
  await assertFails(setDoc(ref, teams({ explicacion: 'x'.repeat(1501) })));
  await assertFails(setDoc(ref, teams({ equipoA: 'host' })));
  await assertFails(setDoc(ref, teams({ generadoEn: time(0) })));
  // No más jugadores que los inscritos (m2 tiene 2).
  await assertFails(setDoc(ref, teams({ equipoB: [{ id: 'ana' }, { id: 'luis' }] })));
  // Solo el documento "actual".
  await assertFails(setDoc(doc(host, 'partidos/m2/equipos/otro'), teams()));
});

/** Hora programada guardada en el partido (sin pasar por las reglas). */
const scheduledOf = async (id) => {
  let value;
  await environment.withSecurityRulesDisabled(async (context) => {
    value = (await getDoc(doc(context.firestore(), `partidos/${id}`))).data().fechaHora;
  });
  return value;
};

const startNow = (scheduled) => ({
  fechaHora: serverTimestamp(), inicioReal: serverTimestamp(), fechaProgramada: scheduled,
});

test('solo el anfitrión inicia antes de la hora un partido que aún no empieza', async () => {
  // m1 empieza en una hora.
  const scheduled = await scheduledOf('m1');
  await assertFails(updateDoc(doc(signedIn('ana'), 'partidos/m1'), startNow(scheduled)));
  await assertSucceeds(updateDoc(doc(signedIn('host'), 'partidos/m1'), startNow(scheduled)));
  // Ya empezó: no se puede volver a iniciar ni reprogramar, pero sí finalizar.
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m1'), startNow(scheduled)));
  await assertFails(updateDoc(doc(signedIn('host'), 'partidos/m1'), { fechaHora: time(120) }));
  await assertSucceeds(updateDoc(doc(signedIn('host'), 'partidos/m1'), { estado: 'FINISHED' }));
});

test('iniciar antes exige la hora del servidor y no tocar otros datos', async () => {
  const host = signedIn('host');
  const scheduled = await scheduledOf('m1');
  await assertFails(updateDoc(doc(host, 'partidos/m1'), { ...startNow(scheduled), fechaHora: time(0) }));
  await assertFails(updateDoc(doc(host, 'partidos/m1'), startNow(time(30))));
  await assertFails(updateDoc(doc(host, 'partidos/m1'), { ...startNow(scheduled), cupos: 10 }));
});

test('no se inicia un partido ya empezado, cancelado ni muy lejano', async () => {
  await environment.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'partidos/lejano'), {
      anfitrionId: 'host', jugadores: ['host'], cupos: 2, estado: 'OPEN', fechaHora: time(60 * 24),
    });
    await setDoc(doc(db, 'partidos/cancelado'), {
      anfitrionId: 'host', jugadores: ['host'], cupos: 2, estado: 'CANCELLED', fechaHora: time(30),
    });
  });
  const host = signedIn('host');
  const read = scheduledOf;
  await assertFails(updateDoc(doc(host, 'partidos/lejano'), startNow(await read('lejano'))));
  await assertFails(updateDoc(doc(host, 'partidos/cancelado'), startNow(await read('cancelado'))));
  // m2 empezó hace 30 minutos.
  await assertFails(updateDoc(doc(host, 'partidos/m2'), startNow(await read('m2'))));
});
