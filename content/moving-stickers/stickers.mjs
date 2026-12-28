// The moving stickers drawn for Memix (L-29): our own cast, hands and marks. Every shape is drawn here; nothing is traced or copied.
// draw(t) gives the picture at t, 0 to 1 through the loop; the loop ends where it began.
import { p, flat, el, dot, at, arm, hand, cat, duck, capy, frog, hen, chick, dog, CAT, DUCK, CAPY, FROG, DOG } from '../ready-templates/art.mjs'

const TAU = 2 * Math.PI
const wave = (t, times = 1, from = 0) => Math.sin(TAU * (t * times + from))
const hop = (t, times = 1) => Math.abs(Math.sin(Math.PI * t * times))
const TEAR = '#8ED3F5', RED = '#E2453C', SKIN = '#FFC83D'
const drop = 'M0 -26 q20 26 0 40 q-20 -14 0 -40z'
const move = (x, y, body, turn = 0, sx = 1, sy = sx) => `<g transform="translate(${x} ${y}) rotate(${turn}) scale(${sx} ${sy})">${body}</g>`

// A character from its waist up on nothing: 440 x 440, its face at (220, 180).
const bust = (ms, body, x = 220) => ({ w: 440, h: 440, ms, draw: (t) => { const { svg, dx = 0, dy = 0, turn = 0, s = 1.05 } = body(t); return move(x + dx, 186 + dy, svg, turn, s) } })
// Light drops that run down the streams of a crying eye.
const running = (t, d, y, length = 96) => [-d, d].map((x, i) => [0, 0.5].map((k) => { const f = (t * 2 + k + i * 0.25) % 1; return dot(x - 2, y + 8 + f * length, 6, 12, '#D8F1FD') }).join('')).join('')
const flying = (t, places) => places.map(([x, y, turn, dx, dy], i) => { const f = (t * 2 + i / places.length) % 1; return `<g opacity="${f < 0.15 ? f / 0.15 : 1 - f}">${move(x + dx * f, y + dy * f, p(drop, TEAR), turn, 1.7)}</g>` }).join('')

const question = p('M-34 -40 q0 -44 38 -44 q42 0 42 40 q0 26 -26 40 q-14 8 -14 26 h-26 q0 -34 24 -48 q16 -10 14 -20 q-2 -12 -16 -12 q-14 0 -14 18z M-22 44 h30 v28 h-30z', '#fff')
const starShape = (fill) => p('M0 -34 L10 -12 L34 -9 L16 8 L21 32 L0 20 L-21 32 L-16 8 L-34 -9 L-10 -12z', fill)

export const characters = {
  'cat-cry': bust(1200, (t) => ({ svg: cat({ eye: 'cry', mouth: 'sad' }) + running(t, 44, 0), dy: 4 * hop(t, 4) })),
  'cat-laugh': bust(800, (t) => ({ svg: cat({ eye: 'happy', mouth: t % 0.5 < 0.25 ? 'yell' : 'grin', cheek: true }), dy: 14 * hop(t, 4) - 7, turn: 4 * wave(t) })),
  'cat-shock': bust(900, (t) => ({ svg: cat({ eye: 'wide', mouth: 'o', arms: arm('M-104 250 Q-168 190 -112 74', CAT) + arm('M104 250 Q168 190 112 74', CAT) + hand(-108, 62, CAT, 20) + hand(108, 62, CAT, -20) }), dx: 5 * wave(t, 6), s: 1.05 + 0.05 * hop(t, 2) })),
  'cat-no': bust(1200, (t) => ({ svg: cat({ eye: 'closed', mouth: 'sad', arms: arm(`M90 230 Q160 220 ${160 + 26 * wave(t, 2)} 120`, CAT) + hand(162 + 30 * wave(t, 2), 80, CAT, 8 + 14 * wave(t, 2)) }), dx: -14, turn: 5 * wave(t, 2, 0.5) })),
  'cat-yes': bust(1000, (t) => ({ svg: cat({ eye: 'happy', mouth: 'grin', cheek: true, arms: arm('M96 230 Q160 230 158 140', CAT) + hand(162, 96 - 16 * hop(t, 2), CAT, 0, 'up') }), dx: -12, dy: 8 * hop(t, 2) })),
  'cat-confused': { w: 440, h: 500, ms: 1600, draw: (t) => move(220, 250, cat({ eye: t < 0.5 ? 'side' : 'open', mouth: 'line' }), 7 * wave(t), 1.05) + move(220 + 26 * wave(t), 60 - 10 * hop(t, 2), question, 10 * wave(t, 1, 0.2), 0.95) },
  'cat-stare': bust(2400, (t) => ({ svg: cat({ eye: t > 0.46 && t < 0.52 ? 'closed' : 'flat', mouth: 'line', coat: '#8B98A8', dark: '#66727F', bib: '#DDE3E8' }), dy: 3 * wave(t) })),
  'dog-laugh': bust(700, (t) => ({ svg: dog({ eye: 'happy', mouth: t % 0.5 < 0.25 ? 'yell' : 'grin' }), dy: 16 * hop(t, 4) - 6, turn: 3 * wave(t) })),
  'dog-yell': bust(600, (t) => ({ svg: dog({ mouth: t % 0.5 < 0.3 ? 'yell' : 'o', arms: arm('M96 236 Q160 220 160 140', DOG) + hand(170, 96 + 8 * wave(t, 2), DOG, 50, 'point') }), dx: -18 + 3 * wave(t, 4), s: 1.05 + 0.03 * hop(t, 2) })),
  'dog-cry': bust(1200, (t) => ({ svg: dog({ eye: 'cry', mouth: 'yell' }) + running(t, 44, -10), dx: 3 * wave(t, 6) })),
  'frog-wave': bust(1000, (t) => ({ svg: frog({ eye: 'open', arms: arm('M-104 240 Q-170 190 -164 90', FROG) + arm('M104 240 Q170 190 164 90', FROG) + hand(-164 + 14 * wave(t, 2), 60, FROG, -10 + 18 * wave(t, 2)) + hand(164 + 14 * wave(t, 2), 60, FROG, 10 + 18 * wave(t, 2)) }), turn: 4 * wave(t) })),
  'frog-clap': bust(600, (t) => { const open = 46 * hop(t, 2) + 18; return { svg: frog({ eye: 'open', arms: arm(`M-104 260 Q-150 220 ${-open - 12} 190`, FROG) + arm(`M104 260 Q150 220 ${open + 12} 190`, FROG) + hand(-open, 160, FROG, 14) + hand(open, 160, FROG, -14) }), dy: 6 * hop(t, 2) } }),
  'duck-panic': bust(700, (t) => ({ svg: duck({ eye: 'wide', beak: 'open', arms: arm(`M-88 236 Q-160 200 -150 ${110 + 30 * wave(t, 2)}`, DUCK) + arm(`M88 236 Q160 200 150 ${110 - 30 * wave(t, 2)}`, DUCK) }) + flying(t, [[-110, -80, 30, -60, -40], [110, -80, -30, 60, -40], [-120, 0, 50, -60, -10], [120, 0, -50, 60, -10]]), dx: 8 * wave(t, 2), turn: 5 * wave(t, 2, 0.25) })),
  'capy-chill': bust(2400, (t) => ({ svg: capy({ eye: 'closed', mouth: 'smile' }) + el(0, -138, 34, 30, '#F28A2E') + p('M0 -164 q6 -18 24 -16', '#4E8A43'), dy: 16 + 6 * wave(t), turn: 2 * wave(t, 1, 0.25) })),
  'hen-mock': bust(900, (t) => ({ svg: hen({ eye: 'side', open: t % 0.5 < 0.25, arms: p('M-104 200 q-76 -10 -70 -90 q40 60 86 40z M104 200 q76 -10 70 -90 q-40 60 -86 40z', '#fff') }), turn: 12 * wave(t), dy: 6 * hop(t, 2) })),
  'hen-strong': bust(1200, (t) => ({ svg: hen({ eye: 'angry', big: true, arms: arm(`M-150 250 Q-214 180 ${-160 + 8 * hop(t, 2)} ${100 - 14 * hop(t, 2)}`, '#fff', 52) + arm(`M150 250 Q214 180 ${160 - 8 * hop(t, 2)} ${100 - 14 * hop(t, 2)}`, '#fff', 52) }), s: 0.95 + 0.03 * hop(t, 2) })),
  'chick-cry': { w: 300, h: 300, ms: 900, draw: (t) => move(150 + 3 * wave(t, 6), 126 + 3 * hop(t, 4), chick() + running(t, 34, -8, 80)) },
}

// The hand drawn from the wrist up around its palm; here larger, in the yellow of the other hand stickers.
const big = (kind, turn = 0) => move(0, 0, hand(0, 0, SKIN, 0, kind), turn, 2.4)
export const hands = {
  // Pets whatever is under it: put it on a head.
  'hand-pet': { w: 340, h: 260, ms: 480, draw: (t) => { const press = hop(t, 1); return move(170, 90 + 62 * press, move(0, 0, p('M150 -46 q-60 -34 -116 -22 q-70 4 -120 40 q-44 22 -46 48 q2 20 26 10 l40 -18 q-26 24 -20 40 q10 16 32 0 l34 -26 q-14 28 -4 40 q14 12 30 -8 l28 -34 q-4 26 10 34 q18 4 24 -22 q26 -14 82 -10z', SKIN) + p('M150 -58 h26 v110 h-26z', '#fff')), -8 + 10 * press, 1, 1 - 0.22 * press) } },
  'hand-slap': { w: 420, h: 300, ms: 700, draw: (t) => { const f = t < 0.35 ? (t / 0.35) ** 2 : 1; const back = t < 0.6 ? 0 : (t - 0.6) / 0.4; const x = 330 - 210 * f + 210 * back; return (t > 0.33 && t < 0.62 ? p('M70 60 l-30 -28 M52 110 l-44 -8 M60 170 l-40 16', 'none', 'stroke-width="12"') : '') + move(x, 160, big('open', -80 + 24 * f - 24 * back)) } },
}

export const marks = {
  'arrow': { w: 300, h: 300, ms: 700, draw: (t) => move(150 - 24 * hop(t, 1), 150 + 24 * hop(t, 1), p('M-96 96 L-96 6 L-66 36 L34 -64 L64 -34 L-36 66 L-6 96z', RED)) },
  'circle': { w: 360, h: 300, ms: 1400, draw: (t) => `<path d="M300 90 Q230 18 130 34 Q24 54 30 156 Q40 262 180 264 Q330 258 328 150 Q320 60 200 36" fill="none" stroke="${RED}" stroke-width="16" stroke-linecap="round" pathLength="100" stroke-dasharray="100" stroke-dashoffset="${t < 0.65 ? 0 : 100 - (100 * (t - 0.65)) / 0.35}"/>` },
  'questions': { w: 360, h: 300, ms: 1200, draw: (t) => [[80, 170, 1, 0], [180, 130, 1.35, 0.33], [288, 176, 1.05, 0.66]].map(([x, y, s, k]) => move(x, y - 18 * hop(t + k, 1), question, 8 * wave(t, 1, k), s)).join('') },
  'speed-lines': { w: 480, h: 480, ms: 960, draw: (t) => Array.from({ length: 28 }, (_, i) => { const a = (i * TAU) / 28 + (Math.floor(t * 3) * TAU) / 90; const r = 150 + ((i * 53 + Math.floor(t * 3) * 37) % 60); const d = 0.05; return `<path d="M${240 + r * Math.cos(a)} ${240 + r * Math.sin(a)} L${240 + 350 * Math.cos(a - d)} ${240 + 350 * Math.sin(a - d)} L${240 + 350 * Math.cos(a + d)} ${240 + 350 * Math.sin(a + d)}z" fill="#111"/>` }).join('') },
  // The next ones go on a face. Their picture is as wide as the face they are drawn for (L-30 puts them there): eyes at 32% and 68%.
  'tears': { w: 300, h: 300, ms: 700, draw: (t) => [96, 204].map((x, i) => p(`M${x - 24} 20 q-8 120 -2 ${232 + 8 * wave(t, 2, i / 2)} q26 26 52 0 q8 -120 -2 -${232 + 8 * wave(t, 2, i / 2)}z`, TEAR) + [0, 0.5].map((k) => { const f = (t * 2 + k + i * 0.25) % 1; return dot(x, 44 + f * 190, 8, 20, '#D8F1FD') }).join('')).join('') },
  'sweat': { w: 300, h: 300, ms: 800, draw: (t) => flying(t, [[70, 90, 24, -24, 40], [230, 90, -24, 24, 40], [56, 180, 40, -20, 50], [244, 180, -40, 20, 50]]) },
  'laser-eyes': { w: 900, h: 500, ms: 400, draw: (t) => { const g = 26 + 8 * hop(t, 2); return [[330, 120], [570, 120]].map(([x, y]) => `<g stroke-linecap="round"><path d="M${x} ${y} L${x + (x < 450 ? -290 : 290)} 460" stroke="#FF3B30" stroke-opacity=".45" stroke-width="${g * 2.1}"/><path d="M${x} ${y} L${x + (x < 450 ? -290 : 290)} 460" stroke="#FF3B30" stroke-width="${g}"/><path d="M${x} ${y} L${x + (x < 450 ? -290 : 290)} 460" stroke="#fff" stroke-width="${g * 0.4}"/></g>` + dot(x, y, 34 + g / 3, 34 + g / 3, '#FF3B30') + dot(x, y, 16, 16, '#fff')).join('') } },
  'sunglasses': { w: 400, h: 130, ms: 0, draw: () => `<g fill="#111"><path d="M0 20 h400 v24 h-20 v20 h-20 v20 h-20 v20 h-80 v-20 h-20 v-20 h-20 v-20 h-40 v20 h-20 v20 h-20 v20 h-80 v-20 h-20 v-20 h-20 v-20 h-20z"/></g><g fill="#fff"><path d="M60 44 h20 v20 h20 v20 h20 v-20 h-20 v-20 h20 v20 h20 v20 h20 v-20 h-20 v-20z M260 44 h20 v20 h20 v20 h20 v-20 h-20 v-20 h20 v20 h20 v20 h20 v-20 h-20 v-20z"/></g>` },
  'clown-nose': { w: 160, h: 160, ms: 900, draw: (t) => move(80, 80, el(0, 0, 60, 60, RED) + dot(-20, -22, 14, 10, '#F7A8A2'), 0, 1 + 0.08 * hop(t, 2)) },
}

// Made to sit above a head.
const orbit = (t, k) => { const a = TAU * (t + k); return { x: 200 + 150 * Math.cos(a), y: 90 + 44 * Math.sin(a), near: Math.sin(a) } }
export const confused = {
  'dizzy': { w: 400, h: 180, ms: 1600, draw: (t) => el(200, 90, 150, 44, 'none', 'stroke-opacity=".35" stroke-dasharray="4 22"') + [0, 0.25, 0.5, 0.75].map((k) => orbit(t, k)).sort((a, b) => a.near - b.near).map(({ x, y, near }) => move(x, y, starShape('#FFD43B'), 0, 0.95 + 0.25 * near)).join('') },
  'scribble': { w: 320, h: 240, ms: 800, draw: (t) => { const f = Math.floor(t * 4); const c = (n) => 26 * Math.sin(n * 2.4 + f * 1.7); return `<path d="M60 ${130 + c(1)} C${90 + c(2)} 20 ${230 + c(3)} 10 ${240 + c(4)} 110 S${70 + c(5)} 220 ${90 + c(6)} 110 S${280 + c(7)} 40 ${262 + c(8)} 150 S${110 + c(9)} 210 ${140 + c(10)} 90 S${270 + c(11)} 120 ${180 + c(12)} 176" fill="none" stroke="#fff" stroke-width="24" stroke-linecap="round"/><path d="M60 ${130 + c(1)} C${90 + c(2)} 20 ${230 + c(3)} 10 ${240 + c(4)} 110 S${70 + c(5)} 220 ${90 + c(6)} 110 S${280 + c(7)} 40 ${262 + c(8)} 150 S${110 + c(9)} 210 ${140 + c(10)} 90 S${270 + c(11)} 120 ${180 + c(12)} 176" fill="none" stroke="#2A2126" stroke-width="11" stroke-linecap="round"/>` } },
  'thinking-dots': { w: 340, h: 240, ms: 1200, draw: (t) => p('M60 30 h220 q36 0 36 36 v66 q0 36 -36 36 h-150 l-40 44 l4 -44 h-34 q-36 0 -36 -36 v-66 q0 -36 36 -36z', '#fff') + [0, 1, 2].map((i) => dot(110 + i * 60, 99 - 14 * Math.max(0, wave(t, 1, -i * 0.16)), 17)).join('') },
  'spiral': { w: 240, h: 240, ms: 1200, draw: (t) => { let d = 'M0 0'; for (let a = 0.3; a < 5.2 * Math.PI; a += 0.3) d += ` L${(a * 6.2 * Math.cos(a)).toFixed(1)} ${(a * 6.2 * Math.sin(a)).toFixed(1)}`; return move(120, 120, `<path d="${d}" fill="none" stroke="#fff" stroke-width="24" stroke-linecap="round" stroke-linejoin="round"/><path d="${d}" fill="none" stroke="#2A2126" stroke-width="11" stroke-linecap="round" stroke-linejoin="round"/>`, 360 * t) } },
  'loading': { w: 240, h: 240, ms: 1200, draw: (t) => Array.from({ length: 12 }, (_, i) => { const age = (((Math.floor(t * 12) - i) % 12) + 12) % 12; return move(120, 120, `<path d="M0 -58 V-98" stroke="#2A2126" stroke-width="26" stroke-linecap="round"/><path d="M0 -58 V-98" stroke="rgb(${255 - age * 15} ${255 - age * 15} ${255 - age * 15})" stroke-width="15" stroke-linecap="round"/>`, i * 30) }).join('') },
}

// Mouths that follow a sound (L-38). The app counts on this order: pictures 0 to 4 are the mouth from shut to wide open, then it closes again so the sticker also moves by itself.
// The upper lip stays where it is and the jaw drops, so it sits on a face like a real one.
const MOUTH = '#4A0E17'
const TONGUE = '#F2788A'
const mouth = (w, h, body) => ({ w, h, ms: 640, draw: (t) => body(1 - Math.abs(Math.round(t * 8) - 4) / 4) })
// The hole between the lips: from corner to corner at [half] of the middle x, [bow] up in the middle, [drop] down.
const gap = (x, y, half, bow, drop) => `M${x - half} ${y} C${x - half * 0.6} ${y - bow} ${x - half * 0.2} ${y - bow} ${x} ${y - bow * 0.6} C${x + half * 0.2} ${y - bow} ${x + half * 0.6} ${y - bow} ${x + half} ${y} C${x + half * 0.8} ${y + drop * 1.25} ${x - half * 0.8} ${y + drop * 1.25} ${x - half} ${y}z`
const inside = (id, d, body) => `<clipPath id="${id}"><path d="${d}"/></clipPath>${p(d, MOUTH)}<g clip-path="url(#${id})">${body}</g>`
const line = (d, color, width) => `<path d="${d}" fill="none" stroke="${color}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round"/>`
const row = (x, y, half, height, count) => p(`M${x - half} ${y} h${2 * half} v${height} h${-2 * half}z`, '#fff') + Array.from({ length: count - 1 }, (_, i) => line(`M${x - half + ((i + 1) * 2 * half) / count} ${y} v${height}`, '#D9DEE3', 4)).join('')

export const mouths = {
  'mouth-lips': mouth(320, 260, (o) => { const d = gap(160, 78, 118 - 22 * o, 12 + 14 * o, 10 + 118 * o); return line(d, '#2A2126', 62) + line(d, '#D8334A', 48) + (o ? inside('m', d, el(160, 100 + 120 * o, 62, 40, TONGUE) + p(`M60 30 h200 v${36 + 14 * o} q-100 22 -200 0z`, '#fff')) : p(d, '#D8334A') + line('M44 78 Q104 66 160 76 Q216 66 276 78', '#7D1628', 9)) + line(`M${104 + 12 * o} ${54 - 8 * o} q14 -8 30 -6`, '#F2909C', 9) }),
  'mouth-smile': mouth(340, 260, (o) => { const d = `M40 60 Q170 ${96 - 22 * o} 300 60 Q${290 - 10 * o} ${84 + 160 * o} 170 ${100 + 140 * o} Q${50 + 10 * o} ${84 + 160 * o} 40 60z`; return (o ? inside('m', d, el(170, 120 + 118 * o, 74, 48, TONGUE) + p('M20 30 h300 v66 q-150 26 -300 0z', '#fff')) : '') + line(o ? d : 'M40 60 Q170 124 300 60', '#2A2126', 14) + line('M26 72 q4 -20 22 -24 M314 72 q-4 -20 -22 -24', '#2A2126', 12) }),
  'mouth-teeth': mouth(360, 260, (o) => p(`M60 24 h240 q40 0 40 40 v${46 + 96 * o} q0 40 -40 40 h-240 q-40 0 -40 -40 v${-46 - 96 * o} q0 -40 40 -40z`, '#2A2126') + p(`M44 88 h272 v${28 + 92 * o} h-272z`, MOUTH) + (o > 0.3 ? el(180, 118 + 74 * o, 70, 30 * o, TONGUE) : '') + row(180, 42, 138, 48, 7) + row(180, 88 + 92 * o, 138, 44, 7)),
  'mouth-fangs': mouth(340, 270, (o) => { const d = gap(170, 74, 128 - 14 * o, 16, 12 + 128 * o); return line(d, '#2A2126', 50) + line(d, '#5B2A86', 36) + (o ? inside('m', d, el(170, 118 + 118 * o, 60, 40, '#E0445C') + p(`M100 50 h38 L119 ${104 + 38 * o}z M202 50 h38 L221 ${104 + 38 * o}z`, '#fff') + p('M142 50 h56 v36 h-56z', '#fff')) : p(d, '#5B2A86') + line('M44 74 Q108 60 170 72 Q232 60 296 74', '#24093D', 9) + p('M100 76 h30 L115 126z M210 76 h30 L225 126z', '#fff')) }),
  'mouth-muzzle': mouth(340, 270, (o) => { const jaw = `M96 128 Q170 150 244 128 Q236 ${150 + 104 * o} 170 ${150 + 104 * o} Q104 ${150 + 104 * o} 96 128z`; return (o ? line(jaw, '#2A2126', 44) + line(jaw, '#F4F1EC', 30) + inside('m', jaw, el(170, 158 + 92 * o, 44, 40, TONGUE)) : '') + el(112, 96, 84, 60, '#F4F1EC') + el(228, 96, 84, 60, '#F4F1EC') + line('M170 72 V120', '#F4F1EC', 66) + line('M170 76 V112 M170 112 Q150 144 112 134 M170 112 Q190 144 228 134', '#2A2126', 10) + p('M138 46 q32 -18 64 0 q4 30 -32 38 q-36 -8 -32 -38z', '#E88A97') + [[78, 92], [96, 112], [262, 92], [244, 112]].map(([x, y]) => dot(x, y, 5, 5, '#B9B2A8')).join('') }),
  'mouth-beak': mouth(320, 280, (o) => { const low = 104 + 86 * o; return (o ? p(`M52 96 L268 96 L${236} ${low + 6} L84 ${low + 6}z`, MOUTH) + el(160, low, 48, 26 * o, TONGUE) : '') + p(`M66 ${low} Q160 ${low - 26} 254 ${low} Q232 ${low + 66} 160 ${low + 76} Q88 ${low + 66} 66 ${low}z`, '#E07B14') + p('M40 104 Q60 30 160 24 Q260 30 280 104 Q220 96 160 136 Q100 96 40 104z', '#F9A825') + el(126, 66, 9, 6, '#B75F0A') + el(194, 66, 9, 6, '#B75F0A') }),
}
