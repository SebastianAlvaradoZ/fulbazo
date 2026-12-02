import { readFile } from 'node:fs/promises';
import { after, before, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { get, ref, set } from 'firebase/database';

let environment;
before(async () => {
  const rules = await readFile(new URL('../database.rules.json', import.meta.url), 'utf8');
  environment = await initializeTestEnvironment({ projectId: 'demo-fulbazo', database: { rules } });
  await environment.withSecurityRulesDisabled(async (context) => {
    await set(ref(context.database(), 'losas/c1'), { nombre: 'Losa de prueba' });
  });
});
after(async () => { await environment?.cleanup(); });

test('el catálogo es público y las escrituras de clientes están cerradas', async () => {
  const guest = environment.unauthenticatedContext().database();
  const user = environment.authenticatedContext('ana').database();
  await assertSucceeds(get(ref(guest, 'losas')));
  await assertFails(get(ref(user, 'usuarios')));
  await assertFails(set(ref(user, 'losas/c1'), { nombre: 'Otro nombre' }));
});
