/* KMS TV – interface reprise de KMS TV Android (menu à gauche, cartes, réglages, couleurs KMS) */
var App = (function () {
  'use strict';
  var root = document.getElementById('app');
  var PW = 430, COLS = 4;                                      /* pas horizontal d'une carte, colonnes d'une grille */
  var SEC = [
    { id: 'home', t: 'Accueil', ic: 'home' },
    { id: 'live', t: 'En direct', ic: 'live', q: 'en direct live' },
    { id: 'music', t: 'Musique', ic: 'music', q: 'clip officiel nouveauté' },
    { id: 'news', t: 'Actualités', ic: 'news', q: 'actualités journal' },
    { id: 'sport', t: 'Sport', ic: 'sport', q: 'résumé match football' },
    { id: 'game', t: 'Jeux vidéo', ic: 'game', q: 'jeu vidéo gameplay français' },
    { id: 'kids', t: 'Enfants', ic: 'kids', q: 'dessin animé complet en français' },
    { id: 'cook', t: 'Cuisine', ic: 'cook', q: 'recette facile' },
    { id: 'doc', t: 'Documentaires', ic: 'doc', q: 'documentaire complet français' },
    { id: 'fav', t: 'Favoris', ic: 'fav' },
    { id: 'hist', t: 'Historique', ic: 'hist' },
    { id: 'set', t: 'Réglages', ic: 'set' }
  ];
  function ls(k, v) { try { if (v === undefined) return JSON.parse(localStorage.getItem(k) || 'null'); localStorage.setItem(k, JSON.stringify(v)); } catch (e) { return null; } }
  function esc(s) { return String(s || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;'); }
  function $(s, r) { return (r || document).querySelector(s); }
  function img(n) { return '<var class="ic" style="-webkit-mask-image:url(' + IC[n] + ')"></var>'; }

  /* ---------- Rapport technique : ce qui marche sur la télé, sans titres ni recherches ---------- */
  var LOG = { v: (window.KMSBoot && KMSBoot.running) || '1.3.0', steps: [] };
  function report(k, v) {
    LOG.steps.push([new Date().toISOString().slice(11, 19), k, String(v || '').slice(0, 600)]);
    if (LOG.steps.length > 40) LOG.steps.shift();
    try {
      var x = new XMLHttpRequest();
      x.open('POST', 'https://vmhznuivhwwfphmypsic.supabase.co/functions/v1/kms-sauvegarde', true);
      x.setRequestHeader('Content-Type', 'application/json');
      x.send(JSON.stringify({ id: '5f2c1e8a9b7d4c3e6a1f0b2d8e9c7a6b5d4e3f2a1b0c9d8e7f6a5b4c3d2e1f0a', kind: 'kmstv2-diag',
        data: btoa(unescape(encodeURIComponent(JSON.stringify(LOG)))) }));
    } catch (e) {}
  }
  var toastT = null;
  function toast(m) { var t = document.getElementById('toast'); t.textContent = m; t.classList.add('on'); clearTimeout(toastT); toastT = setTimeout(function () { t.classList.remove('on'); }, 3500); }

  /* ---------- Cartes : celles de la version Android ---------- */
  function card(it) {
    var prog = (ls('kmstv_pos') || {})[it.id];
    var meta = [it.channel, it.views, it.ago].filter(Boolean).map(esc).join(' \u2022 ');
    return '<div class="card"><div class="th" data-bg="' + esc(it.thumb) + '">' +
      (it.len ? '<span class="du' + (it.live ? ' live' : '') + '">' + esc(it.len) + '</span>' : '') +
      (prog ? '<span class="pr"><i style="width:' + prog + '%"></i></span>' : '') +
      '</div><div class="nf"><div class="t">' + esc(it.title) + '</div><div class="c">' + meta + '</div></div></div>';
  }
  /* les images ne sont chargées que près de la zone affichée : la télé reste fluide */
  function load(el) { if (!el) return; var a = el.querySelectorAll('[data-bg]'); for (var i = 0; i < a.length; i++) { a[i].style.backgroundImage = 'url(' + a[i].getAttribute('data-bg') + ')'; a[i].removeAttribute('data-bg'); } }

  function slim(it) { return { id: it.id, title: it.title, channel: it.channel, len: it.len, thumb: it.thumb, live: it.live, views: it.views, ago: it.ago }; }
  function history() { return ls('kmstv_hist') || []; }
  function favs() { return ls('kmstv_fav') || []; }
  function isFav(id) { return favs().some(function (x) { return x.id === id; }); }
  function toggleFav(it) {
    var f = favs(), on = isFav(it.id);
    f = f.filter(function (x) { return x.id !== it.id; }); if (!on) f.unshift(slim(it));
    ls('kmstv_fav', f.slice(0, 200)); toast(on ? 'Retirée des Favoris' : 'Ajoutée aux Favoris'); return !on;
  }
  function play(it, list) {
    var h = history().filter(function (x) { return x.id !== it.id; });
    h.unshift(slim(it)); ls('kmstv_hist', h.slice(0, 60));
    report('ouverture', it.id);
    Player.open(it, list || [], function () { build(true); }, report);
  }

  /* ---------- Structure fixe : menu, barre du haut, contenu ---------- */
  root.innerHTML = '<div class="stage" id="stage"></div><div class="menu" id="menu"><div class="mc"><div class="mi" id="mi">' + SEC.map(function (s) {
    return '<div class="it">' + img(s.ic) + '<span>' + s.t + '</span></div>';
  }).join('') + '</div></div></div>' +
    '<div class="top" id="top"><div class="sb" id="sb">' + img('search') + '<span>Rechercher</span></div>' +
    '<div class="tt" id="tt"></div><div class="ck"><b id="hh"></b><i id="dd"></i></div><img class="lg" src="logo.png" alt=""></div><div id="dlg" class="dlg"></div>';
  var stage = $('#stage'), items = $('#mi').children;
  function clock() {
    var d = new Date(), J = ['dim.', 'lun.', 'mar.', 'mer.', 'jeu.', 'ven.', 'sam.'], M = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.'];
    var h = (d.getHours() < 10 ? '0' : '') + d.getHours() + ':' + (d.getMinutes() < 10 ? '0' : '') + d.getMinutes();
    $('#hh').textContent = h; $('#dd').textContent = J[d.getDay()] + ' ' + d.getDate() + ' ' + M[d.getMonth()];
    var p = document.getElementById('pclk'); if (p) p.textContent = h;
  }

  var view = 'home', zone = 'content', back = 'content', mi = 0, mT = null;
  var rows = [], fr = 0, grid = null, gf = 0, title = '';

  /* ---------- Rangées de l'accueil ---------- */
  function homeInit() {
    var recent = (ls('kmstv_q') || []).slice(0, 2).map(function (q) { return { t: 'Pour vous : ' + q, q: q }; });
    var hist = history();
    rows = (hist.length ? [{ t: 'Reprendre', items: hist.slice(0, 15) }] : []).concat(recent, SEC.filter(function (s) { return s.q && s.id !== 'live'; }).map(function (s) { return { t: s.t, q: s.q }; }))
      .map(function (r) { return { t: r.t, q: r.q, items: r.items || null, f: 0 }; });
    fr = 0; grid = null;
    var mine = rows;
    mine.forEach(function (r) {
      if (!r.q) return;
      YT.search(r.q, function (list, st) { r.items = list || []; r.cont = list && list.cont; if (!list) r.err = st; if (rows === mine && view === 'home') fillRow(mine.indexOf(r)); });
    });
  }
  function rowInner(r) {
    if (r.items === null) return '<div class="strip">' + new Array(6).join('<div class="card ske"><div class="th"></div><div class="nf"></div></div>') + '</div>';
    if (r.err !== undefined) return '<div class="empty">Pas de connexion (code ' + r.err + ')</div>';
    if (!r.items.length) return '<div class="empty">Aucune vidéo</div>';
    return '<div class="strip">' + r.items.map(card).join('') + '</div>';
  }
  function fillRow(i) { var el = $('#rows'); el = el && el.children[i]; if (!el) return; el.innerHTML = '<h2>' + esc(rows[i].t) + '</h2>' + rowInner(rows[i]); upd(); }

  /* ---------- Grilles : rubriques, favoris, historique, chaîne ---------- */
  function gridInit(q, list) {
    gf = 0; rows = [];
    if (list) { grid = { items: list }; return; }
    var g = grid = { items: null, cont: null, q: q };
    YT.search(q, function (l, st) { g.items = l || []; g.cont = l && l.cont; if (!l) g.err = st; if (grid === g) build(true); });
  }
  function gridHtml() {
    if (grid.items === null) return '<div class="grid" id="grid">' + new Array(9).join('<div class="card ske"><div class="th"></div><div class="nf"></div></div>') + '</div>';
    if (grid.err !== undefined) return '<div class="msg">Pas de connexion à YouTube (code ' + grid.err + ')</div>';
    if (!grid.items.length) return '<div class="msg">' + (view === 'hist' ? 'Les vidéos que tu regardes apparaîtront ici.' : view === 'fav' ? 'Appuie sur l\u2019étoile pendant une vidéo pour la garder ici.' : 'Aucune vidéo') + '</div>';
    return '<div class="grid" id="grid">' + grid.items.map(card).join('') + '</div>';
  }
  function more() {
    var g = grid; if (!g || g.busy || !g.cont || !g.items) return; g.busy = true;
    YT.search(null, function (l) {
      g.busy = false; if (!l || !l.length) { g.cont = null; return; } g.cont = l.cont; g.items = g.items.concat(l);
      var e = $('#grid'); if (e && grid === g) { e.insertAdjacentHTML('beforeend', l.map(card).join('')); upd(); }
    }, g.cont);
  }

  /* ---------- Réglages ---------- */
  function onoff(k) { try { return localStorage.getItem(k) !== '1'; } catch (e) { return true; } }
  var SETS = [
    { ic: 'bell', t: 'Bandeau de prière', v: function () { return onoff('kms_priere_off') ? 'Activé' : 'Désactivé'; }, go: function () { choose('Bandeau de prière', ['Activé', 'Désactivé'], onoff('kms_priere_off') ? 0 : 1, function (i) { KMSPriere.off(i === 1); }); } },
    { ic: 'sound', t: 'Son du bandeau', v: function () { return onoff('kms_priere_muet') ? 'Activé' : 'Désactivé'; }, go: function () { choose('Son du bandeau', ['Activé', 'Désactivé'], onoff('kms_priere_muet') ? 0 : 1, function (i) { KMSPriere.muet(i === 1); }); } },
    { ic: 'hq', t: 'Qualité vidéo', v: function () { return Player.qName(); }, go: function () { choose('Qualité vidéo', Player.QN, Player.qIdx(), function (i) { Player.setQ(i); }); } },
    { ic: 'loop', t: 'Vidéo suivante', v: function () { return ls('kmstv_suite') === 0 ? 'Désactivée' : 'Automatique'; }, go: function () { choose('Lire la vidéo suivante', ['Automatique', 'Désactivée'], ls('kmstv_suite') === 0 ? 1 : 0, function (i) { ls('kmstv_suite', i ? 0 : 1); }); } },
    { ic: 'trash', t: 'Effacer l\u2019historique', v: function () { return history().length + ' vidéo' + (history().length > 1 ? 's' : ''); }, go: function () { choose('Effacer l\u2019historique ?', ['Annuler', 'Effacer'], 0, function (i) { if (i) { ls('kmstv_hist', []); ls('kmstv_pos', {}); ls('kmstv_t', {}); toast('Historique effacé'); } }); } },
    { ic: 'search', t: 'Effacer les recherches', v: function () { var n = (ls('kmstv_q') || []).length; return n + ' recherche' + (n > 1 ? 's' : ''); }, go: function () { choose('Effacer les recherches ?', ['Annuler', 'Effacer'], 0, function (i) { if (i) { ls('kmstv_q', []); toast('Recherches effacées'); } }); } },
    { ic: 'info', t: 'À propos', v: function () { return 'Version ' + LOG.v; }, go: function () { choose('KMS TV ' + LOG.v, ['Ahmed El Farissi', 'www.kmsgen.com', 'contact@kmsgen.com', 'Icônes : SmartTube, licence MIT'], -1, function () {}); } }
  ];
  var sfx = 0;
  function setHtml() { return '<div class="sets" id="sets">' + SETS.map(function (s) { return '<div class="sc">' + img(s.ic) + '<b>' + s.t + '</b><i>' + esc(s.v()) + '</i></div>'; }).join('') + '</div>'; }

  /* ---------- Panneau de choix à droite, comme sur Android ---------- */
  var D = null;
  function choose(t, opts, cur, cb) {
    D = { n: opts.length, f: Math.max(0, cur), cb: cb, z: Player.isOpen() }; var el = $('#dlg');
    el.innerHTML = '<h3>' + esc(t) + '</h3>' + opts.map(function (o, i) { return '<div class="op' + (i === cur ? ' on' : '') + '">' + (cur >= 0 ? '<u></u>' : '') + '<span>' + esc(o) + '</span></div>'; }).join('');
    el.classList.add('on'); dlgF();
  }
  function dlgF() { var a = $('#dlg').querySelectorAll('.op'); for (var i = 0; i < a.length; i++) a[i].classList.toggle('f', i === D.f); }
  function dlgKey(k) {
    if (k === 'up') D.f = Math.max(0, D.f - 1); else if (k === 'down') D.f = Math.min(D.n - 1, D.f + 1);
    else if (k === 'ok' || k === 'back' || k === 'left') { var d = D; D = null; $('#dlg').classList.remove('on'); if (k === 'ok') d.cb(d.f); if (!d.z) build(true); return; }
    dlgF();
  }

  /* ---------- Recherche : champ en haut, clavier, suggestions, résultats ---------- */
  var KEYS = 'abcdefghijklmnopqrstuvwxyz0123456789'.split('').concat(['ESPACE', '⌫', 'EFFACER']);
  var KC = 6, sq = '', sugg = [], sz = 'kbd', kf = 0, sf = 0, res = null, sugT = null, resT = null;
  function sList() { return (sq ? sugg : (ls('kmstv_q') || [])).slice(0, 6); }
  function searchHtml() {
    return '<div class="sv"><div class="field">' + (sq ? esc(sq) : '<em>Rechercher</em>') + '<s></s></div><div class="skb"><div class="kbd" id="kbd">' +
      KEYS.map(function (k, i) { return '<div class="key' + (i >= 36 ? ' w' : '') + '">' + esc(k) + '</div>'; }).join('') + '</div><div class="sgs" id="sgs">' + sgHtml() + '</div></div>' +
      '<div class="row sr" id="sr">' + srHtml() + '</div></div>';
  }
  function sgHtml() { return sList().map(function (s) { return '<div class="sg">' + img(sq ? 'search' : 'hist') + '<span>' + esc(s) + '</span></div>'; }).join(''); }
  function srHtml() { return res ? '<h2>Résultats pour \u00ab ' + esc(res.q) + ' \u00bb</h2>' + rowInner(res) : ''; }
  function sUpd(all) { var e = $('#sgs'); if (e) e.innerHTML = sgHtml(); e = $('.field'); if (e) e.innerHTML = (sq ? esc(sq) : '<em>Rechercher</em>') + '<s></s>'; if (all && $('#sr')) $('#sr').innerHTML = srHtml(); if (view === 'search') upd(); }
  function typed() {
    clearTimeout(sugT); clearTimeout(resT); if (!sq) { sugg = []; return; }
    sugT = setTimeout(suggest, 250); resT = setTimeout(function () { runSearch(sq); }, 900);
  }
  function suggest() {
    var q = sq, x = new XMLHttpRequest();
    try {
      x.open('GET', 'https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&hl=fr&gl=be&q=' + encodeURIComponent(q), true);
      x.onload = function () {
        if (q !== sq) return;
        var m = /\((\[.*\])\)\s*$/.exec(x.responseText), a = [];
        try { a = JSON.parse(m ? m[1] : x.responseText)[1].map(function (e) { return e[0]; }); } catch (e) {}
        sugg = a; sUpd();
      };
      x.send();
    } catch (e) {}
  }
  /* une recherche n'est retenue que si on choisit une suggestion ou une vidéo, pas à chaque lettre tapée */
  function keep(q) { var h = (ls('kmstv_q') || []).filter(function (x) { return x !== q; }); h.unshift(q); ls('kmstv_q', h.slice(0, 7)); }
  function runSearch(q) {
    q = String(q || '').trim(); if (!q) return;
    var r = res = { items: null, q: q, f: 0 }; sUpd(true);
    YT.search(q, function (list, st) {
      if (res !== r) return;
      if (!list) { r.items = []; r.err = st; report('recherche erreur', st); } else { r.items = list; r.cont = list.cont; report('recherche', list.length + ' vidéos'); }
      sUpd(true);
    });
  }

  /* ---------- Affichage : la page est créée une fois, puis seul le choix se déplace (animations fluides) ---------- */
  function build(keep) {
    var s = SEC.filter(function (x) { return x.id === view; })[0];
    if (view === 'hist') { grid = { items: history() }; rows = []; } else if (view === 'fav') { grid = { items: favs() }; rows = []; }
    if (view === 'home' && keep && rows[0] && rows[0].t === 'Reprendre') rows[0].items = history().slice(0, 15);
    if (grid && grid.items) gf = Math.max(0, Math.min(gf, grid.items.length - 1));
    $('#tt').textContent = view === 'chan' ? title : s && view !== 'home' ? s.t : '';
    stage.innerHTML = view === 'search' ? searchHtml() : view === 'set' ? setHtml() :
      view === 'home' ? '<div class="rows" id="rows">' + rows.map(function (r) { return '<div class="row"><h2>' + esc(r.t) + '</h2>' + rowInner(r) + '</div>'; }).join('') + '</div>' : gridHtml();
    upd();
  }
  function setF(list, i) { for (var j = 0; j < list.length; j++) list[j].classList.toggle('f', j === i); }
  function strip(el, f) { var s = el.querySelector('.strip'); if (s) { s.style.transform = 'translateX(' + (-f * PW) + 'px)'; for (var j = Math.max(0, f - 1); j < f + 7; j++) load(s.children[j]); } return s ? s.children : []; }
  function upd() {
    var c = zone === 'content';
    root.className = (zone === 'menu' || (zone === 'top' && back === 'menu') ? 'open' : '') + (view === 'search' ? ' vs' : '');
    for (var i = 0; i < items.length; i++) { items[i].classList.toggle('on', i === mi); items[i].classList.toggle('f', zone === 'menu' && i === mi); }
    $('#mi').style.transform = 'translateY(' + (-Math.max(0, mi - 8) * 84) + 'px)';
    $('#sb').classList.toggle('f', zone === 'top');
    var down = 0;
    if (view === 'home') {
      var rw = $('#rows'), k = rw.children; down = c && fr > 0;
      for (i = 0; i < k.length; i++) { var on = i === fr; k[i].classList.toggle('on', c && on); if (Math.abs(i - fr) < 3) setF(strip(k[i], rows[i].f), c && on ? rows[i].f : -1); }
      if (k[fr]) rw.style.transform = 'translateY(' + (-k[fr].offsetTop) + 'px)';
    } else if (view === 'search') {
      setF($('#kbd').children, c && sz === 'kbd' ? kf : -1); setF($('#sgs').children, c && sz === 'sugg' ? sf : -1);
      if (res) { setF(strip($('#sr'), res.f), c && sz === 'res' ? res.f : -1); $('#sr').classList.toggle('on', c && sz === 'res'); }
      $('.sv').style.transform = 'translateY(' + (c && sz === 'res' ? -360 : 0) + 'px)';
    } else if (view === 'set') setF($('#sets').children, c ? sfx : -1);
    else {
      var g = $('#grid'); if (g) {
        var r = Math.floor(gf / COLS); down = c && r > 0; setF(g.children, c && grid.items ? gf : -1);
        g.style.transform = 'translateY(' + (-r * 426) + 'px)';
        for (i = Math.max(0, r - 1) * COLS; i < (r + 4) * COLS; i++) load(g.children[i]);
        if (grid.items && gf >= grid.items.length - COLS * 2) more();
      }
    }
    $('#top').classList.toggle('up', !!down);
  }
  function go(id, z) {
    view = id; zone = z || 'content'; for (var i = 0; i < SEC.length; i++) if (SEC[i].id === id) mi = i;
    var s = SEC[mi]; grid = null;
    if (id === 'home') homeInit(); else if (id === 'search') { sz = 'kbd'; } else if (id === 'set') sfx = 0; else if (s.id === id && s.q) gridInit(s.q); else { gf = 0; }
    build();
  }
  function channel(name) { view = 'chan'; title = name; zone = 'content'; gridInit(name); build(); }

  /* ---------- Télécommande ---------- */
  function toMenu() { zone = 'menu'; upd(); }
  function keyMenu(k) {
    if (k === 'up' && mi === 0) { back = 'menu'; zone = 'top'; return upd(); }
    if (k === 'up' || k === 'down') {
      mi = Math.max(0, Math.min(SEC.length - 1, mi + (k === 'up' ? -1 : 1))); upd();
      clearTimeout(mT); mT = setTimeout(function () { if (zone === 'menu' && SEC[mi].id !== view) go(SEC[mi].id, 'menu'); }, 350);
      return;
    }
    if (k === 'right' || k === 'ok') { clearTimeout(mT); if (SEC[mi].id !== view) return go(SEC[mi].id); zone = 'content'; return upd(); }
    if (k === 'back') { if (view !== 'home') return go('home', 'menu'); try { tizen.application.getCurrentApplication().exit(); } catch (e) {} }
  }
  function keyTop(k) {
    if (k === 'ok') { sq = ''; sugg = []; res = null; kf = 0; return go('search'); }
    if (k === 'down' || k === 'back') { zone = back; upd(); } else if (k === 'left') toMenu();
  }
  function up() { back = 'content'; zone = 'top'; upd(); }
  function keyContent(k) {
    if (view === 'search') return keySearch(k);
    if (k === 'back') { if (view === 'chan') return go('home'); return toMenu(); }
    if (view === 'home') {
      var r = rows[fr], n = r && r.items ? r.items.length : 0; if (!r) return toMenu();
      if (k === 'up') { if (!fr) return up(); fr--; } else if (k === 'down') fr = Math.min(rows.length - 1, fr + 1);
      else if (k === 'left') { if (!r.f) return toMenu(); r.f--; } else if (k === 'right') r.f = Math.min(Math.max(0, n - 1), r.f + 1);
      else if (k === 'ok' && n) return play(r.items[r.f], r.items);
      return upd();
    }
    if (view === 'set') {
      if (k === 'left') { if (sfx % 5 === 0) return toMenu(); sfx--; } else if (k === 'right') sfx = Math.min(SETS.length - 1, sfx + 1);
      else if (k === 'up') { if (sfx < 5) return up(); sfx -= 5; } else if (k === 'down') sfx = Math.min(SETS.length - 1, sfx + 5); else if (k === 'ok') return SETS[sfx].go();
      return upd();
    }
    var m = grid && grid.items ? grid.items.length : 0;
    if (k === 'up') { if (gf < COLS) return up(); gf -= COLS; } else if (k === 'down') { if (m) gf = Math.min(m - 1, gf + COLS); }
    else if (k === 'left') { if (gf % COLS === 0) return toMenu(); gf--; } else if (k === 'right') { if (m) gf = Math.min(m - 1, gf + 1); }
    else if (k === 'ok' && m) return play(grid.items[gf], grid.items);
    upd();
  }
  function keySearch(k) {
    var n = res && res.items ? res.items.length : 0;
    if (k === 'back') { if (sz === 'res') { sz = 'kbd'; return upd(); } return go('home'); }
    if (sz === 'kbd') {
      var r = Math.floor(kf / KC), c = kf % KC;
      if (k === 'left') { if (kf > 36 || (kf < 36 && c > 0)) kf--; else return toMenu(); }
      else if (k === 'right') { if (kf >= 36 ? kf < 38 : c < KC - 1) kf++; else if (sList().length) { sz = 'sugg'; sf = 0; } }
      else if (k === 'up') { if (kf >= 36) kf = 30 + (kf - 36) * 2; else if (r > 0) kf -= KC; }
      else if (k === 'down') { if (kf >= 36) { if (n) sz = 'res'; } else if (r < 5) kf += KC; else kf = 36 + Math.min(2, Math.floor(c / 2)); }
      else if (k === 'ok') {
        var key = KEYS[kf];
        if (key === 'ESPACE') sq += ' '; else if (key === '⌫') sq = sq.slice(0, -1); else if (key === 'EFFACER') { sq = ''; res = null; } else sq += key;
        typed(); return sUpd(key === 'EFFACER');
      }
    } else if (sz === 'sugg') {
      var l = sList();
      if (k === 'left') sz = 'kbd'; else if (k === 'up') sf = Math.max(0, sf - 1);
      else if (k === 'down') { if (sf < l.length - 1) sf++; else if (n) sz = 'res'; }
      else if (k === 'ok' && l[sf]) { sq = l[sf]; clearTimeout(resT); clearTimeout(sugT); keep(sq); runSearch(sq); suggest(); return; }
    } else {
      if (k === 'up') sz = 'kbd'; else if (k === 'left') { if (!res.f) return toMenu(); res.f--; }
      else if (k === 'right') res.f = Math.min(n - 1, res.f + 1); else if (k === 'ok' && n) { keep(res.q); return play(res.items[res.f], res.items); }
    }
    upd();
  }
  var KM = { 37: 'left', 38: 'up', 39: 'right', 40: 'down', 13: 'ok', 10009: 'back', 8: 'back', 27: 'back',
    10252: 'playpause', 415: 'play', 19: 'pause', 412: 'rew', 417: 'ff', 413: 'back', 10232: 'prev', 10233: 'next' };
  try { ['MediaPlayPause', 'MediaPlay', 'MediaPause', 'MediaRewind', 'MediaFastForward', 'MediaStop', 'MediaTrackPrevious', 'MediaTrackNext'].forEach(function (n) { try { tizen.tvinputdevice.registerKey(n); } catch (e2) {} }); } catch (e) {}
  document.addEventListener('keydown', function (e) {
    var k = KM[e.keyCode]; if (!k) return;
    e.preventDefault();
    if (D) return dlgKey(k);
    if (Player.isOpen()) return Player.key(k);
    if (zone === 'menu') keyMenu(k); else if (zone === 'top') keyTop(k); else keyContent(k);
  });
  document.addEventListener('visibilitychange', function () { if (document.hidden && Player.isOpen()) Player.close(); });

  clock(); setInterval(clock, 5000);
  report('démarrage', navigator.userAgent);
  go('home', 'menu');
  /* ---------- Test automatique, une fois par version : accueil, lien vidéo, début du fichier ---------- */
  function selfTest() {
    if (ls('kmstv_test') === LOG.v) return;
    var rs = rows.filter(function (r) { return r.q; });
    report('accueil', rs.map(function (r) { return (r.items === null ? 'attente' : r.err !== undefined ? 'err' + r.err : r.items.length); }).join(', '));
    var it = null; rs.forEach(function (r) { (r.items || []).forEach(function (x) { if (!it && !x.live) it = x; }); });
    if (!it) return;
    ls('kmstv_test', LOG.v);
    YT.streams(it.id, function (s, why) {
      if (!s) return report('test flux', it.id + ' refusé : ' + why);
      var f = (s.sd.adaptiveFormats || []).concat(s.sd.formats || []).filter(function (x) { return x.url; });
      report('test flux', it.id + ' ' + s.client + ' formats=' + f.length + ' hls=' + !!s.sd.hlsManifestUrl);
    });
  }
  setTimeout(selfTest, 12000);
  if (window.KMSBoot) KMSBoot.ready();
  return { toast: toast, play: play, channel: channel, choose: choose, img: img, isFav: isFav, toggleFav: toggleFav, card: card, load: load };
})();
