/* Page d'accueil : recherche de concepts dans tous les thésaurus publics (/api/instance-search).
 * Les résultats remplacent le tableau des thésaurus, groupés par thésaurus ; « Retour aux thésaurus »
 * réaffiche le tableau. La recherche part à la frappe (après une courte pause) et sur Entrée. */
(function () {
  var box = document.getElementById('isSearch');
  var input = document.getElementById('isQuery');
  if (!box || !input) return;
  var clear = document.getElementById('isClear');
  var lang = document.getElementById('isLang');
  var results = document.getElementById('isResults');
  var list = document.getElementById('isList');
  var side = document.getElementById('isSideList');
  var summary = document.getElementById('isSummary');
  var back = document.getElementById('isBack');
  var sidePanel = document.getElementById('isSide');
  var sideBtn = document.getElementById('isSideBtn');
  var sideBtnCount = document.getElementById('isSideBtnC');
  var body = document.querySelector('.tp-body');
  var tabs = document.getElementById('tpTabs') || document.querySelector('.tp-tabs');
  var MIN = 2;
  var timer = null;
  var seq = 0;
  var lastKey = '';
  var hiddenGroups = {};

  function msg(name, a, b) {
    var text = box.getAttribute('data-msg-' + name) || '';
    return text.replace('{0}', a == null ? '' : String(a)).replace('{1}', b == null ? '' : String(b));
  }

  function esc(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  /* Surligne les mots cherchés (hors préfixes pref:, alt:…) dans un libellé déjà échappé. */
  function mark(label, query) {
    var safe = esc(label);
    var words = String(query || '').replace(/(^|\s)(domaine|domain|projet|project)\s*:\s*("[^"]*"|«[^»]*»|\S+)?/gi, ' ')
      .replace(/(^|\s)[a-zé]+:/gi, ' ')
      .split(/\s+/).filter(function (w) { return w.length >= MIN; });
    if (!words.length) return safe;
    var pattern = words.map(function (w) { return esc(w).replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); }).join('|');
    try {
      return safe.replace(new RegExp('(' + pattern + ')', 'gi'), '<mark>$1</mark>');
    } catch (e) {
      return safe;
    }
  }

  function conceptUrl(thesaurusId, hit) {
    var url = box.getAttribute('data-base') + '?idt=' + encodeURIComponent(thesaurusId)
      + '&id=' + encodeURIComponent(hit.id);
    var kind = (hit.kind || '').toLowerCase();
    if (kind && kind !== 'concept') url += '&type=' + encodeURIComponent(kind);
    return url;
  }

  function allUrl(thesaurusId, query) {
    return box.getAttribute('data-base') + '?idt=' + encodeURIComponent(thesaurusId)
      + '&q=' + encodeURIComponent(query);
  }

  function showResults(on) {
    results.hidden = !on;
    if (body) body.style.display = on ? 'none' : '';
    if (tabs) tabs.style.display = on ? 'none' : '';
    document.body.classList.toggle('is-searching-concepts', on);
  }

  function syncClear() {
    box.classList.toggle('has-query', input.value.trim().length > 0);
  }

  function status(text) {
    summary.textContent = text;
    list.innerHTML = '';
    side.innerHTML = '';
    sideToggle(0);
  }

  /** Bouton « Thésaurus » (tablette, téléphone) : visible s'il y a des thésaurus, colonne refermée à chaque recherche. */
  function sideToggle(count) {
    if (!sideBtn || !sidePanel) return;
    sideBtn.hidden = count < 1;
    if (sideBtnCount) sideBtnCount.textContent = count > 0 ? String(count) : '';
    sidePanel.classList.remove('is-open');
    sideBtn.setAttribute('aria-expanded', 'false');
  }

  function render(data, query) {
    var groups = data.groups || [];
    var domainNote = (data.domain ? ' · ' + msg('domain', data.domain) : '')
      + (data.project ? ' · ' + msg('project', data.project) : '');
    hiddenGroups = {};
    if ((data.domain || data.project) && !data.searchedCount) {
      status(msg('nofilter') + domainNote);
      return;
    }
    if (String(data.query || '').length < MIN) {
      status(msg('short') + domainNote);
      return;
    }
    if (!groups.length) {
      status('');
      list.innerHTML = '<p class="isr-empty">' + esc(msg('none')) + '</p>';
      summary.textContent = msg('summary', 0, data.searchedCount) + domainNote;
      return;
    }
    summary.textContent = msg('summary', data.total, data.searchedCount) + domainNote;
    sideToggle(groups.length);
    side.innerHTML = groups.map(function (g) {
      return '<label class="isr-side-it"><input type="checkbox" checked="checked" data-g="' + esc(g.thesaurusId) + '"/>'
        + '<span class="isr-side-n">' + esc(g.name) + ' <span class="isr-side-id">' + esc(g.thesaurusId) + '</span></span><span class="isr-side-c">' + g.total + '</span></label>';
    }).join('');
    list.innerHTML = groups.map(function (g) {
      var items = (g.hits || []).map(function (hit) {
        var meta = '';
        if (hit.via === 'note') meta = esc(msg('def'));
        else if (hit.via) meta = esc(msg('alt')) + ' « ' + mark(hit.via, query) + ' »';
        else if (hit.path) meta = esc(hit.path);
        return '<li><a class="isr-hit" href="' + esc(conceptUrl(g.thesaurusId, hit)) + '">'
          + '<span class="isr-hit-l' + (hit.deprecated ? ' isr-dep' : '') + '">' + mark(hit.label || hit.id, query) + '</span>'
          + (meta ? '<span class="isr-hit-m">' + meta + '</span>' : '')
          + '</a></li>';
      }).join('');
      var more = g.total > (g.hits || []).length
        ? '<a class="isr-more" href="' + esc(allUrl(g.thesaurusId, query)) + '">' + esc(msg('all', g.total)) + ' ›</a>'
        : '';
      return '<article class="isr-grp" data-g="' + esc(g.thesaurusId) + '">'
        + '<header class="isr-grp-h"><a class="isr-grp-n" href="' + esc(allUrl(g.thesaurusId, query)) + '">' + esc(g.name) + '</a>'
        + '<span class="isr-grp-id">' + esc(g.thesaurusId) + '</span>'
        + (g.domain ? '<span class="isr-grp-dom">' + esc(g.domain) + '</span>' : '')
        + (g.projects ? '<span class="isr-grp-dom">· ' + esc(g.projects) + '</span>' : '')
        + '<span class="isr-grp-c">' + g.total + '</span></header>'
        + '<ul class="isr-hits">' + items + '</ul>' + more + '</article>';
    }).join('');
  }

  function run(force) {
    var query = input.value.trim();
    var key = query + '|' + (lang ? lang.value : '');
    syncClear();
    if (!query) {
      lastKey = '';
      showResults(false);
      return;
    }
    if (!force && key === lastKey) return;
    showResults(true);
    if (query.length < MIN) {
      lastKey = '';
      status(msg('short'));
      return;
    }
    lastKey = key;
    var mine = ++seq;
    status(msg('loading'));
    results.classList.add('is-loading');
    var url = box.getAttribute('data-api') + '?q=' + encodeURIComponent(query)
      + '&lang=' + encodeURIComponent(lang ? lang.value : '')
      + '&ui=' + encodeURIComponent(box.getAttribute('data-ui') || '');
    fetch(url, { credentials: 'same-origin', headers: { Accept: 'application/json' } })
      .then(function (r) { if (!r.ok) throw new Error(String(r.status)); return r.json(); })
      .then(function (data) { if (mine === seq) render(data, data.query || query); })
      .catch(function () { if (mine === seq) { lastKey = ''; status(msg('error')); } })
      .then(function () { if (mine === seq) results.classList.remove('is-loading'); });
  }

  input.addEventListener('input', function () {
    syncClear();
    clearTimeout(timer);
    timer = setTimeout(function () { run(false); }, 350);
  });
  input.addEventListener('keydown', function (e) {
    if (e.key === 'Enter') {
      e.preventDefault();
      clearTimeout(timer);
      run(true);
    } else if (e.key === 'Escape' && input.value) {
      e.preventDefault();
      input.value = '';
      run(true);
    }
  });
  if (clear) {
    clear.addEventListener('click', function () {
      input.value = '';
      input.focus();
      run(true);
    });
  }
  if (lang) lang.addEventListener('change', function () { run(true); });
  if (sideBtn && sidePanel) {
    sideBtn.addEventListener('click', function () {
      var open = !sidePanel.classList.contains('is-open');
      sidePanel.classList.toggle('is-open', open);
      sideBtn.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
  }
  if (back) {
    back.addEventListener('click', function () {
      showResults(false);
      var name = document.querySelector('.tp-fi[data-tp-filter="name"]');
      if (name) name.focus();
    });
  }
  document.querySelectorAll('.isr-pfx').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var pfx = btn.getAttribute('data-pfx');
      if (btn.getAttribute('data-append') === '1') {
        // domaine: et projet: s'ajoutent au texte (filtres sur les thésaurus, pas des champs de recherche).
        var keys = pfx.indexOf('proj') === 0 ? 'projet|project' : 'domaine|domain';
        var cleaned = input.value.replace(new RegExp('(^|\\s)(' + keys + ')\\s*:\\s*("[^"]*"|«[^»]*»|\\S+)?', 'gi'), ' ')
          .replace(/\s+/g, ' ').trim();
        input.value = (cleaned ? cleaned + ' ' : '') + pfx;
        input.focus();
        input.setSelectionRange(input.value.length, input.value.length);
        return;
      }
      var text = input.value.replace(/^\s*(pref|alt|note|notes|def|definition|définition|id):\s*/i, '');
      input.value = pfx + text;
      input.focus();
      input.setSelectionRange(input.value.length, input.value.length);
      if (text.trim()) run(true);
    });
  });
  side.addEventListener('change', function (e) {
    var cb = e.target;
    if (!cb || !cb.getAttribute) return;
    var id = cb.getAttribute('data-g');
    hiddenGroups[id] = !cb.checked;
    list.querySelectorAll('.isr-grp').forEach(function (g) {
      g.hidden = !!hiddenGroups[g.getAttribute('data-g')];
    });
  });
})();
