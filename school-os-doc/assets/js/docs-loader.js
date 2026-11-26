/* JSON content loader. Classic script; loaded after content-bundled.js,
   content-renderer.js and app.js is loaded after this file.

   On http(s) it fetches content/data/permissions.json, content/manifest.json and
   every content/<slug>.json, registers the articles from their blocks and asks
   the UI to rebuild. On file:// or on any fetch error it does nothing, leaving
   the bundled fallback visible. */
(function () {
  'use strict';

  var DOCS = window.DOCS;
  if (!DOCS || typeof DOCS.add !== 'function' || typeof DOCS.renderBlocks !== 'function') return;

  function urlFor(relative) {
    var base = (window.location && window.location.href) || 'http://localhost/';
    try { return new URL(relative, base).href; } catch (e) { return relative; }
  }

  function loadJson(relative) {
    if (typeof window.fetch !== 'function') return Promise.reject(new Error('fetch unavailable'));
    return window.fetch(urlFor(relative), {
      credentials: 'same-origin',
      headers: { 'Accept': 'application/json' },
      cache: 'no-cache'
    }).then(function (response) {
      if (!response || !response.ok) throw new Error('Failed to load ' + relative);
      return response.json();
    });
  }

  function assignPermissions(data) {
    if (!data || !Array.isArray(data.permissionCodes)) return false;
    DOCS.permissionData = data;
    DOCS.permissionCodes = data.permissionCodes;
    DOCS.permissionLabels = data.permissionLabels || {};
    DOCS.moduleOrder = data.moduleOrder || [];
    DOCS.roleOrder = data.roleOrder || [];
    DOCS.roleInfo = data.roleInfo || {};
    DOCS.roleGrants = data.roleGrants || {};
    DOCS.permissionModule = function (code) {
      return data.permissionModule && data.permissionModule[code] ? data.permissionModule[code] : 'Other';
    };
    DOCS.roleHolds = function (code) {
      return data.roleHolds && data.roleHolds[code] ? data.roleHolds[code].slice() : [];
    };
    DOCS.roleCount = function (role) {
      return data.roleCount && typeof data.roleCount[role] === 'number' ? data.roleCount[role] : 0;
    };
    return true;
  }

  function reloadUi(attempt) {
    if (window.DOCS_UI && typeof window.DOCS_UI.reload === 'function') {
      window.DOCS_UI.reload();
      return;
    }
    // app.js is the next script tag; wait briefly if the fetch beat it.
    if ((attempt || 0) < 50 && typeof window.setTimeout === 'function') {
      window.setTimeout(function () { reloadUi((attempt || 0) + 1); }, 10);
    }
  }

  function load() {
    var protocol = window.location ? window.location.protocol : '';
    if (!/^https?:$/i.test(protocol)) return;

    Promise.all([loadJson('content/data/permissions.json'), loadJson('content/manifest.json')])
      .then(function (results) {
        assignPermissions(results[0]);
        var manifest = Array.isArray(results[1]) ? results[1] : [];
        if (!manifest.length) throw new Error('Empty content manifest');
        return Promise.all(manifest.map(function (entry) {
          if (!entry || !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(entry.slug || '')) return null;
          return loadJson('content/' + entry.slug + '.json');
        }));
      })
      .then(function (articles) {
        var registered = [];
        articles.forEach(function (article) {
          if (!article || !article.slug) return;
          registered.push(DOCS.add({
            slug: article.slug,
            title: article.title,
            group: article.group,
            order: article.order,
            summary: article.summary,
            evidence: article.evidence,
            tags: article.tags || [],
            body: DOCS.renderBlocks(article.blocks || [])
          }));
        });
        if (!registered.length) throw new Error('No articles loaded');
        DOCS.source = 'json';
        reloadUi();
      })
      .catch(function () {
        // Keep the bundled fallback: a partial or failed load must never blank the handbook.
      });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', load);
  else load();
})();
