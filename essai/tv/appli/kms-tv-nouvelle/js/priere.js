/* KMS – bandeau des heures de prière (TV Samsung) */
(function () {
  'use strict';
  if (window.KMSPriere) return;
  var TIZEN_ONLY = true;
  var NAMES = [
    { k: 'fajr', fr: 'Fajr', ar: 'الفجر' }, { k: 'sunrise', fr: 'Chourouk', ar: 'الشروق' },
    { k: 'dhuhr', fr: 'Duhr', ar: 'الظهر' }, { k: 'asr', fr: 'Asr', ar: 'العصر' },
    { k: 'maghrib', fr: 'Maghrib', ar: 'المغرب' }, { k: 'isha', fr: 'Isha', ar: 'العشاء' }
  ];
  var METHODS = {
    '12': { label: '12° (UOIF, France)', fajr: 12, isha: 12 },
    '15': { label: '15° (mosquées de Bruxelles)', fajr: 15, isha: 15 },
    '18': { label: '18° / 17° (Ligue islamique mondiale, Belgique)', fajr: 18, isha: 17 },
    '19': { label: '19° / 90 min (Oumm al-Qura)', fajr: 18.5, ishaMin: 90 },
    'maroc': { label: '19° / 17° (Maroc)', fajr: 19, isha: 17 }
  };
  var dr = Math.PI / 180;
  function s(x) { return Math.sin(x * dr); } function c(x) { return Math.cos(x * dr); } function t(x) { return Math.tan(x * dr); }
  function as(x) { return Math.asin(x) / dr; } function ac(x) { return Math.acos(Math.max(-1, Math.min(1, x))) / dr; }
  function a2(y, x) { return Math.atan2(y, x) / dr; } function fx(a, b) { a = a - b * Math.floor(a / b); return a < 0 ? a + b : a; }

  /* y, m (1-12), d : date locale ; lat, lon ; o = { method, asr (1 Shafi'i / 2 Hanafi), adj: {fajr: min, ...} } */
  function times(y, m, d, lat, lon, o) {
    o = o || {};
    var me = METHODS[o.method] || METHODS['12'], fac = o.asr === 2 ? 2 : 1;
    var Y = y, M = m;
    if (M <= 2) { Y -= 1; M += 12; }
    var A = Math.floor(Y / 100), B = 2 - A + Math.floor(A / 4);
    var jd = Math.floor(365.25 * (Y + 4716)) + Math.floor(30.6001 * (M + 1)) + d + B - 1524.5 - lon / 360;
    function sun(j) {
      var D = j - 2451545, g = fx(357.529 + 0.98560028 * D, 360), q = fx(280.459 + 0.98564736 * D, 360),
        L = fx(q + 1.915 * s(g) + 0.02 * s(2 * g), 360), e = 23.439 - 0.00000036 * D, RA = fx(a2(c(e) * s(L), c(L)) / 15, 24);
      return { dec: as(s(e) * s(L)), eq: q / 15 - RA };
    }
    function noon(tt) { return fx(12 - sun(jd + tt).eq, 24); }
    function ang(a, tt, ccw) { var dec = sun(jd + tt).dec, T = ac((-s(a) - s(dec) * s(lat)) / (c(dec) * c(lat))) / 15; return noon(tt) + (ccw ? -T : T); }
    function asr(tt) { var dec = sun(jd + tt).dec; return ang(-Math.atan(1 / (fac + t(Math.abs(lat - dec)))) / dr, tt); }
    var sunrise = ang(0.833, 6 / 24, true), sunset = ang(0.833, 18 / 24);
    var fajr = ang(me.fajr, 5 / 24, true), isha = me.ishaMin ? sunset + me.ishaMin / 60 : ang(me.isha, 18 / 24);
    /* Hautes latitudes (nuits courtes en été, quand l'angle n'est jamais atteint) :
       méthode « angle » — Fajr au plus tôt (angle/60) de la nuit avant le lever, Isha au plus tard (angle/60) de la nuit après le coucher */
    var night = 24 - (sunset - sunrise);
    var pf = me.fajr / 60 * night;
    if (isNaN(fajr) || sunrise - fajr > pf) fajr = sunrise - pf;
    if (!me.ishaMin) { var pi = me.isha / 60 * night; if (isNaN(isha) || isha - sunset > pi) isha = sunset + pi; }
    var h = [fajr, sunrise, noon(0.5), asr(13 / 24), sunset, isha];
    var base = Date.UTC(y, m - 1, d), adj = o.adj || {};
    return h.map(function (x, i) {
      var ms = base + Math.round((x - lon / 15) * 60) * 60000;
      return ms + (adj[NAMES[i].k] || 0) * 60000;
    });
  }
  /* ---------- Bandeau de prière (KMS Player / KMS TV sur TV Samsung) ----------
     Calcule les horaires du jour pour la position de la télé (même calcul par défaut que KMS Athan)
     et affiche un petit bandeau dans le coin de l'écran, par-dessus la vidéo,
     sans mettre en pause ni fermer l'appli. */
  var K_LOC = 'kms_priere_loc', K_SEEN = 'kms_priere_seen', K_OFF = 'kms_priere_off';
  var AR = ['الفجر', 'الشروق', 'الظهر', 'العصر', 'المغرب', 'العشاء'];
  var FR = ['Fajr', 'Chourouk', 'Duhr', 'Asr', 'Maghrib', 'Isha'];
  function ls(k, v) {
    try {
      if (v === undefined) return localStorage.getItem(k);
      if (v === null) localStorage.removeItem(k); else localStorage.setItem(k, v);
    } catch (e) { return null; }
    return true;
  }
  function defaultMethod(cc) { return cc === 'MA' ? 'maroc' : cc === 'SA' ? '19' : (cc === 'US' || cc === 'CA') ? '15' : (cc === 'FR' || cc === 'CH') ? '12' : cc === 'BE' ? '15' : '18'; }
  var loc = null;
  try { loc = JSON.parse(ls(K_LOC) || 'null'); } catch (e) { loc = null; }

  function locate() {
    if (loc && !loc.def && Date.now() - (loc.t || 0) < 3 * 86400000) return;
    var urls = ['https://ipwho.is/?fields=success,latitude,longitude,city,country_code', 'https://ipapi.co/json/', 'https://get.geojs.io/v1/ip/geo.json'];
    (function next(i) {
      if (i >= urls.length) {
        /* aucune source n'a répondu : Bruxelles par défaut (on réessaiera plus tard) */
        if (!loc) { loc = { lat: 50.8503, lon: 4.3517, city: 'Bruxelles', cc: 'BE', t: 0, def: 1 }; }
        report('localisation par défaut');
        return;
      }
      var x = new XMLHttpRequest();
      try { x.open('GET', urls[i], true); x.timeout = 10000; } catch (e) { return; }
      x.onload = function () {
        try {
          var j = JSON.parse(x.responseText);
          if (j && j.success !== false && j.latitude != null && isFinite(+j.latitude) && isFinite(+j.longitude)) {
            loc = { lat: +j.latitude, lon: +j.longitude, city: j.city || '', cc: j.country_code || j.country_code3 || '', t: Date.now() };
            if (loc.cc && loc.cc.length === 3 && loc.cc === 'BEL') loc.cc = 'BE';
            ls(K_LOC, JSON.stringify(loc));
            report('localisation ' + urls[i].split('/')[2]);
            return;
          }
        } catch (e) {}
        next(i + 1);
      };
      x.onerror = x.ontimeout = function () { next(i + 1); };
      try { x.send(); } catch (e) { next(i + 1); }
    })(0);
  }

  function pad(n) { return (n < 10 ? '0' : '') + n; }
  function hm(ms) { var d = new Date(ms); return pad(d.getHours()) + ':' + pad(d.getMinutes()); }
  function dayTimes(offset) {
    var d = new Date(); d.setDate(d.getDate() + offset); d.setHours(12, 0, 0, 0);
    return times(d.getFullYear(), d.getMonth() + 1, d.getDate(), loc.lat, loc.lon, { method: defaultMethod(loc.cc), asr: 1 });
  }

  /* Dessins du bandeau : mosquée dorée du médaillon, silhouette discrète dans le fond */
  var OR = '<defs><linearGradient id="kpg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFF0C4"/><stop offset=".5" stop-color="#E0B35C"/><stop offset="1" stop-color="#F7DFA0"/></linearGradient></defs>';
  var MOSQUE = '<svg viewBox="0 0 64 64" width="104" height="104" aria-hidden="true">' + OR + '<path fill="url(#kpg)" d="M32 6c1.2 3 4 5 4 8a4 4 0 0 1-8 0c0-3 2.8-5 4-8zM14 30c0-9.4 8-15.6 18-15.6S50 20.6 50 30v4H14v-4zM6 22h5v36H6zM53 22h5v36h-5zM8.5 14l2.5 6H6l2.5-6zM55.5 14l2.5 6h-5l2.5-6zM14 36h36v22H38V46a6 6 0 0 0-12 0v12H14z"/></svg>';
  var FOND = '<svg viewBox="0 0 600 150" width="800" height="200" aria-hidden="true" style="position:absolute;right:0;bottom:0;opacity:.09"><path fill="#F3D48C" d="M0 150v-34h40V96c0-20 18-34 44-40 2-10 3-14 4-22 1 8 2 12 4 22 26 6 44 20 44 40v20h34V52l-4-6 10-30 10 30-4 6v64h40V92c0-34 32-58 74-66 2-10 3-16 4-26 1 10 2 16 4 26 42 8 74 32 74 66v24h40V52l-4-6 10-30 10 30-4 6v64h34V96c0-20 18-34 44-40 2-10 3-14 4-22 1 8 2 12 4 22 26 6 44 20 44 40v20h12v34z"/></svg>';
  var CSS = '#kms-priere{position:fixed;top:44px;right:48px;z-index:2147483647;min-width:1080px;max-width:1500px;border-radius:34px;overflow:hidden;' +
    'background:#0D1838;background:linear-gradient(115deg,#0B1430 0%,#182A6B 58%,#0D1838 100%);border:3px solid #E2C078;box-shadow:0 26px 80px rgba(0,0,0,.65);' +
    'color:#fff;font-family:"Samsung One","SamsungOne",Roboto,Arial,sans-serif;pointer-events:none;opacity:0;transform:translateY(-130%);transition:transform .7s cubic-bezier(.2,.9,.25,1),opacity .5s ease}' +
    '#kms-priere.on{opacity:1;transform:translateY(0)}' +
    '#kms-priere .kp-l{position:relative;display:flex;align-items:center;padding:34px 46px 38px 38px}' +
    '#kms-priere .kp-m{position:relative;flex:none;width:176px;height:176px;border-radius:50%;margin-right:40px;background:#0A1230;border:3px solid #E2C078;display:flex;align-items:center;justify-content:center}' +
    '#kms-priere .kp-h{position:absolute;left:-14px;top:-14px;right:-14px;bottom:-14px;border-radius:50%;border:3px solid #F3D48C;opacity:0;animation:kpOnde 2.4s ease-out infinite}' +
    '#kms-priere .kp-t{flex:1;min-width:0}' +
    '#kms-priere .kp-a{font-size:34px;line-height:1.2;color:#D5DCF4;white-space:nowrap}' +
    '#kms-priere .kp-n{display:flex;align-items:center;white-space:nowrap;margin:4px 0 8px}' +
    '#kms-priere .kp-f{font-size:88px;line-height:1.1;font-weight:700}' +
    '#kms-priere .kp-r{font-size:80px;line-height:1.2;font-weight:700;color:#F3D48C;margin-left:34px}' +
    '#kms-priere .kp-s{font-size:31px;line-height:1.3;color:#C5CEEA;white-space:nowrap}' +
    '#kms-priere .kp-v{flex:none;width:2px;height:158px;margin:0 44px;background:#E2C078;opacity:.55}' +
    '#kms-priere .kp-d{flex:none;text-align:center}' +
    '#kms-priere .kp-o{font-size:116px;line-height:1;font-weight:700;color:#F3D48C;letter-spacing:-1px}' +
    '#kms-priere .kp-k{font-size:28px;line-height:1.3;color:#C5CEEA;margin-top:10px}' +
    '#kms-priere .kp-b{position:absolute;left:0;right:0;bottom:0;height:9px;background:rgba(255,255,255,.12)}' +
    '#kms-priere .kp-b i{display:block;height:100%;background:#E2C078;background:linear-gradient(90deg,#C9A24B,#FFF0C4);transform-origin:0 50%;animation:kpTemps 20s linear forwards}' +
    '#kms-priere.kp-rappel{border-color:#5EE0D0}#kms-priere.kp-rappel .kp-m,#kms-priere.kp-rappel .kp-h{border-color:#5EE0D0}#kms-priere.kp-rappel .kp-v{background:#5EE0D0}' +
    '#kms-priere.kp-rappel .kp-b i{background:#5EE0D0}' +
    '@keyframes kpOnde{0%{opacity:.85;transform:scale(.94)}100%{opacity:0;transform:scale(1.22)}}' +
    '@keyframes kpTemps{from{transform:scaleX(1)}to{transform:scaleX(0)}}';
  /* Petit carillon généré dans l'appli (sans fichier son) :
     3 notes à l'heure de la prière, 1 note douce pour le rappel 10 minutes avant. */
  var actx = null, K_MUTE = 'kms_priere_muet';
  function wav(notes, vol, len) {
    var sr = 22050, n = Math.floor(sr * (notes[notes.length - 1][1] + len)), d = new Int16Array(n);
    for (var i = 0; i < n; i++) {
      var tt = i / sr, v = 0;
      for (var k = 0; k < notes.length; k++) {
        var u = tt - notes[k][1];
        if (u < 0 || u > len) continue;
        var env = Math.min(1, u / 0.02) * Math.exp(-u * 3.2);
        v += env * (Math.sin(2 * Math.PI * notes[k][0] * u) + 0.25 * Math.sin(4 * Math.PI * notes[k][0] * u));
      }
      d[i] = Math.max(-1, Math.min(1, v * vol)) * 32767;
    }
    var b = new DataView(new ArrayBuffer(44 + n * 2)), p = 0;
    function str(s) { for (var j = 0; j < s.length; j++) b.setUint8(p++, s.charCodeAt(j)); }
    function u32(x) { b.setUint32(p, x, true); p += 4; } function u16(x) { b.setUint16(p, x, true); p += 2; }
    str('RIFF'); u32(36 + n * 2); str('WAVEfmt '); u32(16); u16(1); u16(1); u32(sr); u32(sr * 2); u16(2); u16(16); str('data'); u32(n * 2);
    for (var q = 0; q < n; q++) { b.setInt16(p, d[q], true); p += 2; }
    var bin = '', by = new Uint8Array(b.buffer);
    for (var z = 0; z < by.length; z += 8192) bin += String.fromCharCode.apply(null, by.subarray(z, z + 8192));
    return 'data:audio/wav;base64,' + btoa(bin);
  }
  function chime(remind) {
    if (ls(K_MUTE) === '1') return;
    var notes = remind ? [[784, 0]] : [[659, 0], [784, 0.38], [988, 0.76]], vol = remind ? 0.2 : 0.3, len = 1.6;
    var viaAudio = function () { try { var a = new Audio(wav(notes, vol, len)); a.volume = 1; var pr = a.play(); if (pr && pr.catch) pr.catch(function () {}); } catch (e) {} };
    try {
      var AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) { viaAudio(); return; }
      actx = actx || new AC();
      if (actx.state === 'suspended' && actx.resume) actx.resume();
      var t0 = actx.currentTime + 0.05;
      notes.forEach(function (nt) {
        [1, 2].forEach(function (h) {
          var o = actx.createOscillator(), g = actx.createGain(), st = t0 + nt[1];
          o.type = 'sine'; o.frequency.value = nt[0] * h;
          g.gain.setValueAtTime(0.0001, st);
          g.gain.exponentialRampToValueAtTime(vol / (h === 1 ? 1 : 4), st + 0.02);
          g.gain.exponentialRampToValueAtTime(0.0001, st + len);
          o.connect(g); g.connect(actx.destination);
          o.start(st); o.stop(st + len + 0.05);
        });
      });
      /* si la télé bloque ce mode de son, on rejoue avec un lecteur audio classique */
      setTimeout(function () { if (actx.state !== 'running') viaAudio(); }, 400);
    } catch (e) { viaAudio(); }
  }
  /* Prochaine prière après celle affichée (aujourd'hui, sinon le Fajr de demain) */
  function suivante(at) {
    try {
      for (var o = 0; o < 2; o++) {
        var t = dayTimes(o), ids = [0, 2, 3, 4, 5];
        for (var i = 0; i < ids.length; i++) if (t[ids[i]] > at + 60000) return FR[ids[i]] + ' \u00e0 ' + hm(t[ids[i]]);
      }
    } catch (e) {}
    return '';
  }
  var el = null, hideT = null;
  function show(idx, at, remind) {
    if (!document.body) return;
    if (!document.getElementById('kms-priere-css')) {
      var st = document.createElement('style'); st.id = 'kms-priere-css'; st.textContent = CSS; document.head.appendChild(st);
    }
    if (!el) {
      el = document.createElement('div');
      el.id = 'kms-priere';
      el.setAttribute('role', 'status');
    }
    var duree = remind ? 12000 : 20000, sv = remind || !loc ? '' : suivante(at), ville = loc && loc.city ? String(loc.city).replace(/[<>&]/g, '') : '';
    el.className = remind ? 'kp-rappel' : '';
    el.innerHTML = FOND + '<div class="kp-l"><div class="kp-m"><span class="kp-h"></span>' + MOSQUE + '</div>' +
      '<div class="kp-t"><div class="kp-a">' + (remind ? 'La pri\u00e8re est dans 10 minutes' : 'C\u2019est l\u2019heure de la pri\u00e8re') + '</div>' +
      '<div class="kp-n"><span class="kp-f">' + FR[idx] + '</span><span class="kp-r" lang="ar" dir="rtl">' + AR[idx] + '</span></div>' +
      '<div class="kp-s">' + (sv ? 'Prochaine pri\u00e8re : ' + sv : 'KMS Athan') + '</div></div>' +
      '<div class="kp-v"></div><div class="kp-d"><div class="kp-o">' + hm(at) + '</div><div class="kp-k">' + (ville || 'KMS Athan') + '</div></div></div>' +
      '<div class="kp-b"><i style="animation-duration:' + duree / 1000 + 's"></i></div>';
    if (el.parentNode !== document.body) document.body.appendChild(el);
    clearTimeout(hideT);
    setTimeout(function () { el.classList.add('on'); }, 60);
    hideT = setTimeout(function () {
      el.classList.remove('on');
      hideT = setTimeout(function () { if (el.parentNode) el.parentNode.removeChild(el); }, 900);
    }, duree);

    chime(remind);
  }

  function check() {
    if (ls(K_OFF) === '1' || !loc) return;
    var now = Date.now(), seen = ls(K_SEEN) || '';
    var list = [];
    [0, 1].forEach(function (o) {
      var t = dayTimes(o);
      [0, 2, 3, 4, 5].forEach(function (i) {
        list.push({ idx: i, at: t[i], ev: t[i], remind: false });
        list.push({ idx: i, at: t[i], ev: t[i] - 600000, remind: true });
      });
    });
    for (var i = 0; i < list.length; i++) {
      var e = list[i], key = (e.remind ? 'r' : 'n') + e.at;
      /* fenêtre de 5 minutes : si la télé était en veille plus longtemps, on n'affiche pas une vieille alerte */
      if (now >= e.ev && now - e.ev < 300000 && seen.indexOf(key) < 0) {
        ls(K_SEEN, (key + ',' + seen).slice(0, 400));
        show(e.idx, e.at, e.remind);
        return;
      }
    }
  }

  function report() {}
  window.KMSPriere = { show: function (idx, remind) { show(idx == null ? 2 : idx, Date.now() + (remind ? 600000 : 0), !!remind); }, check: check,
    off: function (v) { ls(K_OFF, v ? '1' : null); }, muet: function (v) { ls(K_MUTE, v ? '1' : null); }, times: function () { return loc ? dayTimes(0).map(hm) : null; } };
  if (!TIZEN_ONLY || (typeof window.tizen !== 'undefined' && window.tizen.application)) {
    locate();
    setInterval(locate, 6 * 3600000);
    setTimeout(check, 3000);
    setInterval(check, 15000);
    document.addEventListener('visibilitychange', function () { if (!document.hidden) setTimeout(check, 500); });
  }
})();
