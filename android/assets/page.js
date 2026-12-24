// Runs inside the web page. Called as (this)({do:'inspect'|'fill'|'press', user, pass, origin}).
(function (a) {
  function shown(e) { return e.getClientRects().length > 0 && getComputedStyle(e).visibility !== 'hidden'; }
  function all(root, sel) { return Array.prototype.filter.call(root.querySelectorAll(sel), shown); }
  function after(x, y) { return !!(x.compareDocumentPosition(y) & Node.DOCUMENT_POSITION_FOLLOWING); }
  function text(e) { return (e.innerText || e.value || '').replace(/\s+/g, ' ').trim(); }

  var TEXT = 'input:not([type]),input[type=text],input[type=email],input[type=tel],input[type=number]';
  var passwords = all(document, 'input[type=password]');
  var pass = passwords[0];
  var texts = all(document, TEXT);
  var user = pass && texts.filter(function (t) { return after(t, pass); }).pop();
  // Anything else to answer after the password: a verification question or a code.
  var extra = !!pass && texts.concat(passwords).some(function (e) { return after(pass, e) && !e.value; });

  function button() {
    var words = /^(log ?in|log ?on|sign ?in|connect|submit|登录|登陆)$/i;
    function find(root) {
      var real = all(root, 'button,input[type=submit],input[type=button]');
      var named = function (e) { return words.test(text(e).replace(/([\u4e00-\u9fff]) (?=[\u4e00-\u9fff])/g, '$1')); };
      return real.filter(named)[0] ||
        real.filter(function (e) { return e.type === 'submit' && after(pass, e); })[0] ||
        all(root, 'a,[role=button],[onclick]').filter(named)[0];
    }
    return (pass.form && find(pass.form)) || find(document);
  }

  function error() {
    var popup = all(document, '.ant-modal-confirm-error .ant-modal-confirm-body,.ant-message-error')[0];
    if (popup) return text(popup).slice(0, 200);
    var bad = /incorrect|invalid|wrong|fail|denied|locked|expired|not exist|错误|失败|不正确|锁定/i;
    var note = all(document, '[role=alert],.error,.errors,.alert-danger,.login-error,#errorMessage')
      .map(text).filter(function (t) { return bad.test(t); })[0];
    return (note || '').slice(0, 200);
  }

  function type(input, value) {
    // Go through the browser's own setter so React notices the change.
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(input, value);
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.dispatchEvent(new Event('change', { bubbles: true }));
    input.dispatchEvent(new FocusEvent('blur'));
  }

  var login = !!user && passwords.length === 1;
  if (a.do === 'inspect') {
    var b = login && button();
    return { origin: location.origin, login: login, empty: login && !(user.value && pass.value),
      ready: !!b && !b.disabled && !!(user.value && pass.value), extra: login && !user.value ? false : extra, error: error() };
  }
  if (location.origin !== a.origin || !login) return false;
  if (a.do === 'fill') { type(user, a.user); type(pass, a.pass); return true; }
  if (a.do === 'press') {
    var go = button();
    if (!go || go.disabled) return false;
    go.click();
    return true;
  }
  return false;
})
