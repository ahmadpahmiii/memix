// Renders the Play store art from the SVG sources in this folder.
//   node design/store/render.js
// Needs `playwright` (headless Chromium). Writes, next to the sources:
//   feature-graphic-1024x500.png and .jpg   (the JPG is guaranteed to have no alpha channel)
//   app-icon-512.png                        (Play allows alpha on the icon; this one is fully opaque)
const path = require('path');
const { pathToFileURL } = require('url');
const { chromium } = require('playwright');

const dir = __dirname;

async function shoot(browser, svg, width, height, outputs) {
  const page = await browser.newPage({ viewport: { width, height }, deviceScaleFactor: 1 });
  await page.goto(pathToFileURL(path.join(dir, svg)).href);
  await page.evaluate(() => document.fonts.ready);
  await page.waitForTimeout(300);
  for (const [file, type] of outputs) {
    const options = { path: path.join(dir, file), type, clip: { x: 0, y: 0, width, height } };
    if (type === 'jpeg') options.quality = 100;
    await page.screenshot(options);
    console.log('wrote', file);
  }
  await page.close();
}

(async () => {
  const browser = await chromium.launch();
  await shoot(browser, 'feature-graphic.svg', 1024, 500, [
    ['feature-graphic-1024x500.png', 'png'],
    ['feature-graphic-1024x500.jpg', 'jpeg'],
  ]);
  await shoot(browser, 'app-icon-512.svg', 512, 512, [['app-icon-512.png', 'png']]);
  await browser.close();
})();
