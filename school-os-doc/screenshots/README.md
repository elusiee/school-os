# Screenshot capture protocol — School OS documentation

This folder holds nothing yet. The documentation site renders `.shot-slot` blocks
inline when a module article wants a genuine application image. Because no
browser or running application instance could be used during the build, every
module article ships with a placeholder slot instead.

## Why no images are embedded

- The build environment could not launch a browser, a dev server or a real
  account, so genuine screenshots could not be captured.
- No placeholder or generated image was fabricated and substituted for real UI.

## How to add a genuine screenshot

1. Open the application at a school address you control.
2. Sign in as the role needed for the screen.
3. Take one screenshot per named scenario, at desktop width and one mobile width.
4. Place the file here as `assets/screenshots/<screen>-<scenario>.png` and
   reference it from the module article, replacing the `.shot-slot` block with a
   `<figure class="diagram">` style `<img>` wrapped in `<figure>` and
   `<figcaption><strong>…</strong> caption</figcaption>`.
5. Update the `screenshots` article in `assets/js/content-ops.js` so the
   coverage list points at the new asset.
6. Never capture production data. Use fictional people, subjects, amounts and
   references.

## Placeholder slot contract

Module articles use:

```html
<div class="shot-slot">
  <div class="shot-slot-inner">
    <span class="shot-slot-icon" aria-hidden="true">…</span>
    <div>
      <p class="shot-title">Screenshot pending: …</p>
      <p>…</p>
    </div>
  </div>
</div>
```

When a real capture exists, replace it with:

```html
<figure>
  <img src="assets/screenshots/….png" alt="…">
  <figcaption><strong>…</strong> …</figcaption>
</figure>
```

## Coverage checklist

The `screenshots` article lists every screen that needs an image, the scenario
name and the capture standard. Keep that list in sync with module articles when
screenshots land.
