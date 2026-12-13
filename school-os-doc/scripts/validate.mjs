/* Validation for the JSON content migration. Run: node scripts/validate.mjs */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const rootDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const jsDir = path.join(rootDir, 'assets', 'js');
const contentDir = path.join(rootDir, 'content');
const requireFromFrontend = createRequire(path.join(rootDir, '..', 'school-os-frontend', 'package.json'));
const { JSDOM } = requireFromFrontend('jsdom');

const failures = [];
const checks = [];
function check(condition, label) {
  checks.push(label);
  if (!condition) failures.push(label);
}
function read(relative) { return fs.readFileSync(path.join(rootDir, relative), 'utf8'); }

/* ---------------------------------------------- 1. syntax check every script */
const scriptFiles = [];
for (const dir of [jsDir, path.join(rootDir, 'scripts')]) {
  for (const name of fs.readdirSync(dir)) {
    if (/\.(js|mjs)$/.test(name)) scriptFiles.push(path.join(dir, name));
  }
}
let syntaxOk = true;
for (const file of scriptFiles) {
  const result = spawnSync(process.execPath, ['--check', file], { encoding: 'utf8' });
  if (result.status !== 0) {
    syntaxOk = false;
    failures.push('node --check failed for ' + path.relative(rootDir, file) + ': ' + result.stderr.trim());
  }
}
check(syntaxOk, 'node --check passes for ' + scriptFiles.length + ' JS files');

/* ------------------------------------------ 2. authored articles (old bodies) */
const authoredSandbox = {
  window: { DOCS: null, location: { href: 'http://localhost/' }, addEventListener() {} },
  document: new JSDOM('<!doctype html><html><body></body></html>').window.document,
  console,
  URL,
  Promise
};
authoredSandbox.window.window = authoredSandbox.window;
authoredSandbox.globalThis = authoredSandbox;
vm.createContext(authoredSandbox);
function runIn(sandbox, filename) {
  vm.runInContext(fs.readFileSync(path.join(jsDir, filename), 'utf8'), sandbox, { filename });
}
runIn(authoredSandbox, 'docs-core.js');
authoredSandbox.DOCS = authoredSandbox.window.DOCS;
for (const name of fs.readdirSync(jsDir).filter((name) => /^content-.*\.js$/.test(name) && name !== 'content-bundled.js').sort()) {
  runIn(authoredSandbox, name);
}
const oldArticles = authoredSandbox.window.DOCS.articles;
check(oldArticles.length === 75, 'authored source has 75 articles');

/* ----------------------------------- 3. VM load: core + bundle + renderer + loader */
const dom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'http://localhost/school-os-doc/' });
const document = dom.window.document;
Object.defineProperty(document, 'readyState', { value: 'complete', configurable: true });
let reloadCalls = 0;
const fetchCalls = [];
const sandbox = {
  window: {
    DOCS: null,
    location: dom.window.location,
    setTimeout,
    clearTimeout,
    addEventListener() {},
    DOCS_UI: { reload() { reloadCalls++; } },
    fetch(url) {
      fetchCalls.push(url);
      const pathname = new URL(url, 'http://localhost/school-os-doc/').pathname;
      const name = path.basename(pathname);
      let file = null;
      if (name === 'permissions.json') file = path.join(contentDir, 'data', 'permissions.json');
      else if (name === 'manifest.json') file = path.join(contentDir, 'manifest.json');
      else if (/^[a-z0-9-]+\.json$/.test(name)) file = path.join(contentDir, name);
      if (!file || !fs.existsSync(file)) return Promise.resolve({ ok: false, status: 404 });
      return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(JSON.parse(fs.readFileSync(file, 'utf8'))) });
    }
  },
  document,
  console,
  URL,
  Promise,
  setTimeout,
  clearTimeout
};
sandbox.window.window = sandbox.window;
sandbox.globalThis = sandbox;
vm.createContext(sandbox);
runIn(sandbox, 'docs-core.js');
runIn(sandbox, 'content-bundled.js');
check(sandbox.window.DOCS.articles.length === 75, 'bundled fallback registers 75 articles from file://-safe script');
for (const article of sandbox.window.DOCS.articles) {
  if (!article.body || article.body.indexOf('<') < 0) failures.push('empty bundled body: ' + article.slug);
}
runIn(sandbox, 'content-renderer.js');
runIn(sandbox, 'docs-loader.js');

const deadline = Date.now() + 3000;
while (sandbox.window.DOCS.source !== 'json' && Date.now() < deadline) {
  await new Promise((resolve) => setTimeout(resolve, 10));
}
const DOCS = sandbox.window.DOCS;
check(DOCS.source === 'json', 'loader completed over mocked HTTP');
check(reloadCalls >= 1, 'loader called window.DOCS_UI.reload()');
check(fetchCalls.some((url) => url.includes('permissions.json')), 'loader fetched permissions.json');
check(fetchCalls.some((url) => url.includes('manifest.json')), 'loader fetched manifest.json');
const articleFetches = fetchCalls.filter((url) => /content\/[a-z0-9-]+\.json$/.test(url) && !url.endsWith('/manifest.json'));
check(articleFetches.length === 75, 'loader fetched 75 article JSON files (saw ' + articleFetches.length + ')');

/* ------------------------------------------------------- 4. registry checks */
const slugs = DOCS.articles.map((a) => a.slug);
check(slugs.length === 75, 'loader registered 68 articles');
check(new Set(slugs).size === slugs.length, 'no duplicate slugs');
const manifest = JSON.parse(fs.readFileSync(path.join(contentDir, 'manifest.json'), 'utf8'));
check(manifest.length === 75 && manifest.every((m) => slugs.includes(m.slug)), 'manifest lists every article');
check(manifest.every((m) => m.blocks === undefined), 'manifest contains metadata only');
for (const article of DOCS.articles) {
  if (!article.body) failures.push('empty rendered body: ' + article.slug);
}

/* --------------------------------------------------- 5. injected permissions */
check(!!DOCS.permissionData, 'DOCS.permissionData assigned');
check(Array.isArray(DOCS.permissionCodes) && DOCS.permissionCodes.length === 198, '198 permission codes assigned');
check(Object.keys(DOCS.permissionLabels).length >= 198, 'permission labels assigned');
check(typeof DOCS.permissionModule === 'function' && DOCS.permissionModule('STUDENT_DELETE') === 'Students', 'permissionModule helper rebuilt');
check(typeof DOCS.roleHolds === 'function' && DOCS.roleHolds('STUDENT_DELETE').includes('SCHOOL_OWNER'), 'roleHolds helper rebuilt');
check(typeof DOCS.roleCount === 'function' && DOCS.roleCount('SCHOOL_OWNER') === 199, 'roleCount helper rebuilt (owner = 199)');
check(DOCS.roleOrder.length === 12 && Object.keys(DOCS.roleGrants).length === 12, 'role order and grants assigned');

/* ------------------------------------------------------- 6. renderer safety */
const inlineSample = DOCS.renderInline('<img src=x onerror=alert(1)> **bold** *em* `code` [go](#/welcome)');
check(inlineSample.includes('&lt;img') && !inlineSample.includes('<img'), 'renderer escapes raw HTML before markup');
check(inlineSample.includes('<strong>bold</strong>') && inlineSample.includes('<em>em</em>')
  && inlineSample.includes('<code>code</code>') && inlineSample.includes('<a href="#/welcome">go</a>'),
'all four inline markup forms render');
check(!DOCS.renderInline('[x](javascript:alert(1))').includes('href='), 'unsafe link target is not rendered');
check(!DOCS.renderInline('<script>alert(1)</script>').includes('<script'), 'script text cannot become markup');

/* ------------------------------------------------ 7. every block type renders */
const allTypes = new Set();
const collectTypes = (value) => {
  if (Array.isArray(value)) value.forEach(collectTypes);
  else if (value && typeof value === 'object') {
    if (typeof value.type === 'string') allTypes.add(value.type);
    Object.values(value).forEach(collectTypes);
  }
};
for (const name of manifest) collectTypes(JSON.parse(fs.readFileSync(path.join(contentDir, name.slug + '.json'), 'utf8')));
const samples = {
  heading: { type: 'heading', level: 3, id: 'x', text: 'Title' },
  paragraph: { type: 'paragraph', text: 'Text', class: 'small muted' },
  lead: { type: 'lead', text: 'Lead' },
  list: { type: 'list', items: ['One', 'Two'] },
  steps: { type: 'steps', items: ['**Do** this'] },
  table: { type: 'table', headers: ['A'], rows: [['B']] },
  callout: { type: 'callout', tone: 'note', title: 'T', paragraphs: ['P'] },
  figure: { type: 'figure', src: 'assets/images/x.png', alt: 'A', caption: 'C' },
  faq: { type: 'faq', items: [{ summary: 'S', body: 'B' }] },
  code: { type: 'code', text: '<x>' },
  cardGrid: { type: 'cardGrid', cards: [{ kicker: 'K', title: 'T', body: 'B', href: '#/welcome' }] },
  twoCol: { type: 'twoCol', cards: [{ title: 'T', body: 'B' }] },
  hero: { type: 'hero', title: 'T', text: 'X', actions: [{ label: 'Go', href: '#/welcome', primary: true }] },
  checklist: { type: 'checklist', id: 'setup', steps: [{ id: 'x', title: 'T', meta: 'M' }] },
  permissionTable: { type: 'permissionTable' }
};
check([...allTypes].every((type) => !!samples[type]), 'every stored block type has a renderer case: ' + [...allTypes].sort().join(','));
for (const type of allTypes) {
  const html = DOCS.renderBlocks([samples[type]]);
  if (!html || html.includes('undefined') || html.includes('[object Object]')) failures.push('renderer produced bad HTML for ' + type);
}

/* --------------------------------------------------------- 8. checklist data */
const setupJson = JSON.parse(fs.readFileSync(path.join(contentDir, 'setup.json'), 'utf8'));
const checklist = setupJson.blocks.find((b) => b.type === 'checklist');
check(!!checklist && checklist.steps.length === 21, 'setup checklist has 21 items');
const setupHtml = DOCS.find('setup').body;
check((setupHtml.match(/data-step=/g) || []).length === 21, 'rendered checklist has 21 checkboxes');
check(!!checklist.steps.find((s) => s.id === 'reportCards' && s.optional), 'checklist optional flags preserved');

/* -------------------------------------------------- 9. no broken internal links */
const slugSet = new Set(slugs);
const brokenLinks = [];
const idsBySlug = new Map(slugs.map((slug) => {
  const ids = new Set();
  for (const match of DOCS.find(slug).body.matchAll(/\sid="([^"]+)"/g)) ids.add(match[1]);
  return [slug, ids];
}));
const gatherStrings = (value) => {
  if (typeof value === 'string') return [value];
  if (Array.isArray(value)) return value.flatMap(gatherStrings);
  if (value && typeof value === 'object') return Object.values(value).flatMap(gatherStrings);
  return [];
};
for (const entry of manifest) {
  const json = JSON.parse(fs.readFileSync(path.join(contentDir, entry.slug + '.json'), 'utf8'));
  for (const text of gatherStrings(json)) {
    for (const match of text.matchAll(/#\/([a-z0-9-]+)(?:#([a-z0-9-]+))?/g)) {
      const target = match[1];
      if (!slugSet.has(target)) brokenLinks.push(entry.slug + ' -> #/' + target);
      else if (match[2] && !idsBySlug.get(target).has(match[2])) brokenLinks.push(entry.slug + ' -> #/' + target + '#' + match[2]);
    }
  }
}
check(brokenLinks.length === 0, 'no broken internal links or anchors' + (brokenLinks.length ? ': ' + brokenLinks.slice(0, 5).join(', ') : ''));

/* ---------------------------------------- 10. old vs new normalized text diff */
function normalize(html) {
  return DOCS.textOf(html).replace(/\s+/g, ' ').trim();
}
const mismatches = [];
for (const oldArticle of oldArticles) {
  const newArticle = DOCS.find(oldArticle.slug);
  if (!newArticle) { mismatches.push(oldArticle.slug + ': missing article'); continue; }
  const before = normalize(oldArticle.body);
  const after = normalize(newArticle.body);
  if (before !== after) {
    let at = 0;
    while (at < before.length && at < after.length && before[at] === after[at]) at++;
    mismatches.push(oldArticle.slug + ': "' + before.slice(Math.max(0, at - 40), at + 80)
      + '" != "' + after.slice(Math.max(0, at - 40), at + 80) + '"');
  }
}
check(mismatches.length === 0, 'normalized text matches all 75 authored bodies'
  + (mismatches.length ? ' (' + mismatches.length + ' mismatches)' : ''));

/* ----------------------------------------------------------- 11. file:// load */
const fileDom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'file:///C:/handbook/index.html' });
Object.defineProperty(fileDom.window.document, 'readyState', { value: 'complete', configurable: true });
const fileSandbox = {
  window: {
    DOCS: null,
    location: fileDom.window.location,
    setTimeout,
    addEventListener() {},
    DOCS_UI: { reload() { failures.push('reload called on file://'); } },
    fetch() { failures.push('fetch called on file://'); }
  },
  document: fileDom.window.document,
  console,
  URL,
  Promise,
  setTimeout
};
fileSandbox.window.window = fileSandbox.window;
fileSandbox.globalThis = fileSandbox;
vm.createContext(fileSandbox);
runIn(fileSandbox, 'docs-core.js');
runIn(fileSandbox, 'content-bundled.js');
runIn(fileSandbox, 'content-renderer.js');
runIn(fileSandbox, 'docs-loader.js');
await new Promise((resolve) => setTimeout(resolve, 50));
check(fileSandbox.window.DOCS.articles.length === 75, 'file:// fallback keeps 75 articles');
check(fileSandbox.window.DOCS.source === 'bundled', 'file:// uses bundled source without fetch');

/* ------------------------------------------------------------------ report */
console.log('Validation: ' + checks.length + ' checks, ' + failures.length + ' failures');
for (const label of checks) console.log((failures.includes(label) ? 'FAIL ' : 'PASS ') + label);
for (const mismatch of mismatches.slice(0, 12)) console.log('TEXT  ' + mismatch);
for (const failure of failures) console.log('ERROR ' + failure);
process.exitCode = failures.length ? 1 : 0;

