/* KMS TV – lecteur : flux YouTube directs (DASH via Shaka, sinon HLS, sinon fichier simple) */
var Player = (function () {
  'use strict';
  var box = document.getElementById('player'), video = document.getElementById('video');
  var bar = document.getElementById('pbar'), spin = document.getElementById('pspin');
  var sk = null, cur = null, hideT = null, onClose = null, tickT = null;
  var sTo = null, sT = null, sN = 0, sL = 0;

  function esc(s) { return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;'); }
  function fmt(s) { s = Math.max(0, Math.floor(s || 0)); var h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60; return (h ? h + ':' + (m < 10 ? '0' : '') : '') + m + ':' + (x < 10 ? '0' : '') + x; }

  /* Fabrique un manifeste DASH à partir des formats séparés image / son (mp4) */
  function mpd(sd, dur) {
    var af = (sd.adaptiveFormats || []).filter(function (f) { return f.url && f.indexRange && f.initRange && /mp4/.test(f.mimeType); });
    var vids = af.filter(function (f) { return /^video\/mp4/.test(f.mimeType) && /avc1/.test(f.mimeType) && (f.height || 0) <= 1080; });
    var auds = af.filter(function (f) { return /^audio\/mp4/.test(f.mimeType); });
    var def = auds.filter(function (f) { return !f.audioTrack || f.audioTrack.audioIsDefault; });
    if (def.length) auds = def;
    if (!vids.length || !auds.length) return null;
    dur = dur || (+(af[0].approxDurationMs || 0) / 1000);
    function rep(f, isV) {
      var codecs = (/codecs="([^"]+)"/.exec(f.mimeType) || [])[1] || '';
      return '<Representation id="' + f.itag + '" bandwidth="' + (f.bitrate || 100000) + '" codecs="' + codecs + '"' +
        (isV ? ' width="' + f.width + '" height="' + f.height + '"' + (f.fps ? ' frameRate="' + f.fps + '"' : '') : ' audioSamplingRate="' + (f.audioSampleRate || 44100) + '"') + '>' +
        '<BaseURL>' + esc(f.url) + '</BaseURL><SegmentBase indexRange="' + f.indexRange.start + '-' + f.indexRange.end + '">' +
        '<Initialization range="' + f.initRange.start + '-' + f.initRange.end + '"/></SegmentBase></Representation>';
    }
    return '<?xml version="1.0" encoding="UTF-8"?><MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" minBufferTime="PT2S" ' +
      'profiles="urn:mpeg:dash:profile:isoff-on-demand:2011" mediaPresentationDuration="PT' + dur.toFixed(3) + 'S"><Period>' +
      '<AdaptationSet mimeType="video/mp4" subsegmentAlignment="true">' + vids.map(function (f) { return rep(f, true); }).join('') + '</AdaptationSet>' +
      '<AdaptationSet mimeType="audio/mp4" subsegmentAlignment="true">' + auds.map(function (f) { return rep(f, false); }).join('') + '</AdaptationSet>' +
      '</Period></MPD>';
  }

  /* ---------- Habillage : celui du lecteur Android (titre, boutons, barre fine, Suggestions) ---------- */
  bar.className = 'pbar off';
  bar.innerHTML = '<div class="ptop"><b id="pqual"></b><b id="pclk"></b></div><div class="pw" id="pw"><div class="ptitle" id="ptitle"></div><div class="pchan" id="pchan"></div>' +
    '<div class="pbt" id="p0"></div><div class="ptrack" id="ptr"><u id="pbuf"></u><i id="pfill"></i><b id="pdot"></b></div>' +
    '<div class="pr2"><div class="pbt" id="p1"></div><div class="ptime"><span id="pcur">0:00</span> / <span id="pdur">0:00</span></div></div>' +
    '<h2>Suggestions</h2><div class="strip" id="psug"></div></div>';
  function $(i) { return document.getElementById(i); }
  function pref(k, v) { try { if (v === undefined) return localStorage.getItem(k); localStorage.setItem(k, v); } catch (e) {} return null; }
  var ROWS = [[['play', 'Lecture'], ['prev', 'Précédente'], ['next', 'Suivante']], [['chan', 'Voir la chaîne'], ['hq', 'Qualité vidéo'], ['star', 'Favoris'], ['loop', 'Vidéo suivante automatique']]];
  var zone = 1, bi = [0, 0], sug = null, sf = 0, list = [], past = [], item = null, rep = null;   /* zones : 0 boutons du haut, 1 barre, 2 boutons du bas, 3 suggestions */
  function shown() { return !bar.classList.contains('off'); }
  function hideBar() { bar.classList.add('off'); zone = 1; }
  function showBar() {
    if (!shown()) { bi = [0, 0]; sf = 0; }
    bar.classList.remove('off'); draw(); clearTimeout(hideT);
    hideT = setTimeout(function () { if (!video.paused) hideBar(); }, zone === 3 ? 12000 : 5000);
  }
  function suite() { return pref('kmstv_suite') !== '0'; }
  function draw() {
    [0, 1].forEach(function (r) {
      $('p' + r).innerHTML = ROWS[r].map(function (b, i) {
        var n = b[0] === 'play' && !video.paused ? 'pause' : b[0], f = zone === r * 2 && bi[r] === i, on = item && ((b[0] === 'star' && App.isFav(item.id)) || (b[0] === 'loop' && suite()));
        return '<div class="pb' + (f ? ' f' : '') + (on ? ' on' : '') + '">' + App.img(n) + (f ? '<span>' + (n === 'pause' ? 'Pause' : b[1]) + '</span>' : '') + '</div>';
      }).join('');
    });
    $('ptr').classList.toggle('f', zone === 1);
    bar.classList.toggle('sg3', zone === 3);
    var c = $('psug').children, i; for (i = 0; i < c.length; i++) c[i].classList.toggle('f', zone === 3 && i === sf);
    $('psug').style.transform = 'translateX(' + (-sf * 430) + 'px)';
    for (i = Math.max(0, sf - 1); i < sf + 7; i++) App.load(c[i]);
  }
  function setSug(l) {
    sug = l; sf = 0;
    $('psug').innerHTML = l === null ? new Array(6).join('<div class="card ske"><div class="th"></div><div class="nf"></div></div>') : l.length ? l.slice(0, 25).map(App.card).join('') : '<div class="empty">Aucune suggestion</div>';
    if (sug && sug.length > 25) sug = sug.slice(0, 25);
    if (cur) draw();
  }
  function tick() {
    var d = video.duration && isFinite(video.duration) ? video.duration : (cur && cur.dur) || 0, t = sTo !== null ? sTo : video.currentTime;
    $('pcur').textContent = fmt(t);
    $('pdur').textContent = cur && cur.live ? 'DIRECT' : fmt(d);
    var pc = d ? Math.min(100, t / d * 100) : 0, bf = 0;
    try { if (d && video.buffered.length) bf = Math.min(100, video.buffered.end(video.buffered.length - 1) / d * 100); } catch (e) {}
    $('pfill').style.width = pc + '%'; $('pdot').style.left = pc + '%'; $('pbuf').style.width = bf + '%';
    $('pqual').textContent = video.videoHeight ? Math.round(video.videoHeight) + 'p' : '';
  }
  function stopAll() {
    clearInterval(tickT);
    try { video.pause(); } catch (e) {}
    if (sk) { try { sk.destroy(); } catch (e) {} sk = null; }
    video.removeAttribute('src'); try { video.load(); } catch (e) {}
  }

  /* ---------- Qualité ---------- */
  var QN = ['Automatique', '1080p', '720p', '480p', '360p'], QH = [0, 1080, 720, 480, 360];
  function qIdx() { return Math.max(0, QH.indexOf(+(pref('kmstv_q2') || 0))); }
  function applyQ() {
    if (!sk) return;
    var h = QH[qIdx()], best = null;
    try {
      if (!h) return sk.configure({ abr: { enabled: true } });
      sk.getVariantTracks().forEach(function (t) { if (!best || (t.height <= h ? best.height > h || t.height > best.height || (t.height === best.height && t.bandwidth > best.bandwidth) : best.height > h && t.height < best.height)) best = t; });
      if (best) { sk.configure({ abr: { enabled: false } }); sk.selectVariantTrack(best, true); }
    } catch (e) {}
  }

  /* Essais successifs : DASH (HD) -> HLS -> fichier simple 360p */
  function start(s, report) {
    var tries = [], me = cur;
    var m = s.sd && !s.live ? mpd(s.sd, s.dur) : null;
    if (m && window.shaka && shaka.Player.isBrowserSupported()) tries.push(['dash', m]);
    if (s.sd.hlsManifestUrl) tries.push(['hls', s.sd.hlsManifestUrl]);
    (s.sd.formats || []).filter(function (f) { return f.url; }).sort(function (a, b) { return (b.height || 0) - (a.height || 0); })
      .forEach(function (f) { tries.push(['mp4', f.url]); });
    var log = [];
    (function next(i) {
      if (cur !== me) return;
      if (i >= tries.length) { report('échec lecture', log.join(' | ')); return fail('Cette vidéo ne peut pas être lue pour le moment.'); }
      var t = tries[i];
      stopAll();
      function bad(why) { if (cur !== me) return; log.push(t[0] + ': ' + why); next(i + 1); }
      if (t[0] === 'dash') {
        sk = new shaka.Player();
        sk.attach(video).then(function () {
          sk.configure({ streaming: { bufferingGoal: 30, rebufferingGoal: 3 }, abr: { enabled: true, restrictions: { maxHeight: 1080 } } });
          sk.addEventListener('error', function (e) { if (cur === me && cur.mode === 'dash') { cur.mode = null; bad('err ' + (e.detail && e.detail.code)); } });
          if (cur !== me) return;
          cur.mode = 'dash';
          return sk.load('data:application/dash+xml;base64,' + btoa(unescape(encodeURIComponent(t[1]))));
        }).then(function () { return video.play(); }).then(function () { ok(t[0]); }, function (e) { if (cur === me && cur.mode === 'dash') { cur.mode = null; bad(e && (e.code || e.message || e.name)); } });
      } else {
        cur.mode = t[0];
        var done = false;
        video.onerror = function () { if (done) return; done = true; bad('code ' + (video.error && video.error.code)); };
        video.src = t[1];
        var p = video.play();
        if (p && p.then) p.then(function () { if (!done) { done = true; ok(t[0]); } }, function (e) { if (!done) { done = true; bad(e && e.name); } });
      }
    })(0);
    function ok(mode) {
      if (cur !== me) return;
      if (mode === 'dash') applyQ();
      try { var T = JSON.parse(localStorage.getItem('kmstv_t') || '{}'); if (!cur.live && T[cur.id] > 20) { video.currentTime = T[cur.id]; App.toast('Reprise là où tu t\u2019étais arrêté'); } } catch (e) {}
      spin.classList.remove('on'); video.onerror = null; report('lecture OK', mode + ' via ' + s.client); clearInterval(tickT); tickT = setInterval(tick, 500); showBar(); }
  }
  function fail(msg) { spin.classList.remove('on'); App.toast(msg); close(); }

  function open(it, l, closed, report, isBack) {
    if (cur) { savePos(); stopAll(); if (!isBack && item) past.push(item); } else past = [];
    onClose = closed; item = it; rep = report; if (l && l.length) list = l; sTo = null;
    cur = { id: it.id, dur: 0, live: !!it.live, mode: null };
    $('ptitle').textContent = it.title || '';
    $('pchan').textContent = [it.channel, it.views, it.ago].filter(Boolean).join(' \u2022 ');
    setSug(null); YT.related(it, function (r) { if (cur && item === it) setSug(r || []); });
    zone = 1; box.classList.remove('hidden'); spin.classList.add('on'); showBar(); tick();
    var me = cur;
    YT.streams(it.id, function (s, why) {
      if (cur !== me) return;
      if (!s) { report('pas de flux', why); return fail('Vidéo indisponible (' + (why || 'réseau') + ')'); }
      cur.dur = s.dur; cur.live = s.live;
      start(s, report);
    });
  }
  function savePos() {
    try {
      if (!cur || cur.live) return;
      var d = video.duration && isFinite(video.duration) ? video.duration : cur.dur, t = video.currentTime || 0;
      var P = JSON.parse(localStorage.getItem('kmstv_pos') || '{}'), T = JSON.parse(localStorage.getItem('kmstv_t') || '{}');
      if (d && t > 20 && t < d - 30) { P[cur.id] = Math.round(t / d * 100); T[cur.id] = Math.floor(t); } else { delete P[cur.id]; delete T[cur.id]; }
      var ks = Object.keys(T); if (ks.length > 80) ks.slice(0, ks.length - 80).forEach(function (k) { delete T[k]; delete P[k]; });
      localStorage.setItem('kmstv_pos', JSON.stringify(P)); localStorage.setItem('kmstv_t', JSON.stringify(T));
    } catch (e) {}
  }
  function close() {
    clearTimeout(hideT); clearTimeout(sT); sTo = null; savePos(); stopAll(); cur = null; item = null; hideBar(); box.classList.add('hidden'); spin.classList.remove('on');
    if (onClose) { var f = onClose; onClose = null; f(); }
  }
  /* Avance rapide : 10 s, puis 30 s et 60 s si on garde la touche appuyée ; la vidéo saute une fois la touche relâchée */
  function seek(dir) {
    if (!cur || cur.live) return showBar();
    var n = Date.now(); sN = n - sL < 450 ? sN + 1 : 0; sL = n;
    var d = video.duration && isFinite(video.duration) ? video.duration : cur.dur;
    sTo = Math.max(0, Math.min((d || 1e9) - 2, (sTo !== null ? sTo : video.currentTime || 0) + dir * (sN > 14 ? 60 : sN > 5 ? 30 : 10)));
    tick(); showBar(); clearTimeout(sT);
    sT = setTimeout(function () { if (cur && sTo !== null) { try { video.currentTime = sTo; } catch (e) {} } sTo = null; }, 400);
  }
  function toggle() { if (video.paused) video.play(); else video.pause(); showBar(); }
  function after() {
    var i = -1; list.forEach(function (x, k) { if (item && x.id === item.id) i = k; });
    return (i >= 0 && list[i + 1]) || (sug && sug[0]) || null;
  }
  function next() { var n = after(); if (n) App.play(n); else App.toast('Pas de vidéo suivante'); }
  function prev() {
    if (video.currentTime > 5 || !past.length) { try { video.currentTime = 0; } catch (e) {} tick(); return showBar(); }
    open(past.pop(), null, onClose, rep, true);
  }
  function act(n) {
    if (n === 'play') return toggle();
    if (n === 'prev') return prev();
    if (n === 'next') return next();
    if (n === 'chan') { var c = item.channel; close(); if (c) App.channel(c); return; }
    if (n === 'hq') App.choose('Qualité vidéo', QN, qIdx(), function (i) { setQ(i); });
    if (n === 'star') App.toggleFav(item);
    if (n === 'loop') { pref('kmstv_suite', suite() ? '0' : '1'); App.toast(suite() ? 'La vidéo suivante se lancera toute seule' : 'Arrêt à la fin de la vidéo'); }
    showBar();
  }
  function setQ(i) { pref('kmstv_q2', String(QH[i])); applyQ(); }

  video.addEventListener('waiting', function () { if (cur) spin.classList.add('on'); });
  video.addEventListener('playing', function () { spin.classList.remove('on'); if (shown()) showBar(); });
  video.addEventListener('pause', function () { if (cur && shown()) draw(); });
  video.addEventListener('ended', function () { if (!cur) return; var n = suite() && after(); if (n) App.play(n); else close(); });

  function key(k) {
    if (k === 'playpause') return toggle();
    if (k === 'play') { video.play(); return showBar(); }
    if (k === 'pause') { video.pause(); return showBar(); }
    if (k === 'rew') return seek(-1);
    if (k === 'ff') return seek(1);
    if (k === 'next') return next();
    if (k === 'prev') return prev();
    if (k === 'back') { if (shown() && !spin.classList.contains('on') && !video.paused) { if (zone === 3) { zone = 1; return showBar(); } return hideBar(); } return close(); }
    if (!shown()) {
      if (k === 'ok') { zone = 0; return toggle(); }
      zone = 1; if (k === 'left') return seek(-1); if (k === 'right') return seek(1);
      zone = k === 'down' ? 2 : 0; return showBar();
    }
    if (k === 'up') zone = Math.max(0, zone - 1);
    else if (k === 'down') { if (zone < 2 || (sug && sug.length)) zone = Math.min(3, zone + 1); }
    else if (zone === 1) { if (k === 'ok') return toggle(); return seek(k === 'left' ? -1 : 1); }
    else if (zone === 3) {
      if (k === 'ok') return App.play(sug[sf]);
      sf = Math.max(0, Math.min(sug.length - 1, sf + (k === 'left' ? -1 : 1)));
    } else {
      var r = zone / 2; if (k === 'ok') return act(ROWS[r][bi[r]][0]);
      bi[r] = Math.max(0, Math.min(ROWS[r].length - 1, bi[r] + (k === 'left' ? -1 : 1)));
    }
    showBar();
  }
  return { open: open, close: close, key: key, isOpen: function () { return !box.classList.contains('hidden'); }, QN: QN, qIdx: qIdx, qName: function () { return QN[qIdx()]; }, setQ: setQ };
})();
