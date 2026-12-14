const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ts = require('typescript');
const exportsForTest = {};
const code = ts.transpileModule(fs.readFileSync(path.join(__dirname, 'market-icon.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, esModuleInterop: true },
}).outputText;
vm.runInNewContext(code, { exports: exportsForTest, require });
const { marketIcon } = exportsForTest;
for (const base of ['BTC', 'ETH', 'LTC', 'BSV', 'SUI', 'HYPE', 'ARB', 'WIF', 'LINK']) {
  assert.equal(marketIcon(`${base}/USDT`), `/assets/market-icons/${base}USDT.webp`);
  assert.equal(marketIcon(`${base.toLowerCase()}/IDR`), marketIcon(base));
}
assert.equal(marketIcon('STRK/USDT'), '/assets/market-icons/STRKUSDT.png');
assert.equal(marketIcon('EUR/USDT'), '/assets/market-icons/EURUSDUSDT.webp');
assert.equal(marketIcon('EME/USDT'), '/assets/market-coins/generic.svg');
for (const file of require('./market-icons.json')) {
  assert.ok(fs.statSync(path.join(__dirname, '../../public/assets/market-icons', file)).size > 0, file);
}
