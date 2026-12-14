import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

for (const index of [1, 2, 3]) {
  const image = readFileSync(new URL(`../../../../../../public/assets/rasio/images/banner${index}.png`, import.meta.url));
  assert.equal(image.subarray(0, 8).toString('hex'), '89504e470d0a1a0a');
  assert.equal(image.readUInt32BE(16) * 4, image.readUInt32BE(20) * 9);
}
