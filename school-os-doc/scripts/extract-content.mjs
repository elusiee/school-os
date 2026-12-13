/* Generate JSON content, the manifest, permission data, the file:// fallback
   bundle and a review log from the authored content-*.js files.

   Usage: node scripts/extract-content.mjs

   jsdom is resolved from ../school-os-frontend/node_modules/jsdom (an existing
   development dependency of the sibling frontend). Nothing is written outside
   school-os-doc. */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const rootDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const jsDir = path.join(rootDir, 'assets', 'js');
const contentDir = path.join(rootDir, 'content');
const dataDir = path.join(contentDir, 'data');

let JSDOM;
try {
  const requireFromFrontend = createRequire(path.join(rootDir, '..', 'school-os-frontend', 'package.json'));
  ({ JSDOM } = requireFromFrontend('jsdom'));
} catch (error) {
  console.error('jsdom is required to extract content. It is resolved from '
    + '../school-os-frontend/node_modules/jsdom. ' + (error && error.message ? error.message : error));
  process.exit(1);
}

/* ------------------------------------------------------------------ load */
const sandbox = {
  window: {
    DOCS: null,
    location: { href: 'http://localhost/' },
    addEventListener() {}
  },
  document: new JSDOM('<!doctype html><html><body></body></html>').window.document,
  console,
  URL,
  Promise
};
sandbox.window.window = sandbox.window;
sandbox.globalThis = sandbox;
vm.createContext(sandbox);

function run(filename) {
  const source = fs.readFileSync(path.join(jsDir, filename), 'utf8');
  vm.runInContext(source, sandbox, { filename });
}

run('docs-core.js');
sandbox.DOCS = sandbox.window.DOCS;
const authoredFiles = fs.readdirSync(jsDir)
  .filter((name) => /^content-.*\.js$/.test(name) && name !== 'content-bundled.js')
  .sort();
for (const filename of authoredFiles) run(filename);
run('content-renderer.js');

const DOCS = sandbox.window.DOCS;
const articles = DOCS.articles.slice();
if (articles.length !== 75) {
  throw new Error('Expected 75 authored articles, found ' + articles.length);
}

/* ---------------------------------------------------------------- warnings */
const warnings = [];
let currentSlug = '';
function warn(message) {
  warnings.push('[' + (currentSlug || 'global') + '] ' + message);
}
function hasClass(el, name) {
  return el.classList && el.classList.contains(name);
}
function childByClass(el, name) {
  return Array.from(el.children).find((child) => hasClass(child, name)) || null;
}
function checkAttrs(el, allowed) {
  for (const attr of Array.from(el.attributes)) {
    if (attr.name !== 'class' && !allowed.includes(attr.name)) {
      warn('attribute ' + attr.name + '="' + attr.value + '" on <' + el.tagName.toLowerCase() + '> not represented');
    }
  }
}

/* ----------------------------------------------------------- inline markup */
function collapse(value) {
  return String(value || '').replace(/\s+/g, ' ');
}
function escapeMarkdown(value) {
  return collapse(value)
    .replace(/\\/g, '\\\\')
    .replace(/\*/g, '\\*')
    .replace(/_/g, '\\_')
    .replace(/`/g, '\\`')
    .replace(/\[/g, '\\[')
    .replace(/\]/g, '\\]');
}
function renderInlineNode(child) {
  if (child.nodeType === 3) return escapeMarkdown(child.nodeValue);
  if (child.nodeType !== 1) return '';
  const tag = child.tagName.toLowerCase();
  const cls = String(child.className || '');
  const inner = inlineFromDom(child);
  switch (tag) {
    case 'strong':
    case 'b':
      return '**' + inner + '**';
    case 'em':
    case 'i':
      return '*' + inner + '*';
    case 'code':
      return '`' + inner.replace(/`/g, '') + '`';
    case 'kbd':
      warn('inline <kbd> rendered as code');
      return '`' + inner + '`';
    case 'a': {
      const href = child.getAttribute('href') || '';
      if (!/^#\//.test(href) && !/^https?:\/\//i.test(href)) {
        warn('unsafe link target dropped: ' + href);
        return inner;
      }
      return '[' + inner + '](' + href + ')';
    }
    case 'span':
      if (/\brisk\b/.test(cls) && !inner) {
        warn('decorative <span class="' + cls + '"> dropped');
        return '';
      }
      if (/\bbadge\b/.test(cls)) {
        warn('inline badge class rendered as bold text: ' + cls);
        return '**' + inner + '**';
      }
      return inner;
    case 'br':
      return ' ';
    case 'p':
    case 'div':
      return inner;
    case 'svg':
      warn('decorative inline <svg> dropped');
      return '';
    default:
      warn('inline <' + tag + '> flattened to text');
      return inner;
  }
}

function inlineFromDom(node) {
  let out = '';
  for (const child of Array.from(node.childNodes)) out += renderInlineNode(child);
  return out;
}

/* ------------------------------------------------------------- block makers */
function inline(el) {
  return inlineFromDom(el);
}

function headingBlock(el) {
  checkAttrs(el, ['id']);
  if (!el.id) warn('heading has no id; renderer derives one from its text');
  const block = { type: 'heading', level: Number(el.tagName.charAt(1)), text: inline(el) };
  if (el.id) block.id = el.id;
  return [block];
}

function paragraphBlock(el) {
  checkAttrs(el, []);
  const cls = String(el.className || '').trim();
  const block = { type: 'paragraph', text: inline(el) };
  if (cls) block.class = cls;
  return [block];
}

function listBlock(el, ordered) {
  checkAttrs(el, []);
  return [{
    type: 'list',
    ordered: !!ordered,
    items: Array.from(el.children).filter((child) => child.tagName === 'LI').map(inline)
  }];
}

function stepText(li) {
  const strong = Array.from(li.children).find((child) => child.tagName === 'STRONG');
  if (!strong) return inline(li);
  let out = '';
  for (const child of Array.from(li.childNodes)) {
    if (child === strong) out += '**' + inlineFromDom(strong) + '**';
    else out += renderInlineNode(child);
  }
  return out;
}

function stepsBlock(el) {
  checkAttrs(el, ['style']);
  const style = el.getAttribute('style') || '';
  const match = /counter-reset:\s*step\s+(\d+)/.exec(style);
  const items = Array.from(el.children).filter((child) => child.tagName === 'LI').map(stepText);
  if (match) {
    items[0] = '⟦start:' + Number(match[1]) + '⟧' + items[0];
    warn('style="' + collapse(style) + '" preserved as a step counter start marker');
  } else if (style) {
    warn('unhandled style on steps: ' + collapse(style));
  }
  return [{ type: 'steps', items }];
}

function tableBlock(wrapper) {
  checkAttrs(wrapper, []);
  const table = wrapper.tagName === 'TABLE' ? wrapper : wrapper.querySelector('table');
  if (!table) {
    warn('table wrapper without a table converted to a paragraph');
    return paragraphBlock(wrapper);
  }
  checkAttrs(table, []);
  const thead = table.querySelector('thead');
  const tbody = table.querySelector('tbody');
  const headers = thead ? Array.from(thead.querySelectorAll('th')).map(inline) : [];
  const rows = tbody ? Array.from(tbody.querySelectorAll('tr')).map((tr) =>
    Array.from(tr.children).filter((td) => td.tagName === 'TD').map(inline)) : [];
  const cls = String(table.className || '').trim();
  const block = { type: 'table', headers, rows };
  if (cls) block.class = cls;
  return [block];
}

function calloutBlock(el, tone, title, paragraphs) {
  const block = { type: 'callout', tone, paragraphs };
  if (title) block.title = title;
  return [block];
}

function calloutFromDiv(el) {
  checkAttrs(el, []);
  const classes = String(el.className || '').split(/\s+/);
  let tone = classes.find((name) => ['note', 'tip', 'warning', 'evidence', 'danger'].includes(name)) || 'note';
  if (tone === 'danger') {
    warn('callout tone "danger" mapped to "warning" (schema allows note/tip/warning/evidence)');
    tone = 'warning';
  }
  const titleEl = childByClass(el, 'callout-title');
  const paragraphs = Array.from(el.children)
    .filter((child) => child !== titleEl && child.tagName === 'P')
    .map(inline);
  for (const child of Array.from(el.children)) {
    if (child !== titleEl && child.tagName !== 'P') {
      warn('callout child <' + child.tagName.toLowerCase() + '> flattened into text');
      paragraphs.push(inline(child));
    }
  }
  return calloutBlock(el, tone, titleEl ? inline(titleEl) : '', paragraphs);
}

function shotSlotBlock(el) {
  checkAttrs(el, []);
  const svg = el.querySelector('svg');
  if (svg) warn('shot-slot icon <svg> (aria-hidden) dropped; text preserved');
  const titleEl = el.querySelector('.shot-title');
  const paragraphs = Array.from(el.querySelectorAll('p'))
    .filter((p) => p !== titleEl)
    .map(inline);
  if (titleEl) {
    const title = '**' + inline(titleEl) + '**';
    paragraphs[0] = title + (paragraphs[0] || '');
  }
  return calloutBlock(el, 'note', '', paragraphs);
}

function figureBlock(el) {
  checkAttrs(el, []);
  const img = el.querySelector('img');
  const caption = el.querySelector('figcaption');
  if (img) checkAttrs(img, ['src', 'alt', 'class']);
  if (caption) checkAttrs(caption, []);
  if (!img) warn('figure without <img> could not be represented');
  return [{
    type: 'figure',
    src: img ? (img.getAttribute('src') || '') : '',
    alt: img ? (img.getAttribute('alt') || '') : '',
    caption: caption ? inline(caption) : ''
  }];
}

function faqItem(el) {
  checkAttrs(el, ['open']);
  if (el.hasAttribute('open')) warn('faq <details open> state not representable; rendered closed');
  const summary = el.querySelector('summary');
  const body = childByClass(el, 'faq-body');
  const paragraphs = body ? Array.from(body.children).map(inline) : [];
  for (const child of Array.from(body ? body.children : [])) {
    if (child.tagName !== 'P') warn('faq body child <' + child.tagName.toLowerCase() + '> flattened');
  }
  const lineBreakBeforeBody = !!(body && body.firstChild && body.firstChild.nodeType === 3
    && /\n/.test(body.firstChild.nodeValue));
  return {
    summary: summary ? inline(summary) : '',
    body: (lineBreakBeforeBody ? '' : '⟦inline⟧') + paragraphs.join('\n\n')
  };
}

function codeBlock(el) {
  const code = el.tagName === 'PRE' ? el.querySelector('code') : el;
  checkAttrs(el, []);
  return [{ type: 'code', text: code ? code.textContent : el.textContent }];
}

function cardFromEl(el) {
  const roleCard = hasClass(el, 'role-card');
  if (roleCard) checkAttrs(el, []);
  const kickerEl = childByClass(el, 'card-kicker') || childByClass(el, 'role-code');
  const titleEl = Array.from(el.children).find((child) => child.tagName === 'H3');
  const bodyLines = [];
  for (const child of Array.from(el.children)) {
    if (child === kickerEl || child === titleEl) continue;
    if (hasClass(child, 'role-meta')) continue;
    if (child.tagName === 'P') bodyLines.push(inline(child));
    else if (child.tagName === 'UL' || child.tagName === 'OL') {
      warn('nested list inside card flattened to lines');
      Array.from(child.children).forEach((li) => bodyLines.push(inline(li)));
    } else if (child.nodeType === 1) {
      warn('card child <' + child.tagName.toLowerCase() + '> flattened to text');
      bodyLines.push(inline(child));
    }
  }
  const card = {
    title: titleEl ? inline(titleEl) : '',
    body: bodyLines.join('\n')
  };
  if (kickerEl) card.kicker = inline(kickerEl);
  const href = el.getAttribute('href');
  if (href) card.href = href;
  return card;
}

function cardGridBlock(el, type) {
  checkAttrs(el, []);
  const cards = Array.from(el.children)
    .filter((child) => child.tagName === 'A' || child.tagName === 'DIV')
    .map((child) => cardFromEl(child));
  return [{ type, cards }];
}

function heroBlock(el) {
  checkAttrs(el, []);
  const eyebrow = childByClass(el, 'eyebrow');
  const title = el.querySelector('h1');
  const actionsHost = childByClass(el, 'hero-actions');
  const text = Array.from(el.children).find((child) => child.tagName === 'P' && child !== eyebrow);
  const actions = actionsHost ? Array.from(actionsHost.querySelectorAll('a')).map((a) => {
    checkAttrs(a, ['href', 'class']);
    const cls = String(a.className || '');
    const action = { label: inline(a), href: a.getAttribute('href') || '' };
    if (/\bprimary\b/.test(cls)) action.primary = true;
    return action;
  }) : [];
  const block = { type: 'hero', title: title ? inline(title) : '', text: text ? inline(text) : '', actions };
  if (eyebrow) block.eyebrow = inline(eyebrow);
  return [block];
}

function checklistBlock(el) {
  checkAttrs(el, ['data-checklist']);
  const steps = Array.from(el.querySelectorAll('.checklist > li')).map((li) => {
    const input = li.querySelector('input[data-step]');
    const titleEl = li.querySelector('.item-title');
    const metaEl = li.querySelector('.item-meta');
    const badge = titleEl ? titleEl.querySelector('.badge') : null;
    const optional = !!badge;
    let title = '';
    if (titleEl) {
      if (badge) warn('checklist optional badge represented by the optional flag');
      const clone = titleEl.cloneNode(true);
      const clonedBadge = clone.querySelector('.badge');
      if (clonedBadge) clonedBadge.parentNode.removeChild(clonedBadge);
      title = inline(clone);
    }
    const step = {
      id: input ? (input.getAttribute('data-step') || '') : '',
      title: title.trim(),
      meta: metaEl ? inline(metaEl) : ''
    };
    if (optional) step.optional = true;
    return step;
  });
  return [{ type: 'checklist', id: el.getAttribute('data-checklist') || 'setup', steps }];
}

/* -------------------------------------------------------------- conversion */
function convertBody(body) {
  const parsed = new JSDOM('<!doctype html><html><body><main>' + body + '</main></body></html>');
  const root = parsed.window.document.querySelector('main');
  const nodes = Array.from(root.children);
  const blocks = [];
  let i = 0;
  while (i < nodes.length) {
    const el = nodes[i];
    const tag = el.tagName.toLowerCase();
    const cls = String(el.className || '');

    if (tag === 'div' && hasClass(el, 'permission-tools')) {
      checkAttrs(el, []);
      let next = i + 1;
      if (next < nodes.length && hasClass(nodes[next], 'permission-count')) next++;
      if (next < nodes.length && hasClass(nodes[next], 'table-wrap')
        && nodes[next].querySelector('table.perm-table')) next++;
      if (next < nodes.length && hasClass(nodes[next], 'perm-empty')) next++;
      blocks.push({ type: 'permissionTable' });
      i = next;
      continue;
    }

    if (tag === 'details' && hasClass(el, 'faq')) {
      const items = [];
      while (i < nodes.length && nodes[i].tagName === 'DETAILS' && hasClass(nodes[i], 'faq')) {
        items.push(faqItem(nodes[i]));
        i++;
      }
      blocks.push({ type: 'faq', items });
      continue;
    }

    if (tag === 'div' && hasClass(el, 'role-card')) {
      const cards = [];
      while (i < nodes.length && nodes[i].tagName === 'DIV' && hasClass(nodes[i], 'role-card')) {
        cards.push(cardFromEl(nodes[i]));
        i++;
      }
      blocks.push({ type: 'cardGrid', cards });
      continue;
    }

    if (/^h[234]$/.test(tag)) {
      blocks.push(...headingBlock(el));
    } else if (tag === 'p' && hasClass(el, 'lead')) {
      checkAttrs(el, []);
      blocks.push({ type: 'lead', text: inline(el) });
    } else if (tag === 'p') {
      blocks.push(...paragraphBlock(el));
    } else if (tag === 'ul' && hasClass(el, 'checklist')) {
      warn('standalone checklist list ignored (expected inside .checklist-shell)');
      blocks.push(...listBlock(el, false));
    } else if (tag === 'ul') {
      blocks.push(...listBlock(el, false));
    } else if (tag === 'ol' && hasClass(el, 'steps')) {
      blocks.push(...stepsBlock(el));
    } else if (tag === 'ol') {
      blocks.push(...listBlock(el, true));
    } else if (tag === 'div' && hasClass(el, 'table-wrap')) {
      blocks.push(...tableBlock(el));
    } else if (tag === 'table') {
      blocks.push(...tableBlock(el));
    } else if (tag === 'figure') {
      blocks.push(...figureBlock(el));
    } else if (tag === 'div' && /\bcallout\b/.test(cls)) {
      blocks.push(...calloutFromDiv(el));
    } else if (tag === 'div' && hasClass(el, 'shot-slot')) {
      blocks.push(...shotSlotBlock(el));
    } else if (tag === 'pre') {
      blocks.push(...codeBlock(el));
    } else if (tag === 'div' && hasClass(el, 'card-grid')) {
      blocks.push(...cardGridBlock(el, 'cardGrid'));
    } else if (tag === 'div' && hasClass(el, 'two-col')) {
      blocks.push(...cardGridBlock(el, 'twoCol'));
    } else if (tag === 'div' && hasClass(el, 'role-grid')) {
      blocks.push(...cardGridBlock(el, 'cardGrid'));
    } else if (tag === 'div' && hasClass(el, 'hero')) {
      blocks.push(...heroBlock(el));
    } else if (tag === 'div' && hasClass(el, 'checklist-shell')) {
      blocks.push(...checklistBlock(el));
    } else {
      warn('top-level <' + tag + (cls ? '.' + cls.trim().replace(/\s+/g, '.') : '') + '> not represented; children converted');
      const children = Array.from(el.children);
      if (children.length) children.forEach((child) => blocks.push(...convertBody(child.outerHTML)));
      else if (el.textContent.trim()) blocks.push({ type: 'paragraph', text: inline(el) });
    }
    i++;
  }
  return blocks;
}

/* -------------------------------------------------------------- write JSON */
fs.mkdirSync(dataDir, { recursive: true });

const codeList = DOCS.permissionCodes;
const roleList = DOCS.roleOrder;
const permissions = {
  permissionCodes: codeList.slice(),
  permissionLabels: Object.assign({}, DOCS.permissionLabels),
  permissionModule: Object.fromEntries(codeList.map((code) => [code, DOCS.permissionModule(code)])),
  moduleOrder: DOCS.moduleOrder.slice(),
  roleOrder: roleList.slice(),
  roleInfo: JSON.parse(JSON.stringify(DOCS.roleInfo)),
  roleGrants: JSON.parse(JSON.stringify(DOCS.roleGrants)),
  roleHolds: Object.fromEntries(codeList.map((code) => [code, DOCS.roleHolds(code)])),
  roleCount: Object.fromEntries(roleList.map((role) => [role, DOCS.roleCount(role)]))
};
fs.writeFileSync(path.join(dataDir, 'permissions.json'), JSON.stringify(permissions, null, 2) + '\n');

const blocksBySlug = {};
const manifest = DOCS.ordered().map((article) => ({
  slug: article.slug,
  title: article.title,
  group: article.group,
  order: article.order,
  summary: article.summary,
  evidence: article.evidence,
  tags: article.tags
}));
for (const article of articles) {
  currentSlug = article.slug;
  const blocks = convertBody(article.body);
  blocksBySlug[article.slug] = blocks;
  const json = {
    slug: article.slug,
    title: article.title,
    group: article.group,
    order: article.order,
    summary: article.summary,
    evidence: article.evidence,
    tags: article.tags,
    blocks
  };
  fs.writeFileSync(path.join(contentDir, article.slug + '.json'), JSON.stringify(json, null, 2) + '\n');
}
currentSlug = '';
fs.writeFileSync(path.join(contentDir, 'manifest.json'), JSON.stringify(manifest, null, 2) + '\n');

/* ---------------------------------------------------------- bundled bundle */
/* Read the emitted JSON back so the fallback is byte-for-byte the JSON view. */
const storedPermissions = JSON.parse(fs.readFileSync(path.join(dataDir, 'permissions.json'), 'utf8'));
const bundle = [];
bundle.push('/* Generated by scripts/extract-content.mjs — file:// fallback. Do not edit by hand. */');
bundle.push('(function () {');
bundle.push("  'use strict';");
bundle.push('  var DOCS = window.DOCS = window.DOCS || {};');
bundle.push('  var data = ' + JSON.stringify(storedPermissions) + ';');
bundle.push('  DOCS.permissionData = data;');
for (const key of ['permissionCodes', 'permissionLabels', 'moduleOrder', 'roleOrder', 'roleInfo', 'roleGrants']) {
  bundle.push('  DOCS.' + key + ' = data.' + key + ';');
}
bundle.push('  DOCS.permissionModule = function (code) { return data.permissionModule[code] || "Other"; };');
bundle.push('  DOCS.roleHolds = function (code) { return (data.roleHolds[code] || []).slice(); };');
bundle.push('  DOCS.roleCount = function (role) { return typeof data.roleCount[role] === "number" ? data.roleCount[role] : 0; };');
for (const article of articles) {
  const stored = JSON.parse(fs.readFileSync(path.join(contentDir, article.slug + '.json'), 'utf8'));
  bundle.push('  DOCS.add(' + JSON.stringify({
    slug: stored.slug,
    title: stored.title,
    group: stored.group,
    order: stored.order,
    summary: stored.summary,
    evidence: stored.evidence,
    tags: stored.tags,
    body: DOCS.renderBlocks(stored.blocks)
  }) + ');');
}
bundle.push("  DOCS.source = 'bundled';");
bundle.push('})();');
fs.writeFileSync(path.join(jsDir, 'content-bundled.js'), bundle.join('\n') + '\n');

/* --------------------------------------------------------------- warnings */
const typeCount = {};
for (const blocks of Object.values(blocksBySlug)) {
  for (const block of blocks) typeCount[block.type] = (typeCount[block.type] || 0) + 1;
}
const report = [
  'Content extraction review',
  '=========================',
  'Generated from ' + authoredFiles.length + ' authored content-*.js files.',
  'Articles: ' + articles.length,
  'Blocks by type: ' + Object.keys(typeCount).sort().map((type) => type + '=' + typeCount[type]).join(', '),
  '',
  'Items below were mapped, simplified or need review. Every authored article and',
  'its text content is represented; entries here explain markup that is not',
  'carried over verbatim by the block schema.',
  ''
].concat(warnings.length ? warnings : ['(none)']);
fs.writeFileSync(path.join(rootDir, 'extraction-warnings.txt'), report.join('\n') + '\n');

console.log('Wrote ' + manifest.length + ' article JSON files, manifest.json, permissions.json,');
console.log('content-bundled.js and extraction-warnings.txt (' + warnings.length + ' review entries).');
