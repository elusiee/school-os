/* School OS Handbook — global platform theme loader.
   Classic script; no build step. Reads GET /api/v1/public/config and maps the
   platform palette/font/product name onto the handbook's existing CSS tokens.
   Product logos, favicon and OG assets are intentionally left untouched. */
(function () {
  'use strict';

  var CONFIG_PATH = '/api/v1/public/config';
  var DEFAULTS = {
    productName: 'School OS',
    primaryColor: '#039C88',
    accentColor: '#f59e0b',
    secondaryColor: '#10b981',
    backgroundColor: '#F4FAF9',
    sidebarColor: '#ffffff',
    fontFamily: 'Bricolage Grotesque'
  };

  var FONT_STACKS = {
    'Bricolage Grotesque': '"Bricolage Grotesque Variable", "Bricolage Grotesque", "Segoe UI", system-ui, sans-serif',
    'Inter': '"Inter", "Segoe UI", system-ui, sans-serif',
    'System default': 'system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
    'Georgia': 'Georgia, "Times New Roman", serif',
    'Verdana': 'Verdana, Geneva, sans-serif',
    'Trebuchet MS': '"Trebuchet MS", "Segoe UI", sans-serif'
  };

  var WHITE = { r: 255, g: 255, b: 255 };
  var BLACK = { r: 0, g: 0, b: 0 };
  var LIGHT_INK = { r: 11, g: 31, b: 28 };
  var DARK_INK = { r: 232, g: 237, b: 245 };
  var DARK_BG = { r: 13, g: 17, b: 23 };
  var DARK_SURFACE = { r: 21, g: 27, b: 37 };

  var TOKEN_NAMES = [
    '--bg', '--bg-soft', '--surface', '--surface-2', '--surface-3',
    '--sidebar', '--brand', '--brand-2', '--brand-ink', '--brand-soft', '--brand-softer',
    '--accent', '--accent-soft', '--accent-ink', '--warn', '--warn-soft', '--ok', '--ok-soft',
    '--font', '--product-name', '--product-name-handbook'
  ];

  var state = { theme: copy(DEFAULTS), source: 'default' };

  function has(obj, key) {
    return Object.prototype.hasOwnProperty.call(obj, key);
  }

  function copy(obj) {
    var out = {};
    for (var key in obj) {
      if (has(obj, key)) out[key] = obj[key];
    }
    return out;
  }

  function clamp(value, min, max) {
    return Math.max(min, Math.min(max, value));
  }

  function parseColor(value) {
    if (typeof value !== 'string') return null;
    var raw = value.trim();
    var hex = /^#?([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(raw);
    if (hex) {
      var digits = hex[1];
      if (digits.length === 3) {
        digits = digits.charAt(0) + digits.charAt(0) +
          digits.charAt(1) + digits.charAt(1) +
          digits.charAt(2) + digits.charAt(2);
      }
      return {
        r: parseInt(digits.slice(0, 2), 16),
        g: parseInt(digits.slice(2, 4), 16),
        b: parseInt(digits.slice(4, 6), 16)
      };
    }
    var rgb = /^rgba?\(\s*(\d{1,3})\s*(?:,|\s)\s*(\d{1,3})\s*(?:,|\s)\s*(\d{1,3})/i.exec(raw);
    if (rgb) {
      return {
        r: clamp(parseInt(rgb[1], 10), 0, 255),
        g: clamp(parseInt(rgb[2], 10), 0, 255),
        b: clamp(parseInt(rgb[3], 10), 0, 255)
      };
    }
    return null;
  }

  function cssColor(color) {
    function part(value) {
      return ('0' + Math.round(clamp(value, 0, 255)).toString(16)).slice(-2);
    }
    return '#' + part(color.r) + part(color.g) + part(color.b);
  }

  function mix(a, b, amount) {
    var t = clamp(amount, 0, 1);
    return {
      r: a.r + (b.r - a.r) * t,
      g: a.g + (b.g - a.g) * t,
      b: a.b + (b.b - a.b) * t
    };
  }

  function luminance(color) {
    function channel(value) {
      var c = clamp(value, 0, 255) / 255;
      return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
    return 0.2126 * channel(color.r) + 0.7152 * channel(color.g) + 0.0722 * channel(color.b);
  }

  function contrast(a, b) {
    var first = luminance(a);
    var second = luminance(b);
    return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
  }

  function adjustForContrast(foreground, background, minimum, target) {
    if (contrast(foreground, background) >= minimum) return foreground;
    for (var step = 1; step <= 20; step++) {
      var candidate = mix(foreground, target, step / 20);
      if (contrast(candidate, background) >= minimum) return candidate;
    }
    return target;
  }

  function bringBackground(background, ink, minimum, target) {
    if (contrast(ink, background) >= minimum) return background;
    for (var step = 1; step <= 20; step++) {
      var candidate = mix(background, target, step / 20);
      if (contrast(ink, candidate) >= minimum) return candidate;
    }
    return target;
  }

  function bestInk(background) {
    var white = contrast(background, WHITE);
    var dark = contrast(background, LIGHT_INK);
    return (white >= 4.5 || white >= dark) ? WHITE : LIGHT_INK;
  }

  function softTone(foreground, surface, isDark) {
    var amount = isDark ? 0.22 : 0.13;
    var candidate = mix(foreground, surface, amount);
    while (amount > 0.03 && contrast(foreground, candidate) < 4.5) {
      amount -= 0.02;
      candidate = mix(foreground, surface, amount);
    }
    return candidate;
  }

  function fontStack(value) {
    if (typeof value === 'string') {
      var wanted = value.trim().toLowerCase();
      for (var key in FONT_STACKS) {
        if (has(FONT_STACKS, key) && key.toLowerCase() === wanted) return FONT_STACKS[key];
      }
    }
    return FONT_STACKS[DEFAULTS.fontFamily];
  }

  function text(value, fallback) {
    if (typeof value !== 'string') return fallback;
    var result = value.trim();
    return result || fallback;
  }

  function normalize(config) {
    var out = copy(DEFAULTS);
    if (!config || typeof config !== 'object') return out;
    var theme = (config.theme && typeof config.theme === 'object') ? config.theme : {};

    out.productName = text(theme.productName, text(config.productName, DEFAULTS.productName)).slice(0, 80);
    out.primaryColor = text(theme.primaryColor, DEFAULTS.primaryColor);
    out.accentColor = text(theme.accentColor, DEFAULTS.accentColor);
    out.secondaryColor = text(theme.secondaryColor, DEFAULTS.secondaryColor);
    out.backgroundColor = text(theme.backgroundColor, DEFAULTS.backgroundColor);
    out.sidebarColor = text(theme.sidebarColor, DEFAULTS.sidebarColor);
    out.fontFamily = text(theme.fontFamily, DEFAULTS.fontFamily);
    return out;
  }

  function quote(value) {
    return '"' + String(value).replace(/\\/g, '\\\\').replace(/"/g, '\\"') + '"';
  }

  function derive(theme, isDark) {
    var primary = parseColor(theme.primaryColor) || parseColor(DEFAULTS.primaryColor);
    var accentSource = parseColor(theme.accentColor) || parseColor(DEFAULTS.accentColor);
    var secondary = parseColor(theme.secondaryColor) || parseColor(DEFAULTS.secondaryColor);
    var backgroundSource = parseColor(theme.backgroundColor) || parseColor(DEFAULTS.backgroundColor);
    var sidebarSource = parseColor(theme.sidebarColor) || parseColor(DEFAULTS.sidebarColor);

    var background = isDark ? mix(backgroundSource, DARK_BG, 0.16) : backgroundSource;
    background = bringBackground(
      background,
      isDark ? DARK_INK : LIGHT_INK,
      7,
      isDark ? DARK_BG : WHITE
    );

    var surface = isDark
      ? bringBackground(mix(backgroundSource, DARK_SURFACE, 0.12), DARK_INK, 7, DARK_SURFACE)
      : bringBackground(mix(background, WHITE, 0.45), LIGHT_INK, 10, WHITE);

    var surface2 = isDark ? mix(surface, WHITE, 0.08) : mix(surface, background, 0.45);
    var surface3 = isDark ? mix(surface, WHITE, 0.14) : mix(surface, background, 0.7);

    var sidebar = isDark
      ? mix(sidebarSource, DARK_SURFACE, 0.18)
      : bringBackground(sidebarSource, LIGHT_INK, 7, WHITE);
    var bgSoft = mix(sidebar, background, 0.3);

    var brand = adjustForContrast(primary, surface, 4.5, isDark ? WHITE : BLACK);
    var brand2 = adjustForContrast(
      mix(brand, isDark ? WHITE : BLACK, 0.12),
      surface,
      4.5,
      isDark ? WHITE : BLACK
    );
    var brandSoft = softTone(brand, surface, isDark);
    var brandSofter = mix(brand, surface, isDark ? 0.08 : 0.035);

    var accent = adjustForContrast(accentSource, surface, 3, isDark ? WHITE : BLACK);
    var accentInk = adjustForContrast(accentSource, surface, 4.5, isDark ? WHITE : BLACK);
    var accentSoft = softTone(accentInk, surface, isDark);

    var ok = adjustForContrast(secondary, surface, 4.5, isDark ? WHITE : BLACK);
    var okSoft = softTone(ok, surface, isDark);

    return {
      bg: background,
      bgSoft: bgSoft,
      surface: surface,
      surface2: surface2,
      surface3: surface3,
      sidebar: sidebar,
      brand: brand,
      brand2: brand2,
      brandInk: bestInk(brand),
      brandSoft: brandSoft,
      brandSofter: brandSofter,
      accent: accent,
      accentInk: accentInk,
      accentSoft: accentSoft,
      ok: ok,
      okSoft: okSoft,
      font: fontStack(theme.fontFamily)
    };
  }

  function currentMode() {
    return document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
  }

  function expose() {
    var api = window.SCHOOL_OS_PLATFORM_THEME;
    if (api && api.productName !== state.theme.productName) {
      var previous = api.handbookName || (api.productName + ' Handbook');
      var next = state.theme.productName + ' Handbook';
      if (document.title.indexOf(previous) >= 0) {
        document.title = document.title.split(previous).join(next);
      }
    }
    api.productName = state.theme.productName;
    api.handbookName = state.theme.productName + ' Handbook';
    api.theme = copy(state.theme);
    api.source = state.source;
  }

  function applyProductName(name) {
    var update = function () {
      var nodes = document.querySelectorAll('[data-platform-name]');
      for (var i = 0; i < nodes.length; i++) {
        var kind = nodes[i].getAttribute('data-platform-name');
        var value = name;
        if (kind === 'handbook') value = name + ' Handbook';
        else if (kind === 'handbook-lower') value = name + ' handbook';
        else if (kind === 'eyebrow') value = name + ' · Empuci Inc.';
        nodes[i].textContent = value;
      }
    };
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', update);
    } else {
      update();
    }
  }

  function applyTokens() {
    if (state.source !== 'api') return;

    var values = derive(state.theme, currentMode() === 'dark');
    var root = document.documentElement;
    root.style.setProperty('--bg', cssColor(values.bg));
    root.style.setProperty('--bg-soft', cssColor(values.bgSoft));
    root.style.setProperty('--surface', cssColor(values.surface));
    root.style.setProperty('--surface-2', cssColor(values.surface2));
    root.style.setProperty('--surface-3', cssColor(values.surface3));
    root.style.setProperty('--sidebar', cssColor(values.sidebar));
    root.style.setProperty('--brand', cssColor(values.brand));
    root.style.setProperty('--brand-2', cssColor(values.brand2));
    root.style.setProperty('--brand-ink', cssColor(values.brandInk));
    root.style.setProperty('--brand-soft', cssColor(values.brandSoft));
    root.style.setProperty('--brand-softer', cssColor(values.brandSofter));
    root.style.setProperty('--accent', cssColor(values.accent));
    root.style.setProperty('--accent-soft', cssColor(values.accentSoft));
    root.style.setProperty('--accent-ink', cssColor(values.accentInk));
    root.style.setProperty('--warn', cssColor(values.accentInk));
    root.style.setProperty('--warn-soft', cssColor(values.accentSoft));
    root.style.setProperty('--ok', cssColor(values.ok));
    root.style.setProperty('--ok-soft', cssColor(values.okSoft));
    root.style.setProperty('--font', values.font);
    root.style.setProperty('--product-name', quote(state.theme.productName));
    root.style.setProperty('--product-name-handbook', quote(state.theme.productName + ' Handbook'));
    root.setAttribute('data-platform-theme', 'api');

    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', cssColor(values.brand));

    applyProductName(state.theme.productName);
    if (window.DOCS) window.DOCS.appName = state.theme.productName;
  }

  function useFallback() {
    state.theme = copy(DEFAULTS);
    state.source = 'default';
    expose();

    var root = document.documentElement;
    for (var i = 0; i < TOKEN_NAMES.length; i++) {
      root.style.removeProperty(TOKEN_NAMES[i]);
    }
    root.setAttribute('data-platform-theme', 'default');

    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', DEFAULTS.primaryColor);
    applyProductName(DEFAULTS.productName);
    if (window.DOCS) window.DOCS.appName = DEFAULTS.productName;
  }

  function endpoint() {
    var meta = document.querySelector('meta[name="school-os-api-base"]');
    var raw = window.SCHOOL_OS_API_BASE_URL;
    if (typeof raw !== 'string' || !raw.trim()) {
      raw = meta ? meta.getAttribute('content') : '';
    }
    raw = String(raw || '').trim().replace(/\/+$/, '');
    if (!raw) return CONFIG_PATH;
    if (/\/api\/v1\/public\/config$/.test(raw)) return raw;
    if (/\/api\/v1\/public$/.test(raw)) return raw + '/config';
    if (/\/api\/v1$/.test(raw)) return raw + '/public/config';
    return raw + CONFIG_PATH;
  }

  function canFetch(url) {
    if (!window.fetch) return false;
    try {
      var parsed = new URL(url, window.location.href);
      return parsed.protocol === 'http:' || parsed.protocol === 'https:';
    } catch (e) {
      return /^https?:\/\//i.test(url) || url.charAt(0) === '/';
    }
  }

  function load() {
    var url = endpoint();
    if (!canFetch(url)) {
      useFallback();
      return;
    }

    window.fetch(url, {
      credentials: 'same-origin',
      headers: { 'Accept': 'application/json' }
    }).then(function (response) {
      if (!response.ok) throw new Error('Config request failed: ' + response.status);
      return response.json();
    }).then(function (config) {
      state.theme = normalize(config);
      state.source = 'api';
      expose();
      applyTokens();
    }).catch(function () {
      useFallback();
    });
  }

  window.SCHOOL_OS_PLATFORM_THEME = {
    productName: DEFAULTS.productName,
    handbookName: DEFAULTS.productName + ' Handbook',
    theme: copy(DEFAULTS),
    source: 'default',
    sync: function () { applyTokens(); }
  };

  if (window.MutationObserver) {
    var lastMode = currentMode();
    new MutationObserver(function () {
      var next = currentMode();
      if (next !== lastMode) {
        lastMode = next;
        applyTokens();
      }
    }).observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
  }

  load();
}());
