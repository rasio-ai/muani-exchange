// Run with Node 24+: node --test src/app/pro/id/lab/lab-feed.check.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { labStatus, parseLabPage } from './lab-feed.ts';

const row = { id: 5, status: 1, title: 'Archive', unit: 'TEST', step: 1, type: 4, acceptUnit: 'USDT', startTime: '2021-08-20 00:00:00', endTime: '2021-12-30 00:00:00', totalSupply: 10 };
const response = content => ({ code: 0, data: { content, totalPages: 1, number: 0 } });
const now = Date.UTC(2026, 11, 3);

test('keep archive data and withhold seeded projects, hidden rows, and malformed contracts', () => {
  const { projects } = parseLabPage(response([row, { ...row, id: 101, unit: 'TMK' }, { ...row, id: 102, content: 'Demo only' }, { ...row, id: 7, status: 0 }, { ...row, id: 8, unit: '<b>' }]), 1);
  assert.deepEqual(projects, [{ id: 5, name: 'Archive', token: 'TEST', step: 1, type: 4, asset: 'USDT', start: '2021-08-20', end: '2021-12-30', supply: 10 }]);
  assert.equal(labStatus(projects[0], now), 'ended');
});

test('reject mismatched pages and fail closed when legacy dates are uncertain', () => {
  assert.throws(() => parseLabPage(response([row]), 2), /lab_unavailable/);
  const { projects: [a] } = parseLabPage(response([{ ...row, startTime: '2026-02-30 00:00:00', endTime: '2027-01-01 00:00:00' }]), 1);
  assert.equal(a.start, null);
  assert.equal(labStatus(a, now), 'unknown');
  assert.equal(labStatus({ ...a, start: '2026-11-01', end: '2027-01-01' }, now), 'ongoing');
  assert.equal(labStatus({ ...a, start: '2026-12-03', end: '2026-12-04' }, now), 'unknown');
  assert.equal(labStatus({ ...a, step: 2 }, now), 'settling');
});
