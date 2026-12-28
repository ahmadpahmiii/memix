// Draws the moving stickers, fetches the animated emoji of the list, and writes both with a manifest into the app:
//   NODE_PATH=$(npm root -g) node content/moving-stickers/build.mjs      (needs Playwright's Chromium, python3 with Pillow, and internet)
import { execFileSync } from 'node:child_process'
import { mkdirSync, mkdtempSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { characters, confused, hands, marks, mouths } from './stickers.mjs'
import { credit, emoji, packs } from './packs.mjs'

const { chromium } = createRequire('/')('playwright')
const here = dirname(fileURLToPath(import.meta.url))
const out = join(here, '../../platform/services/src/commonMain/composeResources/files/moving-stickers')
const work = mkdtempSync(join(tmpdir(), 'moving-stickers-'))
const STEP_MS = 80 // one picture; drawn cartoons move in steps like this
const SIDE = 384 // the longer side: sharp up to about a third of a 1080 px video
const own = { ...characters, ...confused, ...hands, ...marks, ...mouths }
const LANGUAGES = ['en', 'id', 'es', 'pt', 'hi']

const jobs = []
const browser = await chromium.launch()
for (const [name, { w, h, ms, draw }] of Object.entries(own)) {
  const k = SIDE / Math.max(w, h)
  const size = { width: Math.round(w * k), height: Math.round(h * k) }
  const count = Math.max(1, Math.round(ms / STEP_MS))
  const folder = join(work, name)
  mkdirSync(folder)
  const page = await browser.newPage({ viewport: size })
  for (let i = 0; i < count; i++) {
    await page.setContent(`<body style="margin:0"><svg xmlns="http://www.w3.org/2000/svg" style="display:block" width="${size.width}" height="${size.height}" viewBox="0 0 ${w} ${h}">${draw(i / count)}</svg>`)
    await page.screenshot({ path: join(folder, `${String(i).padStart(3, '0')}.png`), omitBackground: true })
  }
  await page.close()
  jobs.push({ name, frames: folder, ms: STEP_MS })
}
await browser.close()
for (const [name, code] of Object.entries(emoji)) {
  const answer = await fetch(`https://fonts.gstatic.com/s/e/notoemoji/latest/${code}/512.webp`)
  if (!answer.ok) throw Error(`${name} (${code}): ${answer.status}`)
  const file = join(work, `${name}.webp`)
  writeFileSync(file, Buffer.from(await answer.arrayBuffer()))
  jobs.push({ name, animation: file, side: 256, ms: 90 })
}

mkdirSync(out, { recursive: true })
for (const old of readdirSync(out)) rmSync(join(out, old))
writeFileSync(join(work, 'jobs.json'), JSON.stringify(jobs))
const made = JSON.parse(execFileSync('python3', ['-I', join(here, 'encode.py'), join(work, 'jobs.json'), out], { encoding: 'utf8' }))
rmSync(work, { recursive: true })

const used = packs.flatMap((pack) => pack.stickers)
for (const name of used) if (!made[name]) throw Error(`No sticker ${name}`)
for (const name of Object.keys(made)) if (used.filter((other) => other === name).length !== 1) throw Error(`${name} is not in exactly one pack`)
for (const pack of packs) for (const l of LANGUAGES) if (!pack.title[l]) throw Error(`${pack.id}: no ${l}`)
const manifest = {
  packs: packs.map(({ id, title, stickers }) => ({
    id, title, credit: stickers.some((name) => emoji[name]) ? credit : undefined,
    stickers: stickers.map((name) => ({ id: name, ...made[name] })),
  })),
}
writeFileSync(join(out, 'manifest.json'), JSON.stringify(manifest) + '\n')
const bytes = readdirSync(out).reduce((sum, file) => sum + statSync(join(out, file)).size, 0)
console.log(`${used.length} stickers in ${packs.length} packs, ${Math.round(bytes / 1024)} KB`)
