import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, writeFile, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
test('HTTP service: honest unavailable AI, empty data, protected admin, catalog validation', async () => {
  const dir = await mkdtemp(join(tmpdir(), 'ecoai-test-'));
  const file = join(dir, 'catalog.json');
  const catalog = { rules: [], points: [], products: [], events: [], banner: { enabled: false, title: '', url: '' } };
  await writeFile(file, JSON.stringify(catalog));
  const child = spawn(process.execPath, [new URL('./server.mjs', import.meta.url).pathname.replace(/^\/(\w:)/, '$1')], { env: { ...process.env, PORT: '0', CATALOG_FILE: file, OPENAI_API_KEY: '', OPENAI_MODEL: '', ADMIN_TOKEN: 'a'.repeat(40) }, stdio: ['ignore', 'pipe', 'pipe'] });
  try {
    const port = await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(Error('Server start timeout')), 10000);
      child.once('error', reject);
      child.stdout.on('data', b => { const m = b.toString().match(/listening on (\d+)/); if (m) { clearTimeout(timer); resolve(m[1]); } });
    });
    const base = `http://127.0.0.1:${port}`;
    assert.equal((await (await fetch(base + '/health')).json()).aiConfigured, false);
    assert.deepEqual(await (await fetch(base + '/v1/points?region=Test')).json(), { points: [] });
    assert.equal((await fetch(base + '/v1/recognize', { method: 'POST' })).status, 503);
    assert.equal((await fetch(base + '/admin/catalog', { method: 'PUT', body: '{}' })).status, 401);
    const admin = data => fetch(base + '/admin/catalog', { method: 'PUT', headers: { Authorization: 'Bearer ' + 'a'.repeat(40) }, body: JSON.stringify(data) });
    assert.equal((await admin({ ...catalog, points: [{ name: 'unverified' }] })).status, 400);
    assert.deepEqual(JSON.parse(await readFile(file, 'utf8')), catalog);
    const updated = { ...catalog, banner: { enabled: true, title: 'Test fixture', url: 'https://example.org' } };
    assert.equal((await admin(updated)).status, 200);
    assert.equal((await (await fetch(base + '/v1/banner')).json()).enabled, true);
    assert.equal((await fetch(base + '/admin')).status, 200);
  } finally { child.kill(); await new Promise(r => child.once('exit', r)); await rm(dir, { recursive: true, force: true }); }
});
