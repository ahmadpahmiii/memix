# What Google and Apple say about their voices (Read aloud, L-57)

Read on 30 Dec 2026 from the official pages, at the owner's request. A reading by the builder, not legal advice.

**Question:** may a video made with Memix, with a voice of the phone in it, be published, also by someone who earns money with it?

## Short answer
| | What it says | Read aloud |
| --- | --- | --- |
| **Android, Google's voices** | Nothing forbids it. No rule for the voices by name, no "personal use only" | On, once the owner sets the switch |
| **Android, voices of phone makers** (Samsung and others) | Not read; each has its own terms | Never offered (changed today) |
| **iPhone, Apple's normal voices** | The iPhone license is silent. **The Mac license forbids it for the same kind of voices** | Off, until Apple answers in writing |
| **iPhone, Personal Voice** | Forbidden: personal, non-commercial use only | Never offered |

## Apple
- **iPhone license**, checked in [iOS 17](https://www.apple.com/legal/sla/docs/iOS17_iPadOS17.pdf), [18](https://www.apple.com/legal/sla/docs/iOS18_iPadOS18.pdf), [26](https://www.apple.com/legal/sla/docs/iOS26_iPadOS26.pdf) and [27](https://www.apple.com/legal/sla/docs/iOS27_iPadOS27.pdf): the words "system voices" are not in it. Since the newer versions it does limit Personal Voice, Live Captions and Memoji to personal, non-commercial use. It also says that Apple keeps "all rights not expressly granted to you".
- **Mac license**, from [Big Sur](https://www.apple.com/legal/sla/docs/macOSBigSur.pdf) to [macOS 27](https://www.apple.com/legal/sla/docs/macOS27.pdf): system voices may be used "to create your own original content and projects for your personal, non-commercial use", and not for "publishing or redistribution […] in a profit, non-profit, public sharing or commercial context".
- **[Developer agreement](https://developer.apple.com/support/terms/apple-developer-program-license-agreement/)** (29 Oct 2026): no rule for `AVSpeechSynthesizer` or its voices.
- So nobody can point at a sentence that forbids it on an iPhone, but the Mac text shows how Apple thinks about it, and memes are made for public sharing. In an app that shows ads this is worth one question to Apple. The iPhone version comes months after Android, so asking costs nothing.

## Google
- **[Google Terms](https://policies.google.com/terms?hl=en)** cover the voice app: its [Play page](https://play.google.com/store/apps/details?id=com.google.android.tts&hl=en) links to them and says that other apps use it to read text aloud; the [list of terms per service](https://policies.google.com/terms/service-specific?hl=en) has nothing extra for it.
- They say about content that some Google services make for a user: "Google won't claim ownership over that content." They don't limit it to personal use. They forbid copying or selling the software itself, using AI-made content to train AI, and passing it off as made by a human to mislead.
- Google nowhere says "yes, you may publish these voices" for the free voices of the phone. What is left is a small risk, not none.
- Google's newer [ML Kit text to speech](https://developers.google.com/ml-kit/genai/text-to-speech/android) is not used by Memix and can't be: see below.

## Found on the way: Auto captions broke a Google rule
Memix is for 13 and older. The [terms of Google's ML Kit GenAI tools](https://developers.google.com/ml-kit/genai-terms) say: don't use them in an app "that is directed towards or is likely to be accessed by individuals under the age of 18". Auto captions (L-56) on Android asked one of those tools first ([speech recognition](https://developers.google.com/ml-kit/genai/speech-recognition/android)).

**Fixed today:** that tool is taken out. Auto captions on Android use the phone's own recognizer, which was the second choice before. What it costs:
- Android 13 or newer instead of 12.
- Android always asks for the microphone, though only the video is read.
- On Android 13 the phone doesn't say when each word is said, so words are spread over the sentence. From Android 14 it can.

The other ML Kit tools in Memix (cut-out, translate) follow the [normal ML Kit terms](https://developers.google.com/ml-kit/terms), which have no such age rule.

## Still open
- Ask Apple: "May an app save the voice of `AVSpeechSynthesizer` into a video that the user publishes, also for money?"
- Google's [naming rules for Translate](https://developers.google.com/ml-kit/language/translation/translation-terms) (L-63) point to a page this session can't open (`docs.cloud.google.com/translate/attribution`). Memix names Google on the button, under it and at the result.
