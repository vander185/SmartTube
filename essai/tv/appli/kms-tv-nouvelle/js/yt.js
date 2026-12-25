/* KMS TV – accès direct à YouTube (recherche et flux vidéo), sans pub et sans service caché */
var YT = (function () {
  'use strict';
  var BASE = 'https://www.youtube.com/youtubei/v1/';
  var WEB = { clientName: 'WEB', clientVersion: '2.20251215.01.00', hl: 'fr', gl: 'BE' };
  /* Clients essayés pour obtenir les flux, dans l'ordre (ceux qui donnent des liens directs) */
  var CLIENTS = [
    { id: 28, c: { clientName: 'ANDROID_VR', clientVersion: '1.62.27', deviceMake: 'Oculus', deviceModel: 'Quest 3', androidSdkVersion: 32, osName: 'Android', osVersion: '12L', hl: 'fr', gl: 'BE' } },
    { id: 5, c: { clientName: 'IOS', clientVersion: '20.10.4', deviceMake: 'Apple', deviceModel: 'iPhone16,2', osName: 'iPhone', osVersion: '18.3.2.22D82', hl: 'fr', gl: 'BE' } },
    { id: 85, c: { clientName: 'TVHTML5_SIMPLY_EMBEDDED_PLAYER', clientVersion: '2.0', hl: 'fr', gl: 'BE' }, embed: true }
  ];

  function post(path, body, hdr, done) {
    var x = new XMLHttpRequest();
    try {
      x.open('POST', BASE + path + '?prettyPrint=false', true);
      x.timeout = 20000;
      x.setRequestHeader('Content-Type', 'application/json');
      if (hdr) for (var k in hdr) { if (k !== '__plain') { try { x.setRequestHeader(k, hdr[k]); } catch (e) {} } }
      x.onload = function () { var j = null; try { j = JSON.parse(x.responseText); } catch (e) {} done(x.status === 200 ? j : null, x.status, j); };
      x.onerror = function () {
        /* certaines télés refusent l'en-tête JSON : on réessaie en texte simple */
        if (!hdr || !hdr.__plain) { var h2 = {}; for (var k2 in (hdr || {})) h2[k2] = hdr[k2]; h2.__plain = 1; return postPlain(path, body, h2, done); }
        done(null, 0);
      };
      x.ontimeout = function () { done(null, -1); };
      x.send(JSON.stringify(body));
    } catch (e) { done(null, -2); }
  }
  function postPlain(path, body, hdr, done) {
    var x = new XMLHttpRequest();
    try {
      x.open('POST', BASE + path + '?prettyPrint=false', true); x.timeout = 20000;
      x.setRequestHeader('Content-Type', 'text/plain;charset=UTF-8');
      x.onload = function () { var j = null; try { j = JSON.parse(x.responseText); } catch (e) {} done(x.status === 200 ? j : null, x.status, j); };
      x.onerror = function () { done(null, 0); }; x.ontimeout = function () { done(null, -1); };
      x.send(JSON.stringify(body));
    } catch (e) { done(null, -2); }
  }
  function txt(o) { if (!o) return ''; if (o.simpleText) return o.simpleText; if (o.runs) return o.runs.map(function (r) { return r.text; }).join(''); return ''; }

  /* Parcourt une réponse et récupère toutes les vidéos (videoRenderer et variantes) */
  function collect(node, out, seen) {
    if (!node || typeof node !== 'object') return;
    if (Array.isArray(node)) { for (var i = 0; i < node.length; i++) collect(node[i], out, seen); return; }
    var v = node.videoRenderer || node.gridVideoRenderer || node.compactVideoRenderer;
    if (v && v.videoId && !seen[v.videoId]) {
      seen[v.videoId] = 1;
      var th = v.thumbnail && v.thumbnail.thumbnails || [];
      var len = txt(v.lengthText);
      var live = !len && JSON.stringify(v.badges || v.thumbnailOverlays || '').indexOf('LIVE') >= 0;
      out.push({ id: v.videoId, title: txt(v.title), channel: txt(v.ownerText || v.longBylineText || v.shortBylineText),
        len: len || (live ? 'EN DIRECT' : ''), views: txt(v.shortViewCountText || v.viewCountText), ago: txt(v.publishedTimeText),
        thumb: 'https://i.ytimg.com/vi/' + v.videoId + '/mqdefault.jpg', live: live });
      return;
    }
    if (node.continuationItemRenderer) { var t = node.continuationItemRenderer.continuationEndpoint; if (t && t.continuationCommand) out.cont = t.continuationCommand.token; }
    for (var k in node) if (k !== 'thumbnail') collect(node[k], out, seen);
  }

  function search(q, cb, cont) {
    var body = { context: { client: WEB } };
    if (cont) body.continuation = cont; else body.query = q;
    post('search', body, null, function (j, st) {
      if (!j) return cb(null, st);
      var out = []; out.cont = null; collect(j, out, {});
      cb(out);
    });
  }

  /* Vidéos proposées à côté d'une vidéo (« Suggestions ») ; format récent de YouTube compris */
  function lockups(node, out, seen) {
    if (!node || typeof node !== 'object') return;
    if (Array.isArray(node)) { for (var i = 0; i < node.length; i++) lockups(node[i], out, seen); return; }
    var v = node.lockupViewModel;
    if (v) {
      if (v.contentType !== 'LOCKUP_CONTENT_TYPE_VIDEO' || !v.contentId || seen[v.contentId]) return;
      seen[v.contentId] = 1;
      var m = (v.metadata || {}).lockupMetadataViewModel || {}, parts = [], rows = (((m.metadata || {}).contentMetadataViewModel || {}).metadataRows) || [];
      rows.forEach(function (r) { (r.metadataParts || []).forEach(function (p) { if (p.text && p.text.content) parts.push(p.text.content); }); });
      var b = /"text":"(\d+(?::\d\d)+)"/.exec(JSON.stringify(v.contentImage || '')), live = !b && JSON.stringify(v.contentImage || '').indexOf('BADGE_STYLE_LIVE') >= 0;
      out.push({ id: v.contentId, title: (m.title || {}).content || '', channel: parts[0] || '', views: parts[1] || '', ago: parts[2] || '', len: b ? b[1] : live ? 'EN DIRECT' : '',
        thumb: 'https://i.ytimg.com/vi/' + v.contentId + '/mqdefault.jpg', live: live });
      return;
    }
    for (var k in node) lockups(node[k], out, seen);
  }
  function related(it, cb) {
    post('next', { context: { client: WEB }, videoId: it.id }, null, function (j) {
      var out = [], seen = {}; seen[it.id] = 1;
      if (j) { var z = ((j.contents || {}).twoColumnWatchNextResults || {}).secondaryResults || j; collect(z, out, seen); lockups(z, out, seen); }
      if (out.length > 2) return cb(out);
      search(it.channel || it.title, function (l) { cb((l || []).filter(function (x) { return x.id !== it.id; })); });
    });
  }

  /* Flux d'une vidéo : essaie les clients un par un */
  function streams(id, cb) {
    var tried = [];
    (function next(i) {
      if (i >= CLIENTS.length) return cb(null, tried.join(' | '));
      var C = CLIENTS[i], body = { context: { client: C.c }, videoId: id, contentCheckOk: true, racyCheckOk: true };
      if (C.embed) body.context.thirdParty = { embedUrl: 'https://www.youtube.com/' };
      post('player', body, { 'X-YouTube-Client-Name': String(C.id), 'X-YouTube-Client-Version': C.c.clientVersion }, function (j, st, raw) {
        var ps = (j || raw || {}).playabilityStatus || {};
        var sd = j && j.streamingData;
        var ok = sd && ((sd.adaptiveFormats || []).some(function (f) { return f.url; }) || (sd.formats || []).some(function (f) { return f.url; }) || sd.hlsManifestUrl);
        if (ok && ps.status === 'OK') {
          return cb({ client: C.c.clientName, sd: sd, title: j.videoDetails && j.videoDetails.title, dur: +(j.videoDetails && j.videoDetails.lengthSeconds) || 0, live: !!(j.videoDetails && j.videoDetails.isLive) });
        }
        tried.push(C.c.clientName + ':' + st + ':' + (ps.status || '') + ' ' + (ps.reason || ''));
        next(i + 1);
      });
    })(0);
  }

  return { search: search, streams: streams, related: related };
})();
