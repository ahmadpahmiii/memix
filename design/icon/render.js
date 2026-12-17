// Renders the Memix icon concepts, mask previews, safe-zone check, monochrome preview and the iOS 1024 PNG.
//   node design/icon/render.js
// Needs `playwright` (headless Chromium). Writes into design/icon/renders/ and design/icon/ios/memix-icon-ios-1024.png.
// Run `node design/store/render.js` as well for the Play 512 icon.
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { pathToFileURL } = require('url');
const { chromium } = require('playwright');

const dir = __dirname;
const out = path.join(dir, 'renders');
fs.mkdirSync(out, { recursive: true });

const read = (f) => fs.readFileSync(path.join(dir, f), 'utf8');
const uri = (svg) => 'data:image/svg+xml;base64,' + Buffer.from(svg).toString('base64');

const concepts = [
  ['A sound pill (chosen)', 'concept-a-sound-pill.svg'],
  ['B blue M', 'concept-b-blue-m.svg'],
  ['C lanes', 'concept-c-lanes.svg'],
];

// Android shows the central 72 of the 108 units through the mask. Shapes as CSS clip-paths over that 72-unit window.
function superellipse(n = 5) {
  const pts = [];
  for (let i = 0; i < 72; i++) {
    const t = (i / 72) * 2 * Math.PI;
    const c = Math.cos(t), s = Math.sin(t);
    const x = Math.sign(c) * Math.pow(Math.abs(c), 2 / n);
    const y = Math.sign(s) * Math.pow(Math.abs(s), 2 / n);
    pts.push(`${(50 + 50 * x).toFixed(2)}% ${(50 + 50 * y).toFixed(2)}%`);
  }
  return `polygon(${pts.join(',')})`;
}
const shapes = [
  ['circle', 'circle(50% at 50% 50%)'],
  ['squircle', superellipse()],
  ['rounded square', 'inset(0 round 22%)'],
];

// A layered icon (background + foreground image) shown through a mask at `size` dp.
function tile(src, size, clip, bg) {
  const s = size / 72;
  return `<div style="width:${size}px;height:${size}px;clip-path:${clip};position:relative;overflow:hidden;background:${bg || 'transparent'}">
    <img src="${src}" style="position:absolute;width:${108 * s}px;height:${108 * s}px;left:${-18 * s}px;top:${-18 * s}px"></div>`;
}

const page = (body, bg = '#222') => `<html><body style="margin:0;background:${bg};font:12px sans-serif;color:#ccc">${body}</body></html>`;

async function shot(browser, html, file, width, height, scale = 2) {
  const p = await browser.newPage({ viewport: { width, height }, deviceScaleFactor: scale });
  await p.setContent(html);
  await p.waitForTimeout(150);
  await p.screenshot({ path: file });
  await p.close();
  console.log('wrote', path.relative(process.cwd(), file));
}

function stripAlpha(file) {
  const attempts = [
    () => { const sharp = require('sharp'); return sharp(file).flatten({ background: '#111111' }).removeAlpha().toBuffer().then((b) => fs.writeFileSync(file, b)); },
    () => execFileSync('magick', [file, '-background', '#111111', '-alpha', 'remove', '-alpha', 'off', file]),
    () => execFileSync('python3', ['-I', '-c', 'import sys;from PIL import Image;i=Image.open(sys.argv[1]).convert("RGB");i.save(sys.argv[1])', file]),
  ];
  for (const a of attempts) { try { return Promise.resolve(a()); } catch (e) { /* try next */ } }
  console.warn('Could not strip alpha from', file, '- run: magick', file, '-alpha off', file);
  return Promise.resolve();
}

(async () => {
  const browser = await chromium.launch();

  // 1. Concepts side by side, flat 108 canvas at 216 px, then at 48 dp-equivalent (72-unit window).
  const row = (size) => concepts.map(([n, f]) => `<div style="margin:16px;text-align:center"><img src="${uri(read(f))}" width="${size}" height="${size}"><div>${n}</div></div>`).join('');
  await shot(browser, page(`<div style="display:flex">${row(240)}</div>`), path.join(out, 'concepts.png'), 3 * 272, 300);

  // 2. Mask previews per concept: 3 shapes x (48 dp, 192 dp) x (light, dark launcher).
  for (const [name, f] of concepts) {
    const src = uri(read(f));
    const block = (bg) => `<div style="background:${bg};padding:20px;display:flex;gap:28px;align-items:flex-end">${shapes
      .map(([sn, clip]) => `<div style="text-align:center">${tile(src, 192, clip)}<div style="height:12px"></div>${tile(src, 48, clip)}<div>${sn}</div></div>`)
      .join('')}</div>`;
    const slug = f.replace('.svg', '');
    await shot(browser, page(`<div style="display:flex">${block('#F4F4F4')}${block('#0B0B0B')}</div>`), path.join(out, `masks-${slug}.png`), 2 * (3 * 220 + 40) + 40, 330, 3);
  }

  // 3. Safe zone: master with the 72-unit window (square), the 66-unit safe circle and the artwork's bounding box.
  const master = read('memix-icon.svg');
  const overlay = master.replace('</svg>', `<rect x="18" y="18" width="72" height="72" fill="none" stroke="#E5484D" stroke-width="0.4" stroke-dasharray="1.5 1"/><circle cx="54" cy="54" r="33" fill="none" stroke="#FFFFFF" stroke-width="0.4" stroke-dasharray="1.5 1"/></svg>`);
  await shot(browser, page(`<img src="${uri(overlay)}" width="640" height="640">`), path.join(out, 'safe-zone.png'), 640, 640, 1);

  // 4. Monochrome: themed-icon tints on a light and a dark tile, 48 and 192 dp.
  const mono = read('memix-icon-monochrome.svg');
  const themed = (bgTile, ink) => uri(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><rect width="108" height="108" fill="${bgTile}"/>${mono.replace(/<\?xml[^>]*>|<!--[\s\S]*?-->|<svg[^>]*>|<\/svg>/g, '').replace(/#000000/g, ink)}</svg>`);
  const monoBlock = (wall, t, ink) => `<div style="background:${wall};padding:20px;display:flex;gap:28px;align-items:flex-end">${shapes
    .map(([sn, clip]) => `<div style="text-align:center">${tile(themed(t, ink), 192, clip)}<div style="height:12px"></div>${tile(themed(t, ink), 48, clip)}<div>${sn}</div></div>`)
    .join('')}</div>`;
  await shot(browser, page(`<div style="display:flex">${monoBlock('#F4F4F4', '#D3E3FD', '#041E49')}${monoBlock('#0B0B0B', '#2F3F5C', '#D3E3FD')}</div>`), path.join(out, 'monochrome.png'), 2 * (3 * 220 + 40) + 40, 330, 3);

  // 5. iOS 1024 PNG (opaque, no rounded corners).
  const ios = path.join(dir, 'ios', 'memix-icon-ios-1024.png');
  const p = await browser.newPage({ viewport: { width: 1024, height: 1024 }, deviceScaleFactor: 1 });
  await p.goto(pathToFileURL(path.join(dir, 'ios', 'memix-icon-ios.svg')).href);
  await p.screenshot({ path: ios, clip: { x: 0, y: 0, width: 1024, height: 1024 } });
  await p.close();
  await stripAlpha(ios);
  console.log('wrote', path.relative(process.cwd(), ios));

  await browser.close();
})();
