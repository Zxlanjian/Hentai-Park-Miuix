import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
import test from 'node:test';

// Exercise the bundled runtime and plugin, replacing only the host and the HTML document.
const requests = new Map();
const context = vm.createContext({
  URL, URLSearchParams, setTimeout, clearTimeout,
  DOMParser: class { parseFromString() { return { querySelectorAll: () => [] }; } },
  Park: { __native: { async request(req) {
    assert.equal(requests.has(req.invocation), false);
    requests.set(req.invocation, req);
    return { status: 200, body: '<html></html>', url: req.url };
  } } },
});
for (const file of ['runtime/park_runtime.js', 'sources/hanime1.js']) {
  const path = new URL(`../../main/assets/${file}`, import.meta.url);
  vm.runInContext(readFileSync(path, 'utf8'), context, { filename: file });
}
await context.Park.setup('hanime1', { settings: { genre: '全部' } });

async function feed(id, key, genre, page, forceRefresh) {
  const result = await context.Park.invoke('hanime1', 'feed', [key, { page, options: { genre }, forceRefresh }], id);
  assert.equal(result.ok, true, JSON.stringify(result.error));
  const req = requests.get(id);
  assert.equal(req.mode, 'browser');
  assert.equal(req.method, 'GET');
  assert.equal(req.origin, 'https://hanime1.me');
  const url = new URL(req.url);
  assert.equal(url.pathname, '/search');
  assert.equal(url.searchParams.get('genre'), genre === '全部' ? null : genre);
  assert.equal(url.searchParams.get('page'), page > 1 ? String(page) : null);
  assert.equal(url.searchParams.has('forceRefresh'), false);
  return req;
}

test('all four feeds respect the selected genre and keep their own sort', async () => {
  for (const [key, sort] of Object.entries({ category: null, latest: '最新上市', ranking: '本週排行', uploads: '最新上傳' })) {
    const req = await feed(key, key, '3DCG', 1, false);
    assert.equal(new URL(req.url).searchParams.get('sort'), sort);
    assert.equal(req.forceRefresh, undefined);
  }
});

test('refresh issues another GET for the same URL without changing a concurrent page load', async () => {
  const first = await feed('initial', 'ranking', '全部', 1, false);
  const [fresh, next] = await Promise.all([
    feed('refresh', 'ranking', '全部', 1, true),
    feed('append', 'ranking', '全部', 2, true),
  ]);
  assert.equal(first.url, fresh.url);
  assert.equal(first.forceRefresh, undefined);
  assert.equal(fresh.forceRefresh, true);
  assert.equal(next.forceRefresh, undefined);
  assert.equal((await feed('ordinary', 'ranking', '全部', 1, false)).forceRefresh, undefined);
});
