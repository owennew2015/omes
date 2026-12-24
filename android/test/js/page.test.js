const { chromium } = require('playwright');
const fs = require('fs'), path = require('path'), assert = require('assert');
const nm = p => fs.readFileSync(path.join(__dirname, 'node_modules', p));
const script = fs.readFileSync(path.join(__dirname, '../../assets/page.js'), 'utf8').trim().replace(/;$/, '');
const libs = { '/react.js': 'react/umd/react.production.min.js', '/react-dom.js': 'react-dom/umd/react-dom.production.min.js',
  '/moment.js': 'moment/min/moment.min.js', '/antd.js': 'antd/dist/antd.min.js' };
const CAS = 'https://cas.xmu.edu.my';
const tests = [];
const test = (name, fn) => tests.push([name, fn]);

test('finds the login form, not ready until filled in', async (open) => {
  const p = await open('/');
  const s = await p.run({ do: 'inspect' });
  assert.deepStrictEqual(s, { origin: CAS, login: true, empty: true, ready: false, extra: false, error: '' });
});
test('fills in, presses once, and signs in', async (open) => {
  const p = await open('/');
  assert.strictEqual(await p.run({ do: 'fill', user: 'ABC123', pass: 'Pa55!word', origin: CAS }), true);
  const s = await p.run({ do: 'inspect' });
  assert.strictEqual(s.ready, true); assert.strictEqual(s.empty, false);
  assert.strictEqual(await p.run({ do: 'press', origin: CAS }), true);
  await p.page.waitForSelector('h1');
  assert.deepStrictEqual(await p.page.evaluate(() => window.submits), [['ABC123', 'Pa55!word']]);
  assert.strictEqual((await p.run({ do: 'inspect' })).login, false);
});
test('types awkward passwords exactly', async (open) => {
  const pass = `a"b'c\\d</script>\u2028é$&\`{}`;
  const p = await open('/');
  await p.run({ do: 'fill', user: 'X', pass, origin: CAS });
  await p.run({ do: 'press', origin: CAS });
  assert.deepStrictEqual(await p.page.evaluate(() => window.submits), [['X', pass]]);
});
test('reports the wrong-password pop-up', async (open) => {
  const p = await open('/');
  await p.run({ do: 'fill', user: 'X', pass: 'wrong', origin: CAS });
  await p.run({ do: 'press', origin: CAS });
  await p.page.waitForSelector('.ant-modal-confirm-error');
  assert.strictEqual((await p.run({ do: 'inspect' })).error, 'Login failure Incorrect password');
});
test('works with the Chinese button', async (open) => {
  const p = await open('/?zh');
  await p.run({ do: 'fill', user: 'X', pass: 'y', origin: CAS });
  assert.strictEqual(await p.run({ do: 'press', origin: CAS }), true);
});
test('notices a verification question', async (open) => {
  const p = await open('/?question');
  await p.run({ do: 'fill', user: 'X', pass: 'y', origin: CAS });
  const s = await p.run({ do: 'inspect' });
  assert.strictEqual(s.login, true); assert.strictEqual(s.extra, true);
});
test('leaving the ID box reveals the code box, which is left for the person', async (open) => {
  const p = await open('/');
  await p.run({ do: 'fill', user: 'NEEDSCODE', pass: 'y', origin: CAS });
  await p.page.waitForSelector('#otpcode');
  assert.strictEqual((await p.run({ do: 'inspect' })).extra, true);
  assert.strictEqual(await p.page.inputValue('#otpcode'), '');
});
test('refuses to type or press if the page moved elsewhere', async (open) => {
  const p = await open('/', 'https://cas.xmu.edu.my.evil.com');
  assert.strictEqual(await p.run({ do: 'fill', user: 'X', pass: 'secret', origin: CAS }), false);
  assert.strictEqual(await p.page.inputValue('#password'), '');
  assert.strictEqual(await p.run({ do: 'press', origin: CAS }), false);
});
test('a change-password page is not a login page', async (open) => {
  const p = await open('/', CAS, '<form><input type=text><input type=password><input type=password><button>Confirm</button></form>');
  assert.strictEqual((await p.run({ do: 'inspect' })).login, false);
});
test('a plain Wi-Fi page works too', async (open) => {
  const html = '<form onsubmit="window.sent=[u.value,w.value];return false"><input id=u name=username><input id=w type=password><input type=submit value="Sign in"></form>';
  const p = await open('/', 'http://10.1.1.1', html);
  await p.run({ do: 'fill', user: 'X', pass: 'y', origin: 'http://10.1.1.1' });
  assert.strictEqual(await p.run({ do: 'press', origin: 'http://10.1.1.1' }), true);
  assert.deepStrictEqual(await p.page.evaluate(() => window.sent), ['X', 'y']);
});
test('a Wi-Fi page with a link as its button works', async (open) => {
  const html = '<div><input id=u><input id=w type=password><a href="#" onclick="window.sent=1">Login</a></div>';
  const p = await open('/', 'http://10.1.1.1', html);
  await p.run({ do: 'fill', user: 'X', pass: 'y', origin: 'http://10.1.1.1' });
  assert.strictEqual(await p.run({ do: 'press', origin: 'http://10.1.1.1' }), true);
  assert.strictEqual(await p.page.evaluate(() => window.sent), 1);
});

(async () => {
  const browser = await chromium.launch();
  let failed = 0;
  for (const [name, fn] of tests) {
    const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
    const open = async (url, origin = CAS, html) => {
      await page.route('**/*', r => {
        const u = new URL(r.request().url());
        if (libs[u.pathname]) return r.fulfill({ contentType: 'text/javascript', body: nm(libs[u.pathname]) });
        return r.fulfill({ contentType: 'text/html; charset=utf-8', body: html || fs.readFileSync(path.join(__dirname, 'login-form.html')) });
      });
      await page.goto(origin + url);
      return { page, run: a => page.evaluate(script + '(' + JSON.stringify(a) + ')') };
    };
    try { await fn(open); console.log('ok   ' + name); }
    catch (e) { failed++; console.log('FAIL ' + name + '\n     ' + String(e.message).split('\n').slice(0, 12).join('\n     ')); }
    await page.close();
  }
  await browser.close();
  console.log(`${tests.length - failed}/${tests.length} passed`);
  process.exit(failed ? 1 : 0);
})();
