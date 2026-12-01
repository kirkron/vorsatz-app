// D-97: the app has no internet permission, so "Check for updates" opens this page with ?v=<installed version>.
// The page compares it with its own current version (softwareVersion in the JSON-LD) and says what to do.
(function () {
  var installed = new URLSearchParams(location.search).get('v');
  if (!installed || !/^\d+(\.\d+){0,3}$/.test(installed)) return;
  var latest = null;
  document.querySelectorAll('script[type="application/ld+json"]').forEach(function (s) {
    try { var j = JSON.parse(s.textContent); if (j.softwareVersion) latest = j.softwareVersion; } catch (e) {}
  });
  if (!latest) return;

  function cmp(a, b) {
    var x = a.split('.').map(Number), y = b.split('.').map(Number);
    for (var i = 0; i < Math.max(x.length, y.length); i++) {
      var d = (x[i] || 0) - (y[i] || 0);
      if (d) return d < 0 ? -1 : 1;
    }
    return 0;
  }
  var de = document.documentElement.lang === 'de';
  var outdated = cmp(installed, latest) < 0;
  var t = outdated
    ? (de ? { h: 'Es gibt ein Update.', p: 'Du hast Vorsatz ' + installed + ', aktuell ist ' + latest + '. Lade die neue APK herunter und installier sie über die alte – deine Daten bleiben erhalten.', a: 'Version ' + latest + ' herunterladen', c: 'Später' }
          : { h: 'An update is available.', p: 'You have Vorsatz ' + installed + '; the current version is ' + latest + '. Download the new APK and install it over the old one – your data stays.', a: 'Download version ' + latest, c: 'Later' })
    : (de ? { h: 'Du bist auf dem neuesten Stand.', p: 'Vorsatz ' + installed + ' ist die aktuelle Version.', c: 'OK' }
          : { h: 'You’re up to date.', p: 'Vorsatz ' + installed + ' is the current version.', c: 'OK' });

  var d = document.createElement('dialog');
  d.className = 'update';
  d.setAttribute('aria-labelledby', 'update-h');
  d.innerHTML = '<h2 id="update-h"></h2><p></p><div class="actions"></div>';
  d.querySelector('h2').textContent = t.h;
  d.querySelector('p').textContent = t.p;
  var actions = d.querySelector('.actions');
  var close = document.createElement('button');
  close.type = 'button'; close.className = 'btn text'; close.textContent = t.c;
  close.addEventListener('click', function () { d.close(); });
  actions.appendChild(close);
  if (outdated) {
    var a = document.createElement('a');
    a.className = 'btn filled'; a.textContent = t.a;
    a.href = 'https://github.com/kirkron/vorsatz-app/releases/latest';
    actions.appendChild(a);
  }
  document.body.appendChild(d);
  if (d.showModal) d.showModal(); else d.setAttribute('open', '');
})();
