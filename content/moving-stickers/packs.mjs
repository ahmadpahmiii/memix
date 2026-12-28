// The tabs of the Stickers sheet that come with the app (L-29), in the order they show.
import { characters, confused, mouths } from './stickers.mjs'

/** Google's animated Noto emoji, by our name: https://googlefonts.github.io/noto-emoji-animation/ (CC BY 4.0, proof in LICENSE.md). */
export const emoji = {
  'face-crying': '1f62d', 'face-laughing': '1f602', 'face-rolling': '1f923', 'face-scream': '1f631', 'face-angry': '1f621', 'face-exploding': '1f92f', 'face-sad': '1f622',
  'face-cool': '1f60e', 'face-thinking': '1f914', 'face-nerd': '1f913', 'face-clown': '1f921', 'face-cold': '1f976', 'face-asleep': '1f634', 'skull': '1f480',
  'hand-right': '1f449', 'hand-left': '1f448', 'hand-up': '1f446', 'hand-down': '1f447', 'hand-clap': '1f44f', 'hand-good': '1f44d', 'hand-bad': '1f44e', 'hand-fist': '1f44a', 'hand-please': '1f64f', 'hand-stop': '1f91a',
  'boom': '1f4a5', 'fire': '1f525', 'hundred': '1f4af', 'eyes': '1f440', 'siren': '1f6a8', 'popcorn': '1f37f', 'party': '1f389', 'poop': '1f4a9', 'exclamation': '2757',
  'puzzled': '1f615', 'dizzy-face': '1f635', 'suspicious': '1f928', 'monocle': '1f9d0', 'question': '2753',
}
export const credit = 'Google (Noto Emoji), CC BY 4.0'
const named = (start) => Object.keys(emoji).filter((name) => name.startsWith(start))
export const packs = [
  { id: 'memix-characters', title: { en: 'Characters', id: 'Karakter', es: 'Personajes', pt: 'Personagens', hi: 'कैरेक्टर' }, stickers: Object.keys(characters) },
  { id: 'memix-faces', title: { en: 'Faces', id: 'Wajah', es: 'Caras', pt: 'Rostos', hi: 'चेहरे' }, stickers: [...named('face-'), 'skull', 'tears', 'sunglasses', 'laser-eyes', 'sweat', 'clown-nose'] },
  { id: 'memix-mouths', title: { en: 'Mouths', id: 'Mulut', es: 'Bocas', pt: 'Bocas', hi: 'मुंह' }, stickers: Object.keys(mouths) },
  { id: 'memix-confused', title: { en: 'Confused', id: 'Bingung', es: 'Confusión', pt: 'Confusão', hi: 'कन्फ्यूज़' }, stickers: ['questions', ...Object.keys(confused), 'question', 'puzzled', 'dizzy-face', 'suspicious', 'monocle'] },
  { id: 'memix-hands', title: { en: 'Hands', id: 'Tangan', es: 'Manos', pt: 'Mãos', hi: 'हाथ' }, stickers: ['hand-pet', 'hand-slap', ...named('hand-')] },
  { id: 'memix-marks', title: { en: 'Marks', id: 'Tanda', es: 'Marcas', pt: 'Marcas', hi: 'निशान' }, stickers: ['boom', 'arrow', 'circle', 'speed-lines', 'exclamation', 'fire', 'hundred', 'eyes', 'siren', 'popcorn', 'party', 'poop'] },
]
