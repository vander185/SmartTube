'use strict';
/* KMS TV – démarrage et mises à jour en ligne (comme KMS Player et KMS Athan).
   L'appli installée contient une copie complète du code. Une version plus récente, reçue depuis le site, la remplace ;
   si elle ne démarre pas, elle est écartée et la copie installée reprend la main. */
(function () {
  var SHELL = '1.2.0', BASE = 'https://vander185.github.io/kms/tv2/';
  var FILES = ['js/icones.js', 'js/yt.js', 'js/player.js', 'js/app.js', 'js/priere.js'];
  var K = 'kmstv_code', K_BAD = 'kmstv_code_bad', K_BOOT = 'kmstv_code_booting';
  function ls(k, v) {
    try { if (v === undefined) return localStorage.getItem(k); if (v === null) localStorage.removeItem(k); else localStorage.setItem(k, v); } catch (e) { return null; }
    return true;
  }
  function cmp(a, b) {
    a = String(a || '0').split('.'); b = String(b || '0').split('.');
    for (var i = 0; i < 3; i++) { var x = parseInt(a[i], 10) || 0, y = parseInt(b[i], 10) || 0; if (x !== y) return x > y ? 1 : -1; }
    return 0;
  }
  var crashed = ls(K_BOOT); if (crashed) { ls(K_BAD, crashed); ls(K_BOOT, null); }
  var bad = ls(K_BAD) || '', code = null;
  try { code = JSON.parse(ls(K) || 'null'); } catch (e) {}
  if (code && !(code.v && code.js && code.css && cmp(code.v, SHELL) > 0 && code.v !== bad)) code = null;

  var touched = false;
  document.addEventListener('keydown', function () { touched = true; }, true);
  function get(url, done) {
    var x = new XMLHttpRequest();
    try {
      x.open('GET', url + '?t=' + Date.now(), true); x.timeout = 20000;
      x.onload = function () { var j = null; if (x.status === 200) { try { j = JSON.parse(x.responseText); } catch (e) {} } done(j); };
      x.onerror = x.ontimeout = function () { done(null); }; x.send();
    } catch (e) { done(null); }
  }
  function check() {
    get(BASE + 'manifest.json', function (m) {
      if (!m || !m.file || m.version === bad || cmp(m.version, window.KMSBoot.running) <= 0) return;
      get(BASE + m.file, function (b) {
        if (!b || b.v !== m.version || !b.js || b.js.length < 5000 || !b.css) return;
        if (!ls(K, JSON.stringify(b))) return;
        /* appliquée tout de suite si on n'a encore touché à rien, sinon à la prochaine ouverture */
        if (!touched) location.reload();
      });
    });
  }
  window.KMSBoot = {
    running: code ? code.v : SHELL,
    css: function () {
      if (code) { var s = document.createElement('style'); s.textContent = code.css; document.head.appendChild(s); }
      else document.write('<link rel="stylesheet" href="css/style.css">');
    },
    scripts: function () {
      if (code) {
        ls(K_BOOT, code.v);
        var s = document.createElement('script'); s.textContent = code.js; document.body.appendChild(s);
      } else FILES.forEach(function (f) { document.write('<script src="' + f + '"><\/script>'); });
    },
    ready: function () { ls(K_BOOT, null); setTimeout(check, 1500); }
  };
})();
