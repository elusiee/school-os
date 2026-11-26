/* Safe JSON block renderer. Classic script; builds HTML from plain data only.
   Every value is HTML-escaped before markup is applied, and JSON never carries
   raw HTML. Inline markup is limited to **bold**, *italic*, `code` and
   [label](target). */
(function () {
  'use strict';

  var DOCS = window.DOCS = window.DOCS || {};

  function esc(value) {
    return DOCS.escapeHtml(value == null ? '' : String(value));
  }

  /** Only same-page anchors, http(s) URLs and same-origin paths are rendered. */
  function safeHref(raw) {
    var value = String(raw == null ? '' : raw).trim();
    if (/^#\//.test(value)) return value;
    if (/^https?:\/\//i.test(value)) return value;
    if (/^\/(?!\/)/.test(value)) return value;
    return '';
  }

  function safeSrc(raw) {
    var value = String(raw == null ? '' : raw).trim();
    if (safeHref(value)) return value;
    if (/^[a-zA-Z0-9_][a-zA-Z0-9_./-]*$/.test(value)) return value;
    return '';
  }

  /** Parse already-escaped inline markup. */
  function parse(src, start, end) {
    var out = '';
    var i = start;
    while (i < end) {
      var c = src.charAt(i);

      if (c === '\\' && i + 1 < end) {
        out += src.charAt(i + 1);
        i += 2;
        continue;
      }
      if (c === '*' && src.charAt(i + 1) === '*') {
        var closeStrong = src.indexOf('**', i + 2);
        if (closeStrong !== -1 && closeStrong < end) {
          out += '<strong>' + parse(src, i + 2, closeStrong) + '</strong>';
          i = closeStrong + 2;
          continue;
        }
      }
      if (c === '*') {
        var closeEm = src.indexOf('*', i + 1);
        if (closeEm !== -1 && closeEm < end) {
          out += '<em>' + parse(src, i + 1, closeEm) + '</em>';
          i = closeEm + 1;
          continue;
        }
      }
      if (c === '`') {
        var closeCode = src.indexOf('`', i + 1);
        if (closeCode !== -1 && closeCode < end) {
          out += '<code>' + parse(src, i + 1, closeCode) + '</code>';
          i = closeCode + 1;
          continue;
        }
      }
      if (c === '[') {
        var mid = src.indexOf('](', i + 1);
        if (mid !== -1 && mid < end) {
          var closeLink = src.indexOf(')', mid + 2);
          if (closeLink !== -1 && closeLink < end) {
            var label = parse(src, i + 1, mid);
            var href = src.slice(mid + 2, closeLink).replace(/&amp;/g, '&');
            var safe = safeHref(href);
            out += safe ? '<a href="' + esc(safe) + '">' + label + '</a>' : label;
            i = closeLink + 1;
            continue;
          }
        }
      }
      out += c;
      i++;
    }
    return out;
  }

  DOCS.renderInline = function (text) {
    var escaped = esc(text);
    return parse(escaped, 0, escaped.length);
  };

  function inline(value) {
    return DOCS.renderInline(value == null ? '' : String(value));
  }

  function plain(text) {
    return String(text == null ? '' : text).replace(/[*`\[\]\\]/g, '');
  }

  function headingId(block) {
    if (block.id) return esc(block.id);
    return esc(typeof DOCS.slugify === 'function' ? DOCS.slugify(plain(block.text)) : 'section');
  }

  function renderHeading(block) {
    var level = [2, 3, 4].indexOf(Number(block.level)) >= 0 ? Number(block.level) : 2;
    return '<h' + level + ' id="' + headingId(block) + '">' + inline(block.text) + '</h' + level + '>';
  }

  function renderParagraph(block) {
    var cls = block.class ? ' class="' + esc(block.class) + '"' : '';
    return '<p' + cls + '>' + inline(block.text) + '</p>';
  }

  function renderList(block) {
    var tag = block.ordered ? 'ol' : 'ul';
    var items = (block.items || []).map(function (item) {
      return '<li>' + inline(item) + '</li>';
    }).join('\n');
    return '<' + tag + '>' + items + '</' + tag + '>';
  }

  /** Steps are stored as "**Title** body"; an optional ⟦start:N⟧ prefix keeps
      the CSS counter offset from the authored pages. */
  function renderSteps(block) {
    var items = (block.items || []).slice();
    var style = '';
    if (items.length) {
      var match = /^⟦start:(\d+)⟧\s*/.exec(items[0]);
      if (match) {
        style = ' style="counter-reset: step ' + Number(match[1]) + '"';
        items[0] = items[0].slice(match[0].length);
      }
    }
    var html = items.map(function (item) {
      var text = String(item == null ? '' : item);
      var strong = /^\*\*([\s\S]*?)\*\*/.exec(text);
      if (!strong) return '<li><p>' + inline(text) + '</p></li>';
      return '<li><strong>' + inline(strong[1]) + '</strong><p>' + inline(text.slice(strong[0].length)) + '</p></li>';
    }).join('\n');
    return '<ol class="steps"' + style + '>' + html + '</ol>';
  }

  function renderTable(block) {
    var cls = block.class ? ' class="' + esc(block.class) + '"' : '';
    var head = (block.headers || []).map(function (cell) {
      return '<th>' + inline(cell) + '</th>';
    }).join('');
    var body = (block.rows || []).map(function (row) {
      return '<tr>' + (row || []).map(function (cell) { return '<td>' + inline(cell) + '</td>'; }).join('') + '</tr>';
    }).join('\n');
    return '<div class="table-wrap"><table' + cls + '><thead><tr>' + head + '</tr></thead>\n<tbody>'
      + body + '</tbody></table></div>';
  }

  function renderCallout(block) {
    var allowed = { note: 1, tip: 1, warning: 1, evidence: 1 };
    var tone = allowed[block.tone] ? block.tone : 'note';
    var parts = [];
    if (block.title) parts.push('<p class="callout-title">' + inline(block.title) + '</p>');
    (block.paragraphs || []).forEach(function (p) { parts.push('<p>' + inline(p) + '</p>'); });
    return '<div class="callout ' + tone + '">' + parts.join('\n') + '</div>';
  }

  function renderFigure(block) {
    var src = safeSrc(block.src);
    var alt = esc(block.alt);
    return '<figure><img class="diagram" src="' + src + '" alt="' + alt + '">\n'
      + '<figcaption>' + inline(block.caption) + '</figcaption></figure>';
  }

  function renderFaq(block) {
    return (block.items || []).map(function (item) {
      var raw = String(item.body == null ? '' : item.body);
      var sameLine = /^⟦inline⟧/.test(raw);
      if (sameLine) raw = raw.slice('⟦inline⟧'.length);
      var body = raw.split(/\n\n+/).map(function (p) {
        return '<p>' + inline(p) + '</p>';
      }).join('\n');
      return '<details class="faq"><summary>' + inline(item.summary) + '</summary><div class="faq-body">'
        + (sameLine ? '' : '\n') + body + '</div></details>';
    }).join('\n');
  }

  function renderCode(block) {
    return '<pre><code>' + esc(block.text) + '</code></pre>';
  }

  function unescapeMarkdown(text) {
    return String(text == null ? '' : text).replace(/\\([*`\[\]\\_])/g, '$1');
  }

  function isRoleCard(kicker) {
    return /^[A-Z][A-Z_]+$/.test(unescapeMarkdown(kicker));
  }

  function cardBody(body) {
    var text = String(body == null ? '' : body);
    if (/\n/.test(text)) {
      return '<ul class="small">' + text.split(/\n+/).map(function (line) {
        return '<li>' + inline(line) + '</li>';
      }).join('\n') + '</ul>';
    }
    return '<p>' + inline(text) + '</p>';
  }

  function renderCard(card, roleGrid) {
    var href = safeHref(card.href || '');
    var tag = href ? 'a' : 'div';
    var attrs = href ? ' href="' + esc(href) + '"' : '';
    var html = '<' + tag + ' class="card"' + attrs + '>';
    if (roleGrid && isRoleCard(card.kicker)) {
      var roleCode = unescapeMarkdown(card.kicker);
      var hasBadgeInTitle = /\*\*Built-in\*\*/.test(String(card.title || ''));
      var sep = hasBadgeInTitle ? '\n' : '';
      html += '<h3>' + inline(card.title) + '</h3>' + sep
        + '<span class="role-code">' + esc(roleCode) + '</span>' + sep
        + cardBody(card.body);
      if (!hasBadgeInTitle) {
        html += '<div class="role-meta"><span class="badge brand">Built-in</span>'
          + '<span class="badge" data-role-count="' + esc(roleCode) + '">'
          + (roleCode === 'SCHOOL_OWNER' ? 'All permissions' : '') + '</span></div>';
      }
    } else {
      var sep = /\n/.test(String(card.body || '')) ? '\n' : '';
      var parts = [];
      if (card.kicker) parts.push('<p class="card-kicker">' + inline(card.kicker) + '</p>');
      parts.push('<h3>' + inline(card.title) + '</h3>');
      parts.push(cardBody(card.body));
      html += parts.join(sep);
    }
    return html + '</' + tag + '>';
  }

  function renderCards(block) {
    var cards = block.cards || [];
    var roleGrid = cards.length > 0 && cards.every(function (card) { return isRoleCard(card.kicker); });
    var cls = roleGrid ? 'role-grid' : (block.type === 'twoCol' ? 'two-col' : 'card-grid');
    return '<div class="' + cls + '">' + cards.map(function (card) {
      return renderCard(card, roleGrid);
    }).join('\n') + '</div>';
  }

  function renderHero(block) {
    var parts = [];
    if (block.eyebrow) parts.push('<p class="eyebrow">' + inline(block.eyebrow) + '</p>');
    parts.push('<h1>' + inline(block.title) + '</h1>');
    parts.push('<p>' + inline(block.text) + '</p>');
    parts.push('<div class="hero-actions">' + (block.actions || []).map(function (action) {
      var href = safeHref(action.href || '');
      return '<a class="button' + (action.primary ? ' primary' : '') + '" href="' + esc(href) + '">'
        + inline(action.label) + '</a>';
    }).join('\n') + '</div>');
    return '<div class="hero">' + parts.join('\n') + '</div>';
  }

  function renderChecklist(block) {
    var steps = block.steps || [];
    var items = steps.map(function (step) {
      return '<li><label><input type="checkbox" data-step="' + esc(step.id) + '">'
        + '<span class="item-text"><span class="item-title">' + inline(step.title)
        + (step.optional ? ' <span class="badge plain">Optional</span>' : '')
        + '</span><span class="item-meta">' + inline(step.meta) + '</span></span></label></li>';
    }).join('\n');
    var parts = [
      '<div class="checklist-head"><h3>First-time setup</h3>\n'
        + '<span class="checklist-count" data-count>0 of ' + steps.length + ' complete</span></div>',
      '<div class="progress" role="progressbar" aria-label="Setup progress" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0">'
        + '<div class="progress-bar" data-bar></div></div>',
      '<ul class="checklist">' + items + '</ul>',
      '<div class="checklist-actions">'
        + '<button type="button" class="button" data-reset>Reset checklist</button>'
        + '<span class="checklist-saved" data-saved></span></div>'
    ];
    return '<div class="checklist-shell" data-checklist="' + esc(block.id) + '">' + parts.join('\n') + '</div>';
  }

  /** The interactive dictionary is data-driven; app.js binds these hooks. */
  function renderPermissionTable() {
    return '<div class="permission-tools">'
      + '<input type="search" data-perm-search placeholder="Search code, name or module&hellip;" aria-label="Filter permissions">\n'
      + '<select data-perm-module aria-label="Filter by module"><option value="">All modules</option></select>\n'
      + '<label class="toggle"><input type="checkbox" data-perm-risk> High impact only</label>\n'
      + '<label class="toggle"><input type="checkbox" data-perm-unassigned> Not in a seeded role</label></div>\n'
      + '<p class="permission-count"><span data-perm-count>Loading&hellip;</span>\n'
      + '<button type="button" class="linklike" data-perm-csv>Download CSV</button></p>\n'
      + '<div class="table-wrap"><table class="perm-table"><thead><tr>'
      + '<th>Permission</th><th>Module</th><th>Impact</th><th>Seeded roles</th>'
      + '</tr></thead>\n<tbody data-perm-rows></tbody></table></div>\n'
      + '<div class="perm-empty" data-perm-empty hidden>No permissions match those filters. Clear the search or choose a different module.</div>';
  }

  function renderBlock(block) {
    if (!block || typeof block !== 'object') return '';
    switch (block.type) {
      case 'heading': return renderHeading(block);
      case 'paragraph': return renderParagraph(block);
      case 'lead': return '<p class="lead">' + inline(block.text) + '</p>';
      case 'list': return renderList(block);
      case 'steps': return renderSteps(block);
      case 'table': return renderTable(block);
      case 'callout': return renderCallout(block);
      case 'figure': return renderFigure(block);
      case 'faq': return renderFaq(block);
      case 'code': return renderCode(block);
      case 'cardGrid':
      case 'twoCol': return renderCards(block);
      case 'hero': return renderHero(block);
      case 'checklist': return renderChecklist(block);
      case 'permissionTable': return renderPermissionTable();
      default:
        return block.text ? '<p>' + inline(block.text) + '</p>' : '';
    }
  }

  DOCS.renderBlocks = function (blocks) {
    if (!Array.isArray(blocks)) return '';
    return blocks.map(renderBlock).join('\n');
  };
})();
