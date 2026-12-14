import assert from 'node:assert/strict';
import { test } from 'node:test';
import { accountApi, SESSION_KEY } from './api.ts';

test('login only stores a valid session and separates retryable errors from invalid credentials', async t => {
  const stored = new Map();
  const storage = Object.getOwnPropertyDescriptor(globalThis, 'localStorage');
  Object.defineProperty(globalThis, 'localStorage', { configurable: true, value: { getItem: key => stored.get(key) ?? null, setItem: (key, value) => stored.set(key, value) } });
  globalThis.window = new EventTarget();
  t.after(() => {
    if (storage) Object.defineProperty(globalThis, 'localStorage', storage); else delete globalThis.localStorage;
    delete globalThis.window;
  });

  const valid = () => Response.json({ code: 0, data: { token: 'fixture-session' } });
  let response = valid;
  const fetch = t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(path, '/uc/login');
    assert.equal(options.method, 'POST');
    assert.equal(options.headers['x-auth-token'], undefined);
    assert.equal(options.body.get('username'), '081234567890');
    assert.equal(options.body.get('password'), ' fixture password ');
    return response();
  });
  const login = signal => accountApi('login', { username: '+62 812-3456-7890', password: ' fixture password ' }, signal);
  await assert.rejects(accountApi('login', { username: ' ', password: '' }), { message: 'invalid_input' });
  assert.equal(fetch.mock.callCount(), 0);
  for (const [body, status, error] of [
    [{ code: 500, message: 'Incorrect username or password' }, 200, 'credentials'],
    [{ code: 500, message: 'Nama pengguna atau kata sandi salah.' }, 200, 'credentials'],
    [{ code: 500, message: 'Unknown Error' }, 200, 'unavailable'],
    [null, 429, 'rate_limited'],
    [null, 503, 'unavailable'],
    [{ code: 0, data: { token: 'not a token' } }, 200, 'unavailable'],
  ]) {
    response = () => Response.json(body, { status });
    await assert.rejects(login(), { message: error });
    assert.equal(stored.has(SESSION_KEY), false);
  }
  response = valid;
  const aborted = new AbortController();
  aborted.abort();
  await assert.rejects(login(aborted.signal), { name: 'AbortError' });
  assert.equal(stored.has(SESSION_KEY), false);
  await login();
  assert.equal(stored.get(SESSION_KEY), 'fixture-session');
});
