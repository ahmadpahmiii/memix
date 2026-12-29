// Draws every picture of the ready templates and writes them with their manifest into the app:
//   NODE_PATH=$(npm root -g) node content/ready-templates/build.mjs      (needs Playwright's Chromium)
import { createHash } from 'node:crypto'
import { mkdirSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { portraits } from './art.mjs'
import { scenes } from './scenes.mjs'
import { categories, photos, videos } from './templates.mjs'

const { chromium } = createRequire('/')('playwright')
const out = join(dirname(fileURLToPath(import.meta.url)), '../../platform/services/src/commonMain/composeResources/files/ready-templates')
const LANGUAGES = ['en', 'id', 'es', 'pt', 'hi']
const SHORT_SIDE = 1080
const art = { ...portraits, ...scenes }
// Drawn at the size of the canvas they fill, so a full-screen picture is as sharp as the export.
const sizeOf = ({ w, h }) => { const k = SHORT_SIDE / Math.min(w, h); return { width: Math.round(w * k), height: Math.round(h * k) } }

// The same key always gives the same id, so a rebuild keeps the ids in saved drafts and in the usage numbers.
const uuid = (key) => { const h = createHash('sha256').update(`memix:ready:${key}`).digest('hex'); return `${h.slice(0, 8)}-${h.slice(8, 12)}-5${h.slice(13, 16)}-8${h.slice(17, 20)}-${h.slice(20, 32)}` }
const checkText = (where, text) => { for (const l of LANGUAGES) if (!text[l]?.trim()) throw Error(`${where}: no ${l}`) }
const seen = new Set()
// People also look for the animal ("cat meme"): the pictures' names start with it.
const ANIMALS = { cat: 'cat kucing gato बिल्ली', dog: 'dog anjing perro cachorro कुत्ता', hen: 'chicken ayam gallina galinha मुर्गी', chick: 'chicken ayam pollito pintinho', duck: 'duck bebek pato बत्तख', frog: 'frog kodok rana sapo मेंढक', capy: 'capybara kapibara capibara capivara' }
const animalsIn = (x) => [...new Set([...(x.pictures ?? []), ...(x.clips ?? [])].map(({ file }) => ANIMALS[file.split('-')[0]]).filter(Boolean))]
const common = (x) => { if (seen.has(x.key)) throw Error(`Twice: ${x.key}`); seen.add(x.key); checkText(x.key, x.title); if (!categories.some((c) => c.id === x.category)) throw Error(x.key); return { id: uuid(x.key), title: x.title, category: x.category, find: [x.find, ...animalsIn(x)].join(' ') } }
const place = ([x, y, w, h], [cw, ch]) => { if (x < 0 || y < 0 || x + w > cw || y + h > ch) throw Error(`Outside the canvas: ${[x, y, w, h]}`); const r = (n) => Math.round(n * 1e4) / 1e4; return { x: r((x + w / 2) / cw), y: r((y + h / 2) / ch), width: r(w / cw), height: r(h / ch) } }
const words = (x, canvas) => x.words.map(({ id, box, sample, ...rest }) => { checkText(`${x.key}.${id}`, sample); return { id, box: place(box, canvas), sample, ...rest } })
const used = new Set()
const file = (name) => { if (!art[name]) throw Error(`No picture ${name}`); used.add(name); return `${name}.webp` }
const even = (n) => 2 * Math.round(n / 2)

for (const c of categories) checkText(c.id, c.name)
const manifest = {
  categories,
  photos: photos.map((x) => { const k = SHORT_SIDE / Math.min(...x.canvas); return { ...common(x), width: even(x.canvas[0] * k), height: even(x.canvas[1] * k), color: x.color ?? '#FFFFFF', pictures: x.pictures.map((q) => ({ file: file(q.file), box: place(q.box, x.canvas) })), words: words(x, x.canvas) } }),
  videos: videos.map((x) => ({ ...common(x), clips: x.clips.map((c) => ({ file: file(c.file), ms: c.ms })), words: words(x, [1080, 1920]), sounds: x.sounds.map(([id, atMs]) => ({ id, atMs })), effects: x.effects.map(([id, atMs]) => ({ id, atMs })) })),
  // The pictures offered when a picture is swapped: every portrait.
  cast: Object.keys(portraits).map(file),
  // Behind a chat story without a video (L-39).
  chat: file('chat'),
}

mkdirSync(out, { recursive: true })
for (const old of readdirSync(out)) rmSync(join(out, old))
const browser = await chromium.launch()
let total = 0
const sizes = {}
for (const name of used) {
  const { svg, w: vw, h: vh } = art[name]
  const { width: w, height: h } = sizeOf(art[name])
  const page = await browser.newPage({ viewport: { width: w, height: h } })
  await page.setContent(`<body style="margin:0"><svg id="a" xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${vw} ${vh}">${svg}</svg>`)
  const data = await page.evaluate(async ([w, h]) => {
    const img = new Image()
    img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(new XMLSerializer().serializeToString(document.getElementById('a')))
    await img.decode()
    const canvas = Object.assign(document.createElement('canvas'), { width: w, height: h })
    canvas.getContext('2d').drawImage(img, 0, 0, w, h)
    return canvas.toDataURL('image/webp', 0.9).split(',')[1]
  }, [w, h])
  const bytes = Buffer.from(data, 'base64')
  writeFileSync(join(out, `${name}.webp`), bytes)
  sizes[`${name}.webp`] = { width: w, height: h }
  total += bytes.length
  await page.close()
}
await browser.close()
writeFileSync(join(out, 'manifest.json'), JSON.stringify({ ...manifest, sizes }, null, 1) + '\n')
console.log(`${photos.length} photo and ${videos.length} video templates, ${used.size} pictures, ${Math.round(total / 1024)} KB`)
