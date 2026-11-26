/* School OS Handbook — router, navigation, search, TOC, permissions, checklist.
   Classic script; no build step. Article bodies arrive either from content/*.json
   via docs-loader.js or from content-bundled.js on file://; both use the same
   permission data on DOCS, injected before this script runs. */
(function () {
  'use strict';

  var DOCS = window.DOCS;
  if (!DOCS) return;

  var THEME_KEY = 'schoolos-docs:theme';
  var NAV_KEY = 'schoolos-docs:nav';
  var CHECK_KEY = 'schoolos-docs:checklist:';
  var index = [];
  var searchResults = [];
  var searchCursor = -1;
  var currentView = { slug: 'welcome', anchor: '', query: {} };

  /* ------------------------------------------------------------------ theme */

  function storedTheme() {
    try { return localStorage.getItem(THEME_KEY); } catch (e) { return null; }
  }

  function preferredTheme() {
    return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }

  function applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme);
    if (window.SCHOOL_OS_PLATFORM_THEME && window.SCHOOL_OS_PLATFORM_THEME.sync) {
      window.SCHOOL_OS_PLATFORM_THEME.sync();
    }
    var buttons = document.querySelectorAll('[data-theme-toggle]');
    for (var i = 0; i < buttons.length; i++) {
      var next = theme === 'dark' ? 'light' : 'dark';
      buttons[i].setAttribute('aria-label', 'Switch to ' + next + ' theme');
      buttons[i].setAttribute('title', 'Switch to ' + next + ' theme');
    }
  }

  var initialTheme = storedTheme() || preferredTheme();
  applyTheme(initialTheme);

  /* -------------------------------------------------------------- utilities */

  function $(sel, root) { return (root || document).querySelector(sel); }
  function $$(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }

  function store(key, value) {
    try { localStorage.setItem(key, value); } catch (e) { /* storage may be blocked */ }
  }

  function read(key) {
    try { return localStorage.getItem(key); } catch (e) { return null; }
  }

  function remove(key) {
    try { localStorage.removeItem(key); } catch (e) { /* ignore */ }
  }

  function handbookName() {
    var platform = window.SCHOOL_OS_PLATFORM_THEME;
    return (platform && platform.handbookName) || 'School OS Handbook';
  }

  function baseUrl() {
    return location.href.split('#')[0];
  }

  function pageUrl(slug, anchor, query) {
    var url = baseUrl() + '#/' + slug;
    var qs = [];
    if (query) {
      for (var key in query) {
        if (Object.prototype.hasOwnProperty.call(query, key) && query[key]) {
          qs.push(encodeURIComponent(key) + '=' + encodeURIComponent(query[key]));
        }
      }
    }
    if (qs.length) url += '?' + qs.join('&');
    if (anchor) url += '#' + anchor;
    return url;
  }

  function copyText(text, button) {
    function done() {
      if (!button) return;
      var original = button.getAttribute('data-label') || button.textContent;
      button.setAttribute('data-label', original);
      button.textContent = 'Copied';
      window.setTimeout(function () {
        button.textContent = original;
      }, 1600);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(done, function () { fallbackCopy(text, done); });
    } else {
      fallbackCopy(text, done);
    }
  }

  function fallbackCopy(text, done) {
    var area = document.createElement('textarea');
    area.value = text;
    area.setAttribute('readonly', 'readonly');
    area.style.position = 'fixed';
    area.style.opacity = '0';
    document.body.appendChild(area);
    area.select();
    try { document.execCommand('copy'); done(); } catch (e) { /* ignore */ }
    document.body.removeChild(area);
  }

  function parseHash() {
    var raw = location.hash.replace(/^#/, '');
    if (raw.indexOf('/') !== 0) raw = '/' + raw;
    raw = raw.slice(1);
    var anchor = '';
    var hashAt = raw.indexOf('#');
    if (hashAt >= 0) {
      anchor = raw.slice(hashAt + 1);
      raw = raw.slice(0, hashAt);
    }
    var query = {};
    var qAt = raw.indexOf('?');
    if (qAt >= 0) {
      var qs = raw.slice(qAt + 1).split('&');
      raw = raw.slice(0, qAt);
      qs.forEach(function (pair) {
        if (!pair) return;
        var eq = pair.indexOf('=');
        var k = eq < 0 ? pair : pair.slice(0, eq);
        var v = eq < 0 ? '' : pair.slice(eq + 1);
        try { query[decodeURIComponent(k)] = decodeURIComponent(v.replace(/\+/g, ' ')); } catch (e) { query[k] = v; }
      });
    }
    var slug = raw ? decodeURIComponent(raw) : 'welcome';
    return { slug: slug.replace(/\/+$/, '') || 'welcome', anchor: anchor, query: query };
  }

  /* --------------------------------------------------------------- rendering */

  function groupName(id) {
    return DOCS.groupById(id).title;
  }

  function firstInGroup(groupId) {
    var items = DOCS.ordered().filter(function (a) { return a.group === groupId; });
    return items.length ? items[0].slug : 'welcome';
  }

  function neighbours(slug) {
    var items = DOCS.ordered();
    var at = -1;
    for (var i = 0; i < items.length; i++) if (items[i].slug === slug) at = i;
    return {
      prev: at > 0 ? items[at - 1] : null,
      next: at >= 0 && at < items.length - 1 ? items[at + 1] : null
    };
  }

  function relatedArticles(article) {
    var items = DOCS.ordered().filter(function (a) { return a.group === article.group && a.slug !== article.slug; });
    if (items.length >= 3) return items.slice(0, 3);
    var others = DOCS.ordered().filter(function (a) { return a.group !== article.group; }).slice(0, 3 - items.length);
    return items.concat(others);
  }

  function renderNotFound(slug) {
    var host = $('#content');
    if (!host) return;
    host.innerHTML =
      '<nav class="breadcrumbs" aria-label="Breadcrumb"><a href="#/welcome">Handbook</a><span aria-hidden="true">/</span><span aria-current="page">Page not found</span></nav>' +
      '<div class="empty-state">' +
        '<h1>No page called &ldquo;' + DOCS.escapeHtml(slug) + '&rdquo;</h1>' +
        '<p>The link may be out of date, or the page may have moved. Search the handbook, or start from the welcome page.</p>' +
        '<p><button class="button primary" type="button" data-open-search>Search the handbook</button> ' +
        '<a class="button" href="#/welcome">Go to the welcome page</a></p>' +
      '</div>';
    document.title = 'Page not found — ' + handbookName();
    buildToc();
    closeNav();
    bindContentExtras();
    window.scrollTo(0, 0);
  }

  function renderLinkCheck() {
    var host = $('#content');
    if (!host) return;
    var known = {};
    var duplicates = [];
    DOCS.articles.forEach(function (a) {
      if (known[a.slug]) duplicates.push(a.slug);
      known[a.slug] = true;
    });
    var missing = {};
    DOCS.articles.forEach(function (a) {
      var re = /href="#\/([a-z0-9-]+)/g;
      var m;
      while ((m = re.exec(a.body)) !== null) {
        if (!known[m[1]] && m[1] !== '__link-check') {
          if (!missing[m[1]]) missing[m[1]] = [];
          missing[m[1]].push(a.slug);
        }
      }
    });
    var rows = Object.keys(missing).map(function (slug) {
      return '<tr><td><code>' + DOCS.escapeHtml(slug) + '</code></td><td>' + DOCS.escapeHtml(missing[slug].join(', ')) + '</td></tr>';
    }).join('');
    host.innerHTML =
      '<nav class="breadcrumbs" aria-label="Breadcrumb"><a href="#/welcome">Handbook</a><span aria-hidden="true">/</span><span aria-current="page">Link check</span></nav>' +
      '<header class="page-header"><p class="eyebrow">Diagnostic</p><h1 class="page-title">Internal link check</h1>' +
      '<p class="page-summary">Unlisted QA page. It compares every internal <code>#/slug</code> link in the articles with the registered article list.</p></header>' +
      '<div class="stat-grid">' +
        '<div class="stat"><div class="stat-value">' + DOCS.articles.length + '</div><div class="stat-label">Registered articles</div></div>' +
        '<div class="stat"><div class="stat-value">' + Object.keys(missing).length + '</div><div class="stat-label">Unresolved targets</div></div>' +
        '<div class="stat"><div class="stat-value">' + duplicates.length + '</div><div class="stat-label">Duplicate slugs</div></div>' +
      '</div>' +
      (Object.keys(missing).length
        ? '<div class="table-wrap"><table><thead><tr><th>Missing target</th><th>Linked from</th></tr></thead><tbody>' + rows + '</tbody></table></div>'
        : '<div class="callout tip"><p class="callout-title">No unresolved internal links</p><p>Every <code>href="#/..."</code> in the registered articles resolves to an article slug.</p></div>') +
      (duplicates.length ? '<div class="callout warning"><p class="callout-title">Duplicate slugs</p><p>' + DOCS.escapeHtml(duplicates.join(', ')) + '</p></div>' : '') +
      '<p class="small muted">This page is intentionally absent from the sidebar. Open it at <code>#/__link-check</code>.</p>';
    document.title = 'Link check — ' + handbookName();
    buildToc();
    closeNav();
    bindContentExtras();
    window.scrollTo(0, 0);
  }

  function render() {
    var view = parseHash();
    currentView = view;

    if (view.slug === '__link-check') { renderLinkCheck(); return; }
    var article = DOCS.find(view.slug);
    if (!article) { renderNotFound(view.slug); return; }

    var host = $('#content');
    if (!host) return;

    var hasOwnH1 = /<h1[\s>]/i.test(article.body);
    var group = DOCS.groupById(article.group);
    var header = '';
    if (!hasOwnH1) {
      header =
        '<header class="page-header">' +
          '<p class="eyebrow"><span>' + DOCS.escapeHtml(group.title) + '</span><span class="sep" aria-hidden="true">/</span><span>' + DOCS.escapeHtml(article.title) + '</span></p>' +
          '<h1 class="page-title">' + DOCS.escapeHtml(article.title) + '</h1>' +
          '<p class="page-summary">' + DOCS.escapeHtml(article.summary) + '</p>' +
          '<div class="page-meta">' +
            '<span class="badge brand">' + DOCS.escapeHtml(article.evidence) + '</span>' +
            '<span class="badge">Updated ' + DOCS.escapeHtml(DOCS.published) + '</span>' +
          '</div>' +
        '</header>';
    }

    var crumbs =
      '<nav class="breadcrumbs" aria-label="Breadcrumb">' +
        '<a href="#/welcome">Handbook</a><span aria-hidden="true">/</span>' +
        '<a href="#/' + firstInGroup(article.group) + '">' + DOCS.escapeHtml(group.title) + '</a>' +
        '<span aria-hidden="true">/</span><span aria-current="page">' + DOCS.escapeHtml(article.title) + '</span>' +
      '</nav>';

    var related = relatedArticles(article);
    var relatedHtml = '';
    if (related.length) {
      relatedHtml = '<aside class="related" aria-label="Related articles"><p class="related-title">Related in this handbook</p><ul class="related-list">' +
        related.map(function (a) {
          return '<li><a href="#/' + a.slug + '">' + DOCS.escapeHtml(a.title) + '</a><span class="muted"> &middot; ' + DOCS.escapeHtml(groupName(a.group)) + '</span></li>';
        }).join('') + '</ul></aside>';
    }

    var nav = neighbours(article.slug);
    var pager =
      '<nav class="page-nav" aria-label="Article navigation">' +
        (nav.prev
          ? '<a class="prev" href="#/' + nav.prev.slug + '"><span class="dir">&larr; Previous</span><span class="label">' + DOCS.escapeHtml(nav.prev.title) + '</span></a>'
          : '<span class="empty" aria-hidden="true"></span>') +
        (nav.next
          ? '<a class="next" href="#/' + nav.next.slug + '"><span class="dir">Next &rarr;</span><span class="label">' + DOCS.escapeHtml(nav.next.title) + '</span></a>'
          : '<span class="empty" aria-hidden="true"></span>') +
      '</nav>';

    host.innerHTML = crumbs + header + '<div class="article-body" id="article-body">' + article.body + '</div>' + relatedHtml + pager;

    document.title = article.title + ' — ' + handbookName();

    enhanceHeadings(article.slug);
    buildToc();
    buildSidebarState(article.slug);
    bindContentExtras(article);
    closeNav();

    if (currentView.anchor) {
      var target = document.getElementById(currentView.anchor);
      if (target) {
        window.requestAnimationFrame(function () { target.scrollIntoView({ block: 'start' }); });
      }
    } else {
      var root = document.documentElement;
      var prior = root.style.scrollBehavior;
      root.style.scrollBehavior = 'auto';
      window.scrollTo(0, 0);
      root.style.scrollBehavior = prior;
    }
    updateReadingProgress();
  }

  /* --------------------------------------------------------------- headings */

  function enhanceHeadings(slug) {
    var used = {};
    $$('#article-body h2, #article-body h3').forEach(function (heading) {
      var id = heading.id;
      if (!id) {
        id = DOCS.slugify(heading.textContent);
        var base = id, n = 2;
        while (used[id] || document.getElementById(id)) { id = base + '-' + n; n++; }
        heading.id = id;
      }
      used[id] = true;

      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'heading-anchor';
      btn.setAttribute('aria-label', 'Copy a link to ' + heading.textContent.trim());
      btn.setAttribute('title', 'Copy link to this section');
      btn.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7 0l2-2a5 5 0 0 0-7-7l-1 1M14 11a5 5 0 0 0-7 0l-2 2a5 5 0 0 0 7 7l1-1" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>';
      btn.addEventListener('click', function (event) {
        event.preventDefault();
        var url = pageUrl(slug, id);
        location.hash = '#/' + slug + '#' + id;
        copyText(url, null);
        btn.setAttribute('title', 'Link copied');
        window.setTimeout(function () { btn.setAttribute('title', 'Copy link to this section'); }, 1600);
      });
      heading.appendChild(btn);
    });
  }

  function buildToc() {
    var nav = $('#toc-nav');
    if (!nav) return;
    var headings = $$('#article-body h2, #article-body h3');
    if (!headings.length) {
      nav.innerHTML = '<p class="small muted">This page has no sections.</p>';
      return;
    }
    nav.innerHTML = headings.map(function (h) {
      var depth = h.tagName === 'H3' ? ' depth-3' : '';
      return '<a class="toc-link' + depth + '" href="#/' + currentView.slug + '#' + h.id + '" data-toc="' + h.id + '">' + DOCS.escapeHtml(h.textContent.replace(/\s+/g, ' ').trim()) + '</a>';
    }).join('');
    nav.onclick = function (event) {
      var link = event.target.closest ? event.target.closest('a[data-toc]') : null;
      if (!link) return;
      var id = link.getAttribute('data-toc');
      var target = document.getElementById(id);
      if (!target) return;
      event.preventDefault();
      try {
        if (history.replaceState) history.replaceState(null, '', pageUrl(currentView.slug, id));
      } catch (e) { /* file:// may refuse replaceState */ }
      target.scrollIntoView({ block: 'start' });
      setActiveToc(id);
    };
    setActiveToc(headings[0].id);
  }

  function setActiveToc(id) {
    $$('#toc-nav .toc-link').forEach(function (link) {
      var active = link.getAttribute('data-toc') === id;
      link.classList.toggle('active', active);
      if (active) link.setAttribute('aria-current', 'true');
      else link.removeAttribute('aria-current');
    });
  }

  function updateReadingProgress() {
    var bar = $('#reading-progress');
    if (!bar) return;
    var height = document.documentElement.scrollHeight - window.innerHeight;
    var ratio = height > 0 ? (window.scrollY / height) * 100 : 0;
    bar.style.width = Math.max(0, Math.min(100, ratio)) + '%';
  }

  function updateScrollSpy() {
    var headings = $$('#article-body h2, #article-body h3');
    if (!headings.length) return;
    var offset = 96;
    var current = headings[0].id;
    for (var i = 0; i < headings.length; i++) {
      if (headings[i].getBoundingClientRect().top <= offset) current = headings[i].id;
      else break;
    }
    setActiveToc(current);
  }

  var scrollTick = false;
  window.addEventListener('scroll', function () {
    if (scrollTick) return;
    scrollTick = true;
    window.requestAnimationFrame(function () {
      updateReadingProgress();
      updateScrollSpy();
      scrollTick = false;
    });
  }, { passive: true });

  /* ---------------------------------------------------------------- sidebar */

  function navState() {
    var raw = read(NAV_KEY);
    if (!raw) return null;
    try { return JSON.parse(raw); } catch (e) { return null; }
  }

  function buildSidebar() {
    var host = $('#sidebar-nav');
    if (!host) return;
    var saved = navState();
    var groups = DOCS.groups.slice().sort(function (a, b) { return a.order - b.order; });
    host.innerHTML = groups.map(function (g) {
      var items = DOCS.ordered().filter(function (a) { return a.group === g.id; });
      if (!items.length) return '';
      var open = saved && typeof saved[g.id] === 'boolean' ? saved[g.id] : true;
      return '<div class="nav-group" data-group="' + g.id + '" data-open="' + open + '">' +
        '<button class="nav-group-toggle" type="button" aria-expanded="' + open + '" aria-controls="nav-list-' + g.id + '">' +
          DOCS.escapeHtml(g.title) +
          '<svg class="chev" viewBox="0 0 24 24" aria-hidden="true"><path d="m6 9 6 6 6-6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>' +
        '</button>' +
        '<ul class="nav-items" id="nav-list-' + g.id + '">' +
          items.map(function (a) {
            return '<li><a class="nav-link" data-slug="' + a.slug + '" href="#/' + a.slug + '"><span class="nav-dot" aria-hidden="true"></span>' + DOCS.escapeHtml(a.title) + '</a></li>';
          }).join('') +
        '</ul>' +
      '</div>';
    }).join('');

    host.addEventListener('click', function (event) {
      var toggle = event.target.closest ? event.target.closest('.nav-group-toggle') : null;
      if (toggle) {
        var group = toggle.parentNode;
        var isOpen = group.getAttribute('data-open') !== 'false';
        setGroupOpen(group, !isOpen);
        var state = {};
        $$('.nav-group', host).forEach(function (g) { state[g.getAttribute('data-group')] = g.getAttribute('data-open') !== 'false'; });
        store(NAV_KEY, JSON.stringify(state));
        return;
      }
      if (event.target.closest && event.target.closest('.nav-link')) closeNav();
    });
  }

  function setGroupOpen(group, open) {
    group.setAttribute('data-open', open ? 'true' : 'false');
    var btn = $('.nav-group-toggle', group);
    if (btn) btn.setAttribute('aria-expanded', open ? 'true' : 'false');
  }

  function buildSidebarState(slug) {
    var activeLink = null;
    $$('#sidebar-nav .nav-link').forEach(function (link) {
      var active = link.getAttribute('data-slug') === slug;
      link.classList.toggle('active', active);
      if (active) { link.setAttribute('aria-current', 'page'); activeLink = link; }
      else link.removeAttribute('aria-current');
    });
    if (activeLink) {
      var group = activeLink.closest ? activeLink.closest('.nav-group') : null;
      if (group && group.getAttribute('data-open') === 'false') setGroupOpen(group, true);
      var scroller = $('.sidebar-scroll');
      if (scroller && activeLink.offsetTop > scroller.clientHeight * 0.7) {
        scroller.scrollTop = Math.max(0, activeLink.offsetTop - scroller.clientHeight * 0.4);
      }
    }
  }

  function openNav() {
    document.body.classList.add('nav-open');
    var btn = $('[data-nav-toggle]');
    if (btn) btn.setAttribute('aria-expanded', 'true');
  }

  function closeNav() {
    document.body.classList.remove('nav-open');
    var btn = $('[data-nav-toggle]');
    if (btn) btn.setAttribute('aria-expanded', 'false');
  }

  /* ----------------------------------------------------------------- search */

  function plainLabel(code) {
    return DOCS.permissionLabels && DOCS.permissionLabels[code] ? DOCS.permissionLabels[code] : code;
  }

  function buildIndex() {
    index = [];
    DOCS.articles.forEach(function (article) {
      var text = DOCS.textOf(article.body);
      index.push({
        kind: 'page',
        slug: article.slug,
        anchor: '',
        title: article.title,
        subtitle: groupName(article.group),
        text: text,
        haystack: (article.title + ' ' + article.summary + ' ' + text).toLowerCase()
      });
      var headings = [];
      var re = /<h([23])[^>]*id="([^"]+)"[^>]*>([\s\S]*?)<\/h\1>/g;
      var m;
      while ((m = re.exec(article.body)) !== null) {
        var label = DOCS.textOf(m[3]).replace(/\s+/g, ' ').trim();
        headings.push({ anchor: m[2], label: label });
      }
      headings.forEach(function (h) {
        index.push({
          kind: 'section',
          slug: article.slug,
          anchor: h.anchor,
          title: h.label,
          subtitle: article.title,
          text: text,
          haystack: (article.title + ' ' + h.label + ' ' + text).toLowerCase()
        });
      });
    });
    if (DOCS.permissionCodes) {
      DOCS.permissionCodes.forEach(function (code) {
        var label = plainLabel(code);
        var module = DOCS.permissionModule ? DOCS.permissionModule(code) : 'Permissions';
        var roles = DOCS.roleHolds ? DOCS.roleHolds(code).join(' ') : '';
        index.push({
          kind: 'permission',
          slug: 'permissions',
          anchor: '',
          query: { q: code },
          title: label + ' (' + code + ')',
          subtitle: module,
          code: code,
          text: 'Permission ' + code + '. ' + label + '. Module: ' + module + '. Seeded roles: ' + (roles || 'none') + '.',
          haystack: (code + ' ' + label + ' ' + module + ' ' + roles).toLowerCase()
        });
      });
    }
  }

  function escapeRegExp(value) {
    return String(value).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function highlight(text, query) {
    var safe = DOCS.escapeHtml(text);
    var terms = query.split(/\s+/).filter(function (t) { return t.length > 1; }).sort(function (a, b) { return b.length - a.length; });
    if (!terms.length) return safe;
    var pattern = terms.map(escapeRegExp).join('|');
    try {
      return safe.replace(new RegExp('(' + pattern + ')', 'gi'), '<mark>$1</mark>');
    } catch (e) { return safe; }
  }

  function snippet(text, query) {
    var lower = text.toLowerCase();
    var q = query.toLowerCase();
    var at = lower.indexOf(q);
    if (at < 0) {
      var parts = q.split(/\s+/);
      for (var i = 0; i < parts.length; i++) {
        at = lower.indexOf(parts[i]);
        if (at >= 0) break;
      }
    }
    if (at < 0) at = 0;
    var start = Math.max(0, at - 80);
    var end = Math.min(text.length, at + 160);
    var slice = text.slice(start, end);
    if (start > 0) slice = '\u2026' + slice;
    if (end < text.length) slice += '\u2026';
    return highlight(slice, query);
  }

  function runSearch(query) {
    var q = query.trim().toLowerCase();
    if (!q) return index.filter(function (e) { return e.kind === 'page'; }).slice(0, 6);
    var terms = q.split(/\s+/).filter(Boolean);
    var scored = [];
    index.forEach(function (entry) {
      var score = 0;
      if (entry.code && entry.code.toLowerCase() === q) score += 220;
      if (entry.title.toLowerCase().indexOf(q) >= 0) score += 70;
      if (entry.subtitle && entry.subtitle.toLowerCase().indexOf(q) >= 0) score += 30;
      if (entry.haystack.indexOf(q) >= 0) score += 40;
      var hits = 0;
      terms.forEach(function (t) {
        if (entry.title.toLowerCase().indexOf(t) >= 0) score += 14;
        if (entry.haystack.indexOf(t) >= 0) { score += 5; hits++; }
      });
      if (hits === terms.length && terms.length > 1) score += 20;
      if (score > 0) scored.push({ entry: entry, score: score });
    });
    scored.sort(function (a, b) {
      if (b.score !== a.score) return b.score - a.score;
      return a.entry.title.localeCompare(b.entry.title);
    });
    return scored.slice(0, 24).map(function (s) { return s.entry; });
  }

  function renderSearch(query) {
    var host = $('#search-results');
    if (!host) return;
    var results = runSearch(query);
    searchResults = results;
    searchCursor = -1;

    if (!query.trim()) {
      host.innerHTML = '<p class="search-group-label">Suggested pages</p>' + results.map(function (r, i) {
        return '<a class="search-result" href="#/' + r.slug + '" data-result="' + i + '">' +
          '<span class="sr-title">' + DOCS.escapeHtml(r.title) + '</span>' +
          '<span class="sr-snippet">' + DOCS.escapeHtml(r.subtitle || '') + '</span></a>';
      }).join('');
      bindSearchResults();
      return;
    }

    if (!results.length) {
      host.innerHTML = '<div class="search-empty"><strong>No results for &ldquo;' + DOCS.escapeHtml(query) + '&rdquo;</strong>' +
        'Try a permission code such as <code>PAYMENT_REFUND</code>, a screen name such as <code>report cards</code>, or a plain question such as <code>weights total 100</code>.</div>';
      return;
    }

    var groups = [
      { key: 'page', label: 'Pages' },
      { key: 'section', label: 'Sections' },
      { key: 'permission', label: 'Permissions' }
    ];
    var html = '';
    var count = 0;
    groups.forEach(function (g) {
      var inGroup = results.filter(function (r) { return r.kind === g.key; });
      if (!inGroup.length) return;
      html += '<p class="search-group-label">' + g.label + '</p>';
      inGroup.forEach(function (r) {
        var i = results.indexOf(r);
        var href = pageUrl(r.slug, r.anchor, r.query);
        if (r.query) {
          var pairs = Object.keys(r.query).map(function (k) { return encodeURIComponent(k) + '=' + encodeURIComponent(r.query[k]); });
          href += '?' + pairs.join('&');
        }
        var badge = r.kind === 'permission' ? r.subtitle : (r.kind === 'section' ? r.subtitle : groupName(DOCS.find(r.slug) ? DOCS.find(r.slug).group : 'start'));
        html += '<a class="search-result" href="' + href + '" data-result="' + i + '">' +
          '<span class="sr-title">' + highlight(r.title, query) + (badge ? ' <span class="badge">' + DOCS.escapeHtml(badge) + '</span>' : '') + '</span>' +
          '<span class="sr-snippet">' + snippet(r.text, query) + '</span></a>';
        count++;
      });
    });
    host.innerHTML = html;
    bindSearchResults();
  }

  function bindSearchResults() {
    $$('#search-results .search-result').forEach(function (link) {
      link.addEventListener('click', function () { closeSearch(); });
    });
  }

  function selectResult(i) {
    var links = $$('#search-results .search-result');
    if (!links.length) return;
    searchCursor = Math.max(0, Math.min(links.length - 1, i));
    links.forEach(function (link, n) {
      link.setAttribute('aria-selected', n === searchCursor ? 'true' : 'false');
    });
    var active = links[searchCursor];
    if (active && active.scrollIntoView) active.scrollIntoView({ block: 'nearest' });
  }

  function openSearch(initial) {
    var overlay = $('#search-overlay');
    var input = $('#search-input');
    if (!overlay || !input || !overlay.hidden) {
      if (input) input.focus();
      return;
    }
    overlay.hidden = false;
    document.body.style.overflow = 'hidden';
    if (typeof initial === 'string') input.value = initial;
    renderSearch(input.value);
    window.setTimeout(function () { input.focus(); input.select(); }, 10);
  }

  function closeSearch() {
    var overlay = $('#search-overlay');
    var input = $('#search-input');
    if (!overlay) return;
    overlay.hidden = true;
    document.body.style.overflow = '';
    if (input) input.blur();
  }

  /* ------------------------------------------------------------- permissions */

  var ACTION_MEANING = {
    VIEW: 'Reads records in this area. It does not allow changes.',
    CREATE: 'Adds a new record in this area.',
    UPDATE: 'Changes an existing record in this area.',
    DELETE: 'Removes or archives a record. Treat it as destructive unless the module says otherwise.',
    MANAGE: 'Configures this area, including settings other people rely on.',
    PUBLISH: 'Makes content visible to its intended audience.',
    UNPUBLISH: 'Withdraws content that was previously visible.',
    GENERATE: 'Produces a derived record or file from existing data.',
    PRINT: 'Produces a printable copy.',
    SUBMIT: 'Sends work into the next review step.',
    RECORD: 'Records a transaction or entry.',
    MARK: 'Records attendance for a register.',
    ISSUE: 'Lends a library copy to a borrower.',
    RETURN: 'Records the return of a library copy.',
    SEND: 'Sends a message or alert to recipients.',
    REVERSE: 'Undoes a recorded payment while keeping the trail.',
    REFUND: 'Returns money to a payer and records the return.',
    RESET_PASSWORD: 'Issues a new temporary password for an account.',
    OVERRIDE: 'Changes an official record outside the normal flow.',
    LOCK: 'Fixes a setup so it can no longer be edited.',
    UNLOCK: 'Reopens a setup that was deliberately fixed.',
    ASSIGN: 'Gives a role or relationship to a person.',
    REVOKE: 'Removes a role or relationship from a person.',
    REOPEN: 'Reopens a resolved or closed support ticket.',
    ACCEPT: 'Records acceptance of a legal agreement.'
  };

  var MODULE_EXAMPLE = {
    'Dashboard': 'A principal opens the dashboard to see the branch at a glance.',
    'Students': 'A front-desk officer enrolls a new learner into JSS 1 A.',
    'Parents': 'The school office links a guardian to two siblings.',
    'Staff': 'An HR manager assigns a branch-scoped teacher role.',
    'Users': 'An administrator disables the account of a staff member who has left.',
    'Roles & access': 'An administrator builds a custom role for the examinations officer.',
    'Academics': 'A school administrator creates the next session and its terms.',
    'Assessments & scheduling': 'An examinations officer schedules a test session and assigns invigilators.',
    'Grading setup': 'A principal locks CA and examination weights for First term.',
    'Scores': 'A teacher enters marks for the section they own.',
    'Results': 'A principal finalises term results before publishing them.',
    'Attendance': 'A class teacher marks the morning register.',
    'Fee structures': 'A bursar adds the term\'s compulsory tuition fee.',
    'Fees': 'A bursar reviews a charge before bills are generated.',
    'Payments & receipts': 'An accountant records a bank transfer and prints a receipt.',
    'Financial reports': 'The owner reviews collection totals for one branch.',
    'Communication': 'An administrator drafts a notice for families.',
    'Reports': 'A head of year requests a term report.',
    'Library': 'A librarian lends a copy and later records its return.',
    'Organization': 'An owner updates the school logo and contact details.',
    'Calendar': 'An administrator adds a mid-term break.',
    'Notifications': 'A school administrator alerts a group about a closure.',
    'Audit': 'A principal checks who changed a student\'s section.',
    'Support': 'A bursar reports a failed online payment.',
    'Files & branding': 'An administrator uploads a new logo for the school.',
    'Legal': 'A parent accepts the current privacy notice.',
    'Forms': 'The school office publishes a trip consent form.',
    'Timetables': 'A timetable owner publishes the week\'s lessons.',
    'Other': 'A school configures a capability that does not fit another module.'
  };

  function riskOf(code) {
    if (/(_DELETE|_OVERRIDE|_UNLOCK|_REFUND|_REVERSE|_RESET_PASSWORD|_EXPORT|_VIEW_SENSITIVE)$/.test(code) || code === 'SCHOOL_DELETE') return 'high';
    if (/(_CREATE|_UPDATE|_RECORD|_MARK|_ISSUE|_RETURN|_SEND|_PUBLISH|_GENERATE)$/.test(code)) return 'medium';
    return 'low';
  }

  function actionOf(code) {
    var at = code.lastIndexOf('_');
    return at >= 0 ? code.slice(at + 1) : code;
  }

  function meaningOf(code) {
    var action = actionOf(code);
    return ACTION_MEANING[action] || 'Grants the capability described by the label. Read the module guide before granting it.';
  }

  function exampleOf(module) {
    return MODULE_EXAMPLE[module] || MODULE_EXAMPLE.Other;
  }

  function relatedCodes(code) {
    var at = code.lastIndexOf('_');
    var stem = at > 0 ? code.slice(0, at) : code;
    return (DOCS.permissionCodes || []).filter(function (c) {
      return c !== code && (c.slice(0, at) === stem || actionOf(c) === actionOf(code));
    }).slice(0, 6);
  }

  function permRow(code) {
    var label = plainLabel(code);
    var module = DOCS.permissionModule(code);
    var risk = riskOf(code);
    var roles = DOCS.roleHolds(code);
    var chips = roles.length
      ? roles.slice(0, 5).map(function (r) { return '<span class="perm-role">' + DOCS.escapeHtml(r.replace(/_/g, ' ').toLowerCase()) + '</span>'; }).join('') + (roles.length > 5 ? '<span class="perm-role none">+' + (roles.length - 5) + '</span>' : '')
      : '<span class="perm-role none">No seeded role</span>';

    return '<tr class="perm-row" data-code="' + code + '" data-module="' + DOCS.escapeHtml(module) + '" data-risk="' + risk + '" data-roles="' + roles.join(' ') + '">' +
        '<td><button type="button" class="perm-row-toggle" aria-expanded="false" aria-controls="perm-detail-' + code + '"><span class="perm-name">' + DOCS.escapeHtml(label) + '</span><span class="perm-code">' + code + '</span></button></td>' +
        '<td>' + DOCS.escapeHtml(module) + '</td>' +
        '<td><span class="risk ' + risk + '"></span>' + risk.charAt(0).toUpperCase() + risk.slice(1) + '</td>' +
        '<td><span class="perm-roles">' + chips + '</span></td>' +
      '</tr>' +
      '<tr class="perm-detail" id="perm-detail-' + code + '" hidden><td colspan="4">' +
        '<p><strong>What it allows.</strong> ' + DOCS.escapeHtml(meaningOf(code)) + '</p>' +
        '<p><strong>Illustrative example.</strong> ' + DOCS.escapeHtml(exampleOf(module)) + '</p>' +
        '<p><strong>Where it applies.</strong> Scope comes from the role assignment, not the code: whole school or one branch, optionally limited to a class, subject or student.</p>' +
        '<p><strong>Related codes.</strong> ' + relatedCodes(code).map(function (c) { return '<button type="button" class="linklike" data-perm-goto="' + c + '">' + c + '</button>'; }).join(', ') + '</p>' +
      '</td></tr>';
  }

  function filteredPermissions() {
    var search = $('#content [data-perm-search]');
    var moduleSelect = $('#content [data-perm-module]');
    var risk = $('#content [data-perm-risk]');
    var unassigned = $('#content [data-perm-unassigned]');
    var query = search ? search.value.trim().toLowerCase() : '';
    var module = moduleSelect ? moduleSelect.value : '';
    var onlyRisk = risk ? risk.checked : false;
    var onlyUnassigned = unassigned ? unassigned.checked : false;

    return (DOCS.permissionCodes || []).filter(function (code) {
      var label = plainLabel(code);
      var mod = DOCS.permissionModule(code);
      var roles = DOCS.roleHolds(code);
      if (module && mod !== module) return false;
      if (onlyRisk && riskOf(code) !== 'high') return false;
      if (onlyUnassigned && roles.length) return false;
      if (!query) return true;
      var haystack = (code + ' ' + label + ' ' + mod + ' ' + roles.join(' ')).toLowerCase();
      return query.split(/\s+/).every(function (t) { return haystack.indexOf(t) >= 0; });
    });
  }

  function renderPermissionTable() {
    var body = $('#content [data-perm-rows]');
    if (!body) return;
    var moduleSelect = $('#content [data-perm-module]');
    var codes = DOCS.permissionCodes || [];

    if (moduleSelect && !moduleSelect.getAttribute('data-filled')) {
      var modules = [];
      codes.forEach(function (code) {
        var m = DOCS.permissionModule(code);
        if (modules.indexOf(m) < 0) modules.push(m);
      });
      modules.sort(function (a, b) {
        var oa = DOCS.moduleOrder.indexOf(a), ob = DOCS.moduleOrder.indexOf(b);
        if (oa < 0) oa = 999;
        if (ob < 0) ob = 999;
        return oa - ob;
      });
      modules.forEach(function (m) {
        var opt = document.createElement('option');
        opt.value = m;
        opt.textContent = m;
        moduleSelect.appendChild(opt);
      });
      moduleSelect.setAttribute('data-filled', 'true');
    }

    body.innerHTML = codes.map(permRow).join('');

    var countEl = $('#content [data-perm-count]');
    var emptyEl = $('#content [data-perm-empty]');
    var visible = [];

    function refresh() {
      visible = filteredPermissions();
      var shown = {};
      visible.forEach(function (c) { shown[c] = true; });
      $$('.perm-row', body).forEach(function (row) {
        var keep = !!shown[row.getAttribute('data-code')];
        row.hidden = !keep;
        var detail = document.getElementById('perm-detail-' + row.getAttribute('data-code'));
        if (detail) detail.hidden = true;
        var btn = $('.perm-row-toggle', row);
        if (btn) btn.setAttribute('aria-expanded', 'false');
      });
      if (countEl) countEl.textContent = 'Showing ' + visible.length + ' of ' + codes.length + ' permissions';
      if (emptyEl) emptyEl.hidden = visible.length !== 0;
    }

    ['[data-perm-search]', '[data-perm-module]', '[data-perm-risk]', '[data-perm-unassigned]'].forEach(function (sel) {
      var el = $('#content ' + sel);
      if (!el) return;
      var evt = el.tagName === 'INPUT' && el.type === 'search' ? 'input' : 'change';
      el.addEventListener(evt, refresh);
    });

    body.addEventListener('click', function (event) {
      var toggle = event.target.closest ? event.target.closest('.perm-row-toggle') : null;
      if (toggle) {
        var row = toggle.closest('.perm-row');
        var code = row.getAttribute('data-code');
        var detail = document.getElementById('perm-detail-' + code);
        var open = toggle.getAttribute('aria-expanded') === 'true';
        toggle.setAttribute('aria-expanded', open ? 'false' : 'true');
        detail.hidden = open;
        return;
      }
      var goto = event.target.closest ? event.target.closest('[data-perm-goto]') : null;
      if (goto) {
        var target = goto.getAttribute('data-perm-goto');
        var input = $('#content [data-perm-search]');
        if (input) {
          input.value = target;
          refresh();
          var row = $('.perm-row[data-code="' + target + '"]', body);
          if (row) {
            row.scrollIntoView({ block: 'center' });
            var t = $('.perm-row-toggle', row);
            if (t && t.getAttribute('aria-expanded') !== 'true') t.click();
          }
        }
      }
    });

    var csv = $('#content [data-perm-csv]');
    if (csv) {
      csv.addEventListener('click', function () {
        var rows = [['Permission code', 'Plain-English name', 'Module', 'Impact', 'Seeded roles']];
        visible.forEach(function (code) {
          rows.push([code, plainLabel(code), DOCS.permissionModule(code), riskOf(code), DOCS.roleHolds(code).join(' ')]);
        });
        var text = rows.map(function (r) {
          return r.map(function (cell) { return '"' + String(cell).replace(/"/g, '""') + '"'; }).join(',');
        }).join('\r\n');
        var blob = new Blob([text], { type: 'text/csv;charset=utf-8' });
        var url = URL.createObjectURL(blob);
        var a = document.createElement('a');
        a.href = url;
        a.download = 'school-os-permissions.csv';
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        window.setTimeout(function () { URL.revokeObjectURL(url); }, 2000);
      });
    }

    var q = currentView.query && currentView.query.q;
    var role = currentView.query && currentView.query.role;
    var module = currentView.query && currentView.query.module;
    if (q) {
      var input = $('#content [data-perm-search]');
      if (input) input.value = q;
    }
    if (module && moduleSelect) moduleSelect.value = module;
    if (role) {
      var searchBox = $('#content [data-perm-search]');
      if (searchBox && !searchBox.value) searchBox.value = role;
    }

    refresh();
    if (q || role || module) {
      var table = $('#content .perm-table');
      if (table && currentView.anchor !== 'dictionary') {
        window.setTimeout(function () { table.scrollIntoView({ block: 'start' }); }, 50);
      }
    }
  }

  /* --------------------------------------------------------------- checklist */

  function initChecklists() {
    $$('[data-checklist]').forEach(function (shell) {
      var id = shell.getAttribute('data-checklist');
      var key = CHECK_KEY + id;
      var boxes = $$('input[data-step]', shell);
      var count = $('[data-count]', shell);
      var bar = $('[data-bar]', shell);
      var progress = $('.progress', shell);
      var saved = $('[data-saved]', shell);
      var savedState = {};

      try {
        var raw = read(key);
        if (raw) savedState = JSON.parse(raw) || {};
      } catch (e) { savedState = {}; }

      function update(message) {
        var done = 0;
        boxes.forEach(function (box) {
          if (box.checked) done++;
        });
        var total = boxes.length;
        if (count) count.textContent = done + ' of ' + total + ' complete';
        if (bar) bar.style.width = total ? Math.round((done / total) * 100) + '%' : '0%';
        if (progress) progress.setAttribute('aria-valuenow', String(total ? Math.round((done / total) * 100) : 0));
        if (saved && message) saved.textContent = message;
      }

      boxes.forEach(function (box) {
        var step = box.getAttribute('data-step');
        box.checked = !!savedState[step];
        box.addEventListener('change', function () {
          savedState[step] = box.checked;
          try { store(key, JSON.stringify(savedState)); } catch (e) { /* ignore */ }
          update('Saved in this browser.');
        });
      });

      var reset = $('[data-reset]', shell);
      if (reset) {
        reset.addEventListener('click', function () {
          savedState = {};
          remove(key);
          boxes.forEach(function (box) { box.checked = false; });
          update('Checklist reset.');
        });
      }

      update('');
      if (saved) saved.textContent = 'Stored in this browser only.';
    });
  }

  /* ---------------------------------------------------------- content extras */

  /* Role counts are derived from DOCS.permissionData, injected by docs-loader.js
     (or content-bundled.js for file://), never from hard-coded numbers. */
  function fillRoleCounts() {
    $$('#content [data-role-count]').forEach(function (el) {
      var role = el.getAttribute('data-role-count');
      if (role === 'SCHOOL_OWNER') { el.textContent = 'All permissions'; return; }
      if (!DOCS.roleCount) return;
      var n = DOCS.roleCount(role);
      el.textContent = n + ' permissions';
    });
  }

  function bindContentExtras() {
    fillRoleCounts();
    initChecklists();
    renderPermissionTable();
    $$('#content [data-open-search]').forEach(function (btn) {
      btn.addEventListener('click', function () { openSearch(); });
    });
  }

  /* ------------------------------------------------------------------- boot */

  function bindChrome() {
    var navToggle = $('[data-nav-toggle]');
    if (navToggle) navToggle.addEventListener('click', function () {
      if (document.body.classList.contains('nav-open')) closeNav(); else openNav();
    });
    $$('[data-close-nav]').forEach(function (el) { el.addEventListener('click', closeNav); });

    var themeBtns = $$('[data-theme-toggle]');
    themeBtns.forEach(function (btn) {
      btn.addEventListener('click', function () {
        var next = document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
        applyTheme(next);
        store(THEME_KEY, next);
      });
    });

    $$('[data-print]').forEach(function (btn) { btn.addEventListener('click', function () { window.print(); }); });

    $$('[data-copy-link]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        copyText(pageUrl(currentView.slug, '', currentView.query), btn);
      });
    });

    $$('[data-open-search]').forEach(function (btn) {
      btn.addEventListener('click', function () { openSearch(); });
    });

    var overlay = $('#search-overlay');
    if (overlay) {
      $$('[data-close-search]', overlay).forEach(function (el) {
        el.addEventListener('click', function () { closeSearch(); });
      });
    }

    var input = $('#search-input');
    if (input) {
      var timer = null;
      input.addEventListener('input', function () {
        window.clearTimeout(timer);
        timer = window.setTimeout(function () { renderSearch(input.value); }, 70);
      });
      input.addEventListener('keydown', function (event) {
        if (event.key === 'ArrowDown') { event.preventDefault(); selectResult(searchCursor + 1); }
        else if (event.key === 'ArrowUp') { event.preventDefault(); selectResult(searchCursor - 1); }
        else if (event.key === 'Enter') {
          var links = $$('#search-results .search-result');
          if (links.length) {
            event.preventDefault();
            (links[searchCursor >= 0 ? searchCursor : 0]).click();
            closeSearch();
          }
        } else if (event.key === 'Escape') {
          event.preventDefault();
          closeSearch();
        }
      });
    }

    $$('[data-search-example]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var value = btn.getAttribute('data-search-example');
        openSearch(value);
        renderSearch(value);
      });
    });

    document.addEventListener('keydown', function (event) {
      var target = event.target;
      var typing = target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.tagName === 'SELECT' || target.isContentEditable);
      if ((event.ctrlKey || event.metaKey) && String(event.key).toLowerCase() === 'k') {
        event.preventDefault();
        openSearch();
        return;
      }
      if (event.key === '/' && !typing) {
        event.preventDefault();
        openSearch();
        return;
      }
      if (event.key === 'Escape') {
        if (document.body.classList.contains('nav-open')) closeNav();
        var ov = $('#search-overlay');
        if (ov && !ov.hidden) closeSearch();
      }
    });

    window.addEventListener('hashchange', render);
  }

  function rebuild() {
    buildSidebar();
    buildIndex();
    render();
  }

  function boot() {
    buildSidebar();
    buildIndex();
    bindChrome();
    render();
    $$('[data-search-example]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var value = btn.getAttribute('data-search-example');
        openSearch(value);
        renderSearch(value);
      });
    });
  }

  window.DOCS_UI = { reload: rebuild };

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
