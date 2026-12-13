/* School OS Handbook — shared registry and small helpers.
   Classic script (no modules) so the handbook works from file://.
   Article bodies are rendered from content/*.json by content-renderer.js. */
(function () {
  'use strict';

  var DOCS = window.DOCS = window.DOCS || {};

  DOCS.version = '1.0';
  DOCS.published = '26 November 2026';
  DOCS.appName = (window.SCHOOL_OS_PLATFORM_THEME && window.SCHOOL_OS_PLATFORM_THEME.productName) || 'School OS';
  DOCS.productNote = 'School OS is the product name used by the application, the repository and this handbook.';

  DOCS.groups = [
    { id: 'start', title: 'Start here', order: 1, blurb: 'Orientation, setup and the shape of the system.' },
    { id: 'access', title: 'Roles & access', order: 2, blurb: 'Who can do what, and where it applies.' },
    { id: 'modules', title: 'Module guides', order: 3, blurb: 'Every screen in the product, one guide at a time, including Recruitment.' },
    { id: 'workflows', title: 'End-to-end workflows', order: 4, blurb: 'Complete jobs that cross several modules.' },
    { id: 'help', title: 'Help & reference', order: 5, blurb: 'Troubleshooting, FAQ, statuses and routes.' }
  ];

  DOCS.articles = [];

  /** Register an article. Later registration with the same slug replaces the earlier one. */
  DOCS.add = function (article) {
    if (!article || !article.slug) throw new Error('An article needs a slug');
    var existing = DOCS.articles.findIndex(function (a) { return a.slug === article.slug; });
    var record = {
      slug: article.slug,
      title: article.title || article.slug,
      group: article.group || 'start',
      order: typeof article.order === 'number' ? article.order : 999,
      summary: article.summary || '',
      body: article.body || '',
      evidence: article.evidence || 'Verified against application source',
      tags: article.tags || []
    };
    if (existing >= 0) DOCS.articles[existing] = record;
    else DOCS.articles.push(record);
    return record;
  };

  DOCS.groupById = function (id) {
    return DOCS.groups.find(function (g) { return g.id === id; }) || DOCS.groups[0];
  };

  /** Articles in sidebar order. */
  DOCS.ordered = function () {
    return DOCS.articles.slice().sort(function (a, b) {
      var ga = DOCS.groupById(a.group).order;
      var gb = DOCS.groupById(b.group).order;
      if (ga !== gb) return ga - gb;
      if (a.order !== b.order) return a.order - b.order;
      return a.title.localeCompare(b.title);
    });
  };

  DOCS.find = function (slug) {
    return DOCS.articles.find(function (a) { return a.slug === slug; }) || null;
  };

  /** Strip HTML for indexing and snippets. */
  DOCS.textOf = function (html) {
    var el = document.createElement('div');
    el.innerHTML = html;
    return (el.textContent || '').replace(/\s+/g, ' ').trim();
  };

  /** Turn a heading into a stable anchor. */
  DOCS.slugify = function (text) {
    return String(text)
      .toLowerCase()
      .replace(/&[a-z]+;/g, '')
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-+|-+$/g, '')
      .slice(0, 80) || 'section';
  };

  DOCS.escapeHtml = function (value) {
    return String(value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  };

  DOCS.escapeRegExp = function (value) {
    return String(value).replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  };
})();
