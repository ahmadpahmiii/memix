# L-63 · Captions in a second language

Owner, 29 Dec 2026: step 3 of `docs/ux/research/2026-12-29-capcut-all-features.md` (CapCut: bilingual captions). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-63/`.

**Jobs:** "My joke is in Indonesian. I want people abroad to get it too." "I found something funny in English; my friends should read it in our language."

**Done when:** every caption has its translation under it, offline.

## The tool
**Translate** on the main bar, right after Auto captions. With no words on the video: "There are no words on this video yet. Add some, then translate them."

## The sheet
| Part | What it does |
| --- | --- |
| Hint | "Your phone translates the words on your video by itself. They are never sent anywhere." |
| From | The language of the captions, found by the phone and changeable. The phone's own languages come first, then the five of the app, then the rest by name. |
| To | The first other language. Picking the language of the other row swaps the two. |
| Show translation | **Under captions** or **Instead of them**. |
| A line about size | Android, when one of the two isn't on the phone yet: "A new language is about 30 MB from Google, just once." |
| Remove translation | When there is one. |
| Button | Android: **Translate with Google**, with "Powered by Google Translate" under it. iPhone: **Translate**. |

After the tap: a bar and **Stop**. A tap beside the sheet doesn't stop it; Stop and back do, and lead back to the choices. On iPhone the system asks by itself before it downloads a language; closing that question leads back to the choices too.

## What is translated
- Every text on the video with a letter in it: Auto captions, tapped words, and texts the user typed. Numbers and signs alone stay as they are.
- Words and short lines are put together before they are translated, up to 90 characters, never over a pause of 0.3 seconds or past a ! or ?. "beli" and "ikan" alone say too little.
- A text in capitals is translated as an ordinary sentence and comes back in capitals.

## What lands
- **Under captions:** each translation right under its caption, about two thirds of its size, in the same look, turned the same way and moving with it. Above it when there is no room below. A long one is cut into lines of about 42 characters that take turns while its captions show, so nothing covers the picture.
- **Instead of them:** the translation takes the place, look and size of the captions; smaller only when it wouldn't fit the width.
- One undo step: **Undo: Translate**. The playhead moves to the first, and "Translated by Google. Tap a line to change its words." (iPhone: "Translated. ...").
- They are ordinary captions. The look and place of one line under a sentence are those of all lines under it.
- Translating again replaces the translation from before. A translation is never translated itself.

## When it doesn't work
| Case | What the sheet says |
| --- | --- |
| No connection for a new language | "The language isn't on your phone yet. Check your connection and try again in a minute." |
| No room | "There is no room for this language on your phone. Free up some space, then try again." |
| The translator failed | "Your phone couldn't translate this. Is the first language right?" |
| iPhone with iOS 17 | "Translating needs iOS 18 or newer. You can update your iPhone in Settings." |

## Not in it
- Photos: type the second line yourself.
- Two translations at once: the second replaces the first.
- Slang. A phone's translator takes jokes word for word; that is why the toast says how to change a line.
- A chat story: its bubbles stand close together, so there **Instead of them** looks better than Under captions.

## Accessibility
The tool says "put your captions in another language". The bar is spoken with its percent, a problem is read out by itself, and the result is announced.

## Analytics
`tool_use` with tool `translate_captions`, value the two languages and the place (`id_en_under`, `id_en_instead`), or `remove`. Never the words.

## Phone checks (nobody ran it on a phone)
1. Auto captions or a few typed texts in Indonesian, Translate, English: is From guessed right, does the download finish, are the lines right?
2. The same in airplane mode, once both languages are there.
3. Stop during the download and during the translation; then again.
4. Google's rules ask for its name at the button and at the result: compare the sheet with their page before the release (the page could not be opened while building).
5. iPhone (iOS 18 or newer, not the simulator, where Apple's translator doesn't run): the system's download question shows over the sheet, and closing it leads back to the choices.
