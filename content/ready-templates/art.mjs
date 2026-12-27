// The cast and scenes of the ready templates (L-25). Every shape is drawn here, for Memix: nothing is traced or copied.
const INK = '#2A2126'
const W = 7
// The extra attributes come first: a repeated attribute keeps its first value.
const o = (extra = '') => `${extra} stroke="${INK}" stroke-width="${W}" stroke-linecap="round" stroke-linejoin="round"`
const p = (d, fill = 'none', extra = '') => `<path d="${d}" fill="${fill}" ${o(extra)}/>`
const flat = (d, fill) => `<path d="${d}" fill="${fill}"/>`
const el = (cx, cy, rx, ry, fill, extra = '') => `<ellipse cx="${cx}" cy="${cy}" rx="${rx}" ry="${ry}" fill="${fill}" ${o(extra)}/>`
const dot = (cx, cy, rx, ry = rx, fill = INK) => `<ellipse cx="${cx}" cy="${cy}" rx="${rx}" ry="${ry}" fill="${fill}"/>`
const at = (x, y, s, body, { flip = false, turn = 0 } = {}) => `<g transform="translate(${x} ${y}) rotate(${turn}) scale(${flip ? -s : s} ${s})">${body}</g>`

// ---- Faces: every character is drawn around (0,0), about 300 wide, its face at the origin ----

const eyes = {
  open: (d = 44, y = 0, look = 0) => [-d, d].map((x) => el(x, y, 25, 28, '#fff') + dot(x + look, y + 2, 11, 13) + dot(x + look + 4, y - 3, 4, 4, '#fff')).join(''),
  wide: (d = 48, y = -4) => [-d, d].map((x) => el(x, y, 38, 42, '#fff') + dot(x, y, 8, 9)).join(''),
  closed: (d = 44, y = 4) => [-d, d].map((x) => p(`M${x - 24} ${y} q24 18 48 0`)).join(''),
  happy: (d = 44, y = 6) => [-d, d].map((x) => p(`M${x - 24} ${y} q24 -30 48 0`)).join(''),
  side: (d = 44, y = 0) => [-d, d].map((x) => el(x, y, 27, 25, '#fff') + dot(x + 14, y + 4, 11, 12) + flat(`M${x - 31} ${y - 30} h62 v26 h-62z`, 'var(--lid)') + p(`M${x - 28} ${y - 4} h56`)).join(''),
  flat: (d = 44, y = 2) => [-d, d].map((x) => el(x, y, 25, 22, '#fff') + dot(x, y + 5, 10, 11) + flat(`M${x - 30} ${y - 27} h60 v22 h-60z`, 'var(--lid)') + p(`M${x - 26} ${y - 5} h52`)).join(''),
  angry: (d = 44, y = 2) => [[-d, 1], [d, -1]].map(([x, k]) => el(x, y, 24, 24, '#fff') + dot(x + 5 * k, y + 3, 9, 10) + p(`M${x - 30} ${y - 26 - 10 * k * 1} L${x + 30} ${y - 26 + 10 * k}`, 'none', 'stroke-width="12"')).join(''),
  cry: (d = 44, y = 0) => [-d, d].map((x) => flat(`M${x - 16} ${y + 6} q-6 60 -2 100 h34 q6 -50 0 -100z`, '#8ED3F5') + p(`M${x - 26} ${y} q26 22 52 0`) + p(`M${x - 28} ${y - 26} q20 ${x < 0 ? -18 : -4} 50 ${x < 0 ? -4 : 0}`)).join(''),
}
const mouths = {
  none: () => '',
  smile: (y) => p(`M-26 ${y} q26 26 52 0`),
  grin: (y) => p(`M-40 ${y - 6} q40 60 80 0z`, '#fff') + p(`M-34 ${y + 9} h68`),
  sad: (y) => p(`M-22 ${y + 12} q22 -22 44 0`),
  line: (y) => p(`M-20 ${y + 4} h40`),
  smirk: (y) => p(`M-20 ${y + 6} q26 10 46 -14`),
  o: (y) => el(0, y + 14, 20, 27, '#7A2F35'),
  yell: (y) => p(`M-40 ${y - 6} q40 -16 80 0 q10 62 -40 66 q-50 -4 -40 -66z`, '#7A2F35') + flat(`M-22 ${y + 44} q22 -20 44 0 q-20 18 -44 0z`, '#E8757C') + flat(`M-32 ${y - 3} h64 l-6 12 h-52z`, '#fff'),
}
const pair = (lid, look) => `style="--lid:${lid}"` + (look ?? '')

const cat = ({ eye = 'open', mouth = 'line', arms = '', coat = '#F0A23C', dark = '#C9781F', bib = '#FCE3BE', cheek = false } = {}) => `<g ${pair(coat)}>
  <g transform="translate(0 -26)">${p('M-112 330 q-16 -180 60 -210 h104 q76 30 60 210z', coat)}${flat('M-44 330 q-10 -146 44 -160 q54 14 44 160z', bib)}</g>
  ${p('M-122 -8 L-118 -118 L-54 -84 Q0 -100 54 -84 L118 -118 L122 -8 Q124 104 0 108 Q-124 104 -122 -8z', coat)}
  ${flat('M-104 -86 L-70 -68 L-100 -44z M104 -86 L70 -68 L100 -44z', '#F7C9B0')}
  ${flat('M-14 -92 h28 l-14 40z M-46 -84 h20 l-6 26z M46 -84 h-20 l6 26z', dark)}
  ${flat('M-50 62 Q-44 30 0 36 Q44 30 50 62 Q40 98 0 98 Q-40 98 -50 62z', bib)}
  ${cheek ? dot(-84, 40, 17, 11, '#F2867A') + dot(84, 40, 17, 11, '#F2867A') : ''}
  ${eyes[eye]()}${p('M-11 36 h22 l-11 13z', '#D9636B')}${mouths[mouth](60)}
  ${p('M-86 42 l-52 -10 M-86 56 l-52 6 M86 42 l52 -10 M86 56 l52 6', 'none', 'stroke-width="4"')}${arms}</g>`

const duck = ({ eye = 'open', arms = '', beak = 'closed', coat = '#FBE36A', hat = '' } = {}) => `<g ${pair(coat)}>
  ${p('M-104 310 q-22 -176 40 -216 h128 q62 40 40 216z', coat)}
  ${p('M-100 0 Q-104 -112 0 -114 Q104 -112 100 0 Q96 112 0 116 Q-96 112 -100 0z', coat)}
  ${p('M-6 -112 q-20 -34 6 -50 q-2 22 14 24 q14 -10 20 -2 q-12 22 -26 28', coat)}
  ${eyes[eye](40, -16)}
  ${beak === 'open' ? p('M-52 30 q52 -26 104 0 q-10 20 -52 20 q-42 0 -52 -20z', '#F28A2E') + p('M-38 44 q38 14 76 0 q-6 44 -38 46 q-32 -2 -38 -46z', '#C9521F') : p('M-54 34 q54 -30 108 0 q-12 34 -54 34 q-42 0 -54 -34z', '#F28A2E') + p('M-44 40 q44 14 88 0')}
  ${hat}${arms}</g>`

const capy = ({ eye = 'flat', mouth = 'line', arms = '', coat = '#A9744F' } = {}) => `<g ${pair(coat)}>
  ${p('M-132 310 q-14 -190 56 -216 h152 q70 26 56 216z', coat)}
  ${p('M-88 -90 q-28 -34 -44 -4 q0 32 34 36z M88 -90 q28 -34 44 -4 q0 32 -34 36z', '#8A5A3A')}
  ${p('M-104 -40 Q-100 -108 0 -110 Q100 -108 104 -40 L108 60 Q104 122 0 124 Q-104 122 -108 60z', coat)}
  ${flat('M-74 40 Q-70 14 0 14 Q70 14 74 40 L72 84 Q50 108 0 108 Q-50 108 -72 84z', '#8A5A3A')}
  ${eyes[eye](58, -28)}${dot(-22, 38, 9, 7)}${dot(22, 38, 9, 7)}${mouths[mouth](66)}${arms}</g>`

const frog = ({ eye = 'open', mouth = 'smile', arms = '', coat = '#7DBB57' } = {}) => `<g ${pair(coat)}>
  ${p('M-116 310 q-20 -176 44 -216 h144 q64 40 44 216z', coat)}${flat('M-56 310 q-8 -150 56 -164 q64 14 56 164z', '#DCEBB4')}
  ${p('M-96 -62 a46 46 0 0 1 86 -20 h20 a46 46 0 0 1 86 20 Q136 0 128 40 Q110 110 0 112 Q-110 110 -128 40 Q-136 0 -96 -62z', coat)}
  ${eyes[eye](54, -62)}${dot(-12, 6, 4)}${dot(12, 6, 4)}
  ${mouth === 'smile' ? p('M-78 40 q78 52 156 0') : mouth === 'line' ? p('M-70 50 h140') : mouths[mouth](44)}${arms}</g>`

const hen = ({ eye = 'open', arms = '', open = false, coat = '#FFFFFF', big = false } = {}) => `<g ${pair(coat)}>
  ${big ? p('M-190 330 q-10 -180 60 -210 q40 -30 70 -26 h120 q30 -4 70 26 q70 30 60 210z', coat) + p('M-70 170 q36 30 70 4 q34 26 70 -4 M0 174 v60') : p('M-110 330 q-20 -196 44 -236 h132 q64 40 44 236z', coat)}
  ${p('M-44 -98 q-14 -52 20 -44 q8 -34 36 -8 q36 -20 32 20 q22 6 4 34z', '#E2453C')}
  ${p('M-86 -6 Q-88 -108 0 -110 Q88 -108 86 -6 Q90 112 0 114 Q-90 112 -86 -6z', coat)}
  ${eyes[eye](38, -22)}
  ${open ? p('M-30 18 L0 6 L30 18 L0 34z', '#F5B335') + p('M-24 30 L0 38 L24 30 L0 66z', '#E08E1B') : p('M-28 18 L0 6 L28 18 L0 48z', '#F5B335') + p('M-26 20 h52')}
  ${p('M-14 50 q-8 40 10 42 q22 -2 10 -40z', '#E2453C')}${arms}</g>`

const chick = ({ eye = 'cry', arms = '' } = {}) => `<g ${pair('#FBE36A')}>
  ${p('M-30 140 v26 h-18 h30 M30 140 v26 h18 h-30', 'none', 'stroke-width="6"')}${p('M-90 90 Q-100 -70 0 -74 Q100 -70 90 90 Q70 146 0 146 Q-70 146 -90 90z', '#FBE36A')}${eyes[eye](34, -8)}${p('M-20 26 L0 18 L20 26 L0 46z', '#F28A2E')}${p('M-8 -74 q-6 -26 8 -34 q-2 20 14 22', '#FBE36A')}${arms}</g>`

const dog = ({ eye = 'angry', mouth = 'yell', arms = '', coat = '#E9D8C3' } = {}) => `<g ${pair(coat)}>
  ${p('M-112 330 q-16 -210 56 -240 h112 q72 30 56 240z', coat)}
  ${p('M-104 -10 Q-108 -106 0 -108 Q108 -106 104 -10 Q104 104 0 108 Q-104 104 -104 -10z', coat)}
  ${p('M-84 -88 q-66 -8 -68 70 q0 52 30 54 q30 -10 36 -70z M84 -88 q66 -8 68 70 q0 52 -30 54 q-30 -10 -36 -70z', '#8C5E3C')}
  ${flat('M20 -60 Q84 -66 82 6 Q60 38 24 20z', '#C39A72')}${eyes[eye](44, -10)}${p('M-16 22 q16 -10 32 0 q-4 18 -16 20 q-12 -2 -16 -20z', INK)}${mouths[mouth](54)}${arms}</g>`

const hand = (x, y, fill, turn = 0, kind = 'open') => at(x, y, 1, kind === 'point' ? p('M-20 24 q-14 -34 8 -40 h14 q-2 -56 14 -56 q16 2 12 56 q20 8 12 40 q-26 18 -60 0z', fill) : kind === 'up' ? p('M-24 26 q-12 -40 10 -46 q8 -42 24 -34 q10 8 0 36 h22 q14 4 8 44 q-30 16 -64 0z', fill) : p('M-26 26 q-22 -20 -12 -34 q10 -6 16 6 q-6 -44 8 -46 q14 0 14 34 q4 -40 18 -36 q14 4 6 40 q12 -26 22 -18 q8 10 -10 42 q-20 34 -62 12z', fill), { turn })
const arm = (d, fill, width = 44) => `<path d="${d}" fill="none" stroke="${INK}" stroke-width="${width + 14}" stroke-linecap="round" stroke-linejoin="round"/><path d="${d}" fill="none" stroke="${fill}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round"/>`

const CAT = '#F0A23C', DUCK = '#FBE36A', CAPY = '#A9744F', FROG = '#7DBB57', DOG = '#E9D8C3'
const bg = (w, h, fill) => `<rect width="${w}" height="${h}" fill="${fill}"/>`
const rays = (w, h, a, b) => bg(w, h, a) + Array.from({ length: 12 }, (_, i) => { const t = (i * 2 * Math.PI) / 12, u = t + Math.PI / 12, r = Math.max(w, h) * 1.2; return flat(`M${w / 2} ${h * 0.55} L${w / 2 + r * Math.cos(t)} ${h * 0.55 + r * Math.sin(t)} L${w / 2 + r * Math.cos(u)} ${h * 0.55 + r * Math.sin(u)}z`, b) }).join('')
const star = (x, y, s, fill = '#fff') => at(x, y, s, flat('M0 -20 L6 -6 L20 0 L6 6 L0 20 L-6 6 L-20 0 L-6 -6z', fill))

// ---- Portraits: 640 x 640, the pictures a user can also pick for a picture slot ----
const S = 640
const face = (back, body) => ({ w: S, h: S, svg: back + body })
export const portraits = {
  'cat-no': face(bg(S, S, '#E8C4A0'), at(300, 320, 1.25, cat({ eye: 'closed', mouth: 'sad', arms: arm('M90 230 Q170 220 176 120', CAT) + hand(180, 80, CAT, 8) }), { turn: -7 })),
  'cat-yes': face(rays(S, S, '#F7C95C', '#F9D67F'), at(300, 320, 1.25, cat({ eye: 'happy', mouth: 'grin', cheek: true, arms: arm('M96 230 Q170 230 178 140', CAT) + hand(182, 96, CAT, 0, 'up') }), { turn: 5 })),
  'cat-shock': face(rays(S, S, '#7FB8D8', '#93C6E2'), at(320, 330, 1.35, cat({ eye: 'wide', mouth: 'o', arms: arm('M-104 250 Q-168 190 -112 74', CAT) + arm('M104 250 Q168 190 112 74', CAT) + hand(-108, 62, CAT, 20) + hand(108, 62, CAT, -20) }))),
  'cat-cry': face(bg(S, S, '#8FA3C7'), at(310, 320, 1.25, cat({ eye: 'cry', mouth: 'sad', arms: arm('M96 236 Q176 240 182 160', CAT) + hand(184, 116, CAT, 0, 'up') }))),
  'cat-side': face(bg(S, S, '#B9D3B0'), at(290, 330, 1.35, cat({ eye: 'side', mouth: 'smirk' }), { turn: -4 })),
  'cat-calm': face(bg(S, S, '#EFE6DA'), at(320, 300, 1.15, cat({ eye: 'flat', mouth: 'line', coat: '#8B98A8', dark: '#66727F', bib: '#DDE3E8' })) + p('M-10 520 H650 V650 H-10z', '#C98F5B') + at(150, 20, 1, p('M270 440 h100 l-8 96 h-84z', '#E2453C') + p('M370 458 q44 0 38 34 q-6 28 -42 22') + p('M300 420 q-12 -16 0 -30 M334 420 q-12 -16 0 -30', 'none', 'stroke-width="5"'))),
  'dog-yell': face(rays(S, S, '#E97C5E', '#F08E70'), at(290, 320, 1.25, dog({ arms: arm('M96 236 Q190 220 214 130', DOG) + hand(226, 88, DOG, 60, 'point') }), { turn: 4 })),
  'duck-ok': face(bg(S, S, '#86C9BF'), at(320, 330, 1.3, duck({ eye: 'open', arms: arm('M88 236 Q160 236 166 170', DUCK) + hand(170, 126, DUCK, 0, 'up') }))),
  'duck-panic': face(bg(S, S, '#F3B6A5'), at(320, 330, 1.3, duck({ eye: 'wide', beak: 'open' })) + [[150, 150, 20], [490, 140, -20], [520, 260, -30]].map(([x, y, t]) => at(x, y, 1, p('M0 -26 q20 26 0 40 q-20 -14 0 -40z', '#8ED3F5'), { turn: t })).join('')),
  'capy-chill': face(bg(S, S, '#9CC7B0') + el(520, 130, 60, 60, '#F9D67F'), at(320, 330, 1.2, capy({ eye: 'closed', mouth: 'smile' })) + el(320, 172, 40, 36, '#F28A2E') + p('M320 140 q6 -20 26 -18', '#4E8A43')),
  'capy-sip': face(bg(S, S, '#C9B7DC'), at(300, 320, 1.2, capy({ eye: 'side', mouth: 'line', arms: arm('M110 230 Q150 210 96 130', CAPY) })) + p('M366 392 h84 l-12 118 h-60z', '#fff') + p('M372 440 h72 l-8 66 h-54z', '#F28A2E') + p('M404 392 L384 372', 'none', 'stroke-width="12"') + hand(452, 470, CAPY, -70)),
  'frog-happy': face(rays(S, S, '#F2A7B5', '#F6B9C4'), at(320, 340, 1.25, frog({ eye: 'open', arms: arm('M-104 240 Q-190 190 -180 90', FROG) + arm('M104 240 Q190 190 180 90', FROG) + hand(-180, 60, FROG, -10) + hand(180, 60, FROG, 10) }))),
  'hen-mock': face(bg(S, S, '#F6D26B'), at(330, 300, 1.2, hen({ eye: 'side', open: true, arms: p('M-104 200 q-90 -10 -80 -90 q40 60 96 40z M104 200 q90 -10 80 -90 q-40 60 -96 40z', '#fff') }), { turn: 14 }) + star(110, 120, 1.2) + star(540, 520, 1)),
  'hen-strong': face(rays(S, S, '#5C86B8', '#6B94C4'), at(320, 330, 1.15, hen({ eye: 'angry', big: true, arms: arm('M-176 230 Q-250 170 -190 90', '#fff', 60) + arm('M176 230 Q250 170 190 90', '#fff', 60) }))),
  'chick-weak': face(bg(S, S, '#C7D3DE'), at(320, 400, 1.1, chick())),
  'dog-happy': face(bg(S, S, '#A7CBE6'), at(320, 330, 1.3, dog({ eye: 'happy', mouth: 'grin' }))),
}
export { p, flat, el, dot, at, arm, hand, bg, rays, star, cat, duck, capy, frog, hen, chick, dog, CAT, DUCK, CAPY, FROG, DOG, INK, o }
