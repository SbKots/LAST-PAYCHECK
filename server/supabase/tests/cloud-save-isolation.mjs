/** Disposable embedded PostgreSQL only. Auth claims are fixtures, not a GoTrue integration. */
import assert from 'node:assert/strict';
import { readFile, readdir } from 'node:fs/promises';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { dirname, resolve } from 'node:path';

const modulePath = process.env.PGLITE_MODULE;
if (!modulePath) throw new Error('Set PGLITE_MODULE to an externally installed PGlite entry point.');
const { PGlite } = await import(pathToFileURL(resolve(modulePath)).href);
const db = new PGlite();
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const results = [];
const ids = { A: '11111111-1111-4111-8111-111111111111', B: '22222222-2222-4222-8222-222222222222' };
const check = (name, value) => { assert.ok(value, name); results.push(name); };
try {
  await db.exec(await readFile(resolve(root, 'tests/bootstrap.sql'), 'utf8'));
  for (const file of (await readdir(resolve(root, 'migrations'))).filter(x => x.endsWith('.sql')).sort()) {
    await db.exec(await readFile(resolve(root, 'migrations', file), 'utf8'));
  }
  await db.query('INSERT INTO auth.users(id,email) VALUES ($1,$2),($3,$4)', [ids.A, 'a@example.invalid', ids.B, 'b@example.invalid']);
  async function asUser(who, action, role = 'authenticated') {
    return db.transaction(async tx => {
      await tx.exec('SET LOCAL ROLE ' + role);
      await tx.query("SELECT set_config('request.jwt.claims',$1,true),set_config('response.status','200',true)", [JSON.stringify({ sub: ids[who], role, is_anonymous: false })]);
      return action(tx);
    });
  }
  async function save(who, args) {
    return asUser(who, async tx => {
      const value = (await tx.query('SELECT lastpay_api.save_game($1::jsonb) AS value', [JSON.stringify(args)])).rows[0].value;
      const status = (await tx.query("SELECT current_setting('response.status') AS value")).rows[0].value;
      return { value, status };
    });
  }
  const first = await save('A', { snapshot: { fixture: 'A', money: 1000 }, expectedRevision: 0 });
  check('A creates own revision 1', first.status === '200' && first.value.user_id === ids.A && first.value.revision === 1);
  check('B cannot SELECT A', (await asUser('B', tx => tx.query('SELECT * FROM lastpay_api.user_save'))).rows.length === 0);
  for (const operation of ["UPDATE lastpay.user_save SET snapshot='{}'", "INSERT INTO lastpay.user_save VALUES (auth.uid(),'{}',1,now())"]) {
    let denied = false;
    try { await asUser('B', tx => tx.exec(operation)); } catch (e) { denied = e.code === '42501'; }
    check('Direct write denied: ' + operation.split(' ')[0], denied);
  }
  check('B cannot choose A as RPC owner', (await save('B', { user_id: ids.A, snapshot: {}, expectedRevision: 1 })).status === '400');
  const aRows = (await asUser('A', tx => tx.query('SELECT * FROM lastpay_api.user_save'))).rows;
  check('A reads unchanged own snapshot', aRows.length === 1 && aRows[0].snapshot.money === 1000);
  check('Stale revision rejected', (await save('A', { snapshot: { money: 0 }, expectedRevision: 0 })).status === '412');
  const next = await save('A', { snapshot: { fixture: 'A', money: 900 }, expectedRevision: 1 });
  check('CAS update increments exactly once', next.status === '200' && next.value.revision === 2);
  check('Retry old CAS cannot duplicate', (await save('A', { snapshot: { money: 900 }, expectedRevision: 1 })).status === '412');
  check('B creates separate save', (await save('B', { snapshot: { fixture: 'B' }, expectedRevision: 0 })).value.user_id === ids.B);
  const ownB = (await asUser('B', tx => tx.query('SELECT * FROM lastpay_api.user_save'))).rows;
  check('B sees only B after A and B have saves', ownB.length === 1 && ownB[0].user_id === ids.B);
  let anonymousDenied = false;
  try { await asUser('B', tx => tx.query('SELECT * FROM lastpay_api.user_save'), 'anon'); } catch (e) { anonymousDenied = e.code === '42501'; }
  check('Unauthenticated SELECT denied', anonymousDenied);
  const table = (await db.query("SELECT relrowsecurity,relforcerowsecurity FROM pg_class WHERE oid='lastpay.user_save'::regclass")).rows[0];
  check('RLS enabled and forced', table.relrowsecurity && table.relforcerowsecurity);
  check('Oversized snapshot rejected', (await save('A', { snapshot: { data: 'x'.repeat(262145) }, expectedRevision: 2 })).status === '422');
  console.log(JSON.stringify({ passed: true, checks: results.length, engine: 'PGlite / PostgreSQL', auth: 'fixture claims; no GoTrue or hosted Supabase', results }, null, 2));
} finally { await db.close(); }
