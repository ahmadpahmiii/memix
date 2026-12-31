<!--
DRAFT for P6-04a (PM, 15 Dec 2026). Not legal advice; owner decision 2 (legal check) applies.
Source of every fact: docs/pm/data-inventory.md (head 0291e26). Written as if the P5-04 follow-up is built:
the US-state analytics switch next to Privacy choices, and the "Don't include personal details" hint on the report note.
Placeholders in [SQUARE BRACKETS] are filled by the owner at publish time; no personal details go into the repo.
Items marked (unverified) describe Google SDK internals that need Google's own data-disclosure pages, which could not be read
from the cloud session; check them on the owner's Mac before publishing and delete the marks.
The backend engineer turns this file into the static page (decision 1A: Cloudflare Pages). English only for the closed test;
translated with P5-06b before the production rollout.
-->

# Memix privacy policy

**Effective date:** [DATE OF PUBLICATION]
**App:** Memix: Meme Video & Photo, for Android
**Who we are:** Memix is made by [OWNER'S LEGAL NAME OR TRADING NAME] ("we", "us"). Contact: [support@DOMAIN].

This policy explains what information Memix uses, what leaves your phone, and the choices you have. In short:

- **You don't need an account to make memes.** Memix asks you to sign in with Google only when you post a meme for others to see or share one as a template (section 2.1). We never ask for your phone number.
- **Your videos, photos and recordings stay on your phone.** Memix edits and exports everything on your device. We never upload your projects, videos, photos or recordings. The one exception is your choice: if you post a meme, we receive its picture and words; if you choose a photo to be seen by there, we receive that photo; if you share a sound with the community, we receive that sound, its name and its picture; if you share a meme as a template, we receive its picture without the words, or for a video only its recipe; if you share a sticker, we receive that sticker and its name (section 2.1).
- **We show ads and measure how the app is used.** We use Google services for ads, usage statistics, crash reports and app settings. Where the law requires it, we ask for your consent first.

## 1. What stays on your phone

Everything you make in Memix is stored only on your phone, in the app's private storage:

- your drafts (projects, including the captions you type), copies of the photos and videos you import, voice recordings, imported sounds, stickers and sticker packs;
- your settings, such as the language, the region you confirmed, and your privacy choices;
- copies of catalog content you downloaded (meme sounds, templates, posters), so they work offline.

When you export, Memix saves the finished video or picture to your phone's gallery (videos in the "Memix" folder). From there, other apps that you have allowed to read your photos and videos can see them, like any other file in your gallery.

**Picking media.** Memix uses Android's own photo picker or file picker. Memix only sees the items you pick; it does not ask for permission to read all your photos.

**Camera.** Memix asks for the camera only when you open its camera to record a clip. It records only between your two taps on the record button. The clip stays on your phone; one you don't use is deleted.

**Microphone.** Memix records only when you tap Record to add a voiceover or to film a clip, and only while you record. The recording stays on your phone. An Android phone also asks for the microphone before Auto captions; Memix then gives the phone the sound of your video, not what is said around you. The speech recognition of some phones may open the microphone by itself for a few seconds; Memix then stops it and uses nothing it heard, and it stays on your phone.

**Auto captions.** When you tap Write captions, your phone's own speech recognition (Apple's on iPhone, the one your phone comes with on Android) writes down what is said in your video. This happens on your phone: the sound is not sent to us, to Google or to Apple. The words are saved in your draft like captions you type.

**Translate.** When you translate the captions of a video, your phone's own translator (Google's ML Kit on Android, Apple's on iPhone) does it. This happens on your phone: the words are not sent to us, to Google or to Apple. A language may be downloaded from Google or Apple the first time you use it.

**Read aloud.** When you tap Read aloud on a text, a voice of your phone says it: from Google's text-to-speech app on your Android phone (in rare cases from the one you chose in your phone's settings), or from Apple on iPhone. Memix only uses voices that work without the internet and does not send the words anywhere. The voice is saved in your draft.

**Faces.** When you open the Face or the Light tool on a photo, turn on Eye contact for a video, blur a face, or pick a spot on a face, your phone works out where the face and its parts are, such as the eyes and the mouth. This happens on your phone and nothing about it is sent to us or to anyone else. If you change a face with the Face tool or put a light on a photo, the positions of the lines of the faces in it are saved in that draft, so you can change it again; with Eye contact, so are the positions of one person's eyes in the part of the video that was looked through. They go when you delete the draft. Memix does not work out who a person is and does not compare faces.

**Notifications.** Memix asks once, when you first export a video, so it can show export progress.

**Your device backup.** Being signed in is not part of a backup. If your phone backs up app data to your Google account, Android may include some Memix data in that backup: your drafts (including captions, the lines of faces you changed or lit, and the positions of eyes you turned to the camera), the stickers and sticker packs you made, your settings and your privacy choices. The copies of your imported photos, videos and voice recordings, and the sounds you downloaded or imported, are excluded. This backup belongs to your Google account; we can't see it.

## 2. What leaves your phone

### 2.1 Things you send us on purpose

Memix uses a catalog database (run for us by Supabase, our service provider) for the meme sounds, templates and sticker packs.

- **Browsing the catalog.** To show the right lists, the app sends the region you confirmed (a country code, or "global") and the list you are looking at. To show your favourites and recent sounds, it sends the catalog ids of those sounds.
- **Searching for sounds and templates.** When you search the sound library or the templates online, the words you type and your region are sent to our catalog database to run the search. They are not sent anywhere else, and they are not part of our usage statistics.
- **Browsing pictures on Google.** If you open the picture search (Browse memes on Google, or Find on Google), Memix shows Google's own page with the words you typed. What you do on that page goes to Google, not to us: Google's privacy policy applies, and Google may keep cookies for it on your phone, as in a browser. Memix looks at the page only when you tap "Use this picture", to find the picture that is open; it then downloads that picture straight from the site it is on, which sees your network address like any site you visit. We don't receive the picture, its address or your words. Links to other sites open in your phone's browser.
- **Reporting a sound.** If you report a sound, we receive the sound's catalog id, the reason you picked, and the note you typed, if any (up to 480 characters). The report carries no device id, no user id and no other identifier. Please don't include personal details in the note; the app reminds you of this. You can't read or delete a report from the app after sending it; we keep it only as long as we need it to review the sound [RETENTION, e.g. "and delete it within 12 months"].
- **Sharing a sound with the community.** Only if you tap "Share with everyone" on one of your own sounds, confirm that you may share it, and tap Send, we receive that sound, the name you gave it, the picture you see in the form (made from the name, a small square cut from a photo you picked, or one of our drawings), the app's language and the date. The app removes the tags in the sound file, such as title, artist, place and date. We receive no name, no account and no id of you or your phone. To stop misuse, we keep a scrambled form of your network address that only counts how many sounds came from one place that day; it is cleared after that day, when the next sound arrives. A person on our team listens to the sound. If we approve it, everyone who uses Memix can hear it, download it and use it in their memes, and nobody sees who sent it. If we don't, we delete the sound and the picture and keep only its name and a fingerprint of the file, so the same file isn't sent again. Don't share a sound or a picture with personal details, or with the voice or face of someone who didn't agree.
- **Signing in with Google.** Only before you post a meme or share a template. First Memix asks for your year of birth, which stays on your phone; if you are too young for these two features, it stops there. Then Google asks you which account to use, and we receive that account's name, email address, picture and Google's id for it. We keep them with our service provider Supabase. With each meme you post and each template you share, we keep a record: which account sent it, its email address, when, and a fingerprint of the content. We use this only to find out who sent something that is reported or breaks our rules or the law, to stop somebody who keeps doing that, and to answer your own questions about your account. Other people never see this name, email address or picture. We give them to nobody, unless the law makes us. Google learns that you signed in to Memix.
- **Your username and photo.** Where Memix shows memes from other people, you choose a username after signing in, and a photo if you want one. We receive both when you tap Save; the photo is cut to a small square and drawn new, so that it carries no place, camera or date information. We don't take them from your Google account. We look at both before others can see them; then everybody who sees a meme or comment of yours sees them next to it. Please don't use your real name, and no photo of somebody else or of a child. You can change them, remove the photo, or delete everything with your account.
- **Sharing a meme as a template.** Only if you tap "Share as a template" on one of your memes, confirm that you may share it, and tap Send, we receive the name you gave it, the words on it with their place and look, the app's language and the date. For a photo we also receive the picture, drawn new so that it carries no place, camera or date information. For a video we receive no part of your video and none of your own sounds: only how long the clips are, which sounds of our library and which effects you used. You are signed in for this, so we know which account sent it; the network address is handled as described for sounds. A person on our team looks at the template. If we approve it, everyone who uses Memix can use it in their memes, and they don't see who sent it. If we don't, we delete the pictures and keep only its name and words and a fingerprint, so the same one isn't sent again. Don't share a picture with personal details, or of someone who didn't agree.
- **Sharing a sticker.** Only if you pick one of your own stickers to share, confirm that you may share it, and tap Send, we receive that picture or animation, the name you gave it, the app's language and the date. Before it is sent, the app removes everything from the file that isn't the picture itself, such as place, camera, date and comments. We receive no name, no account and no id of you or your phone; the network address is handled as described for sounds. A person on our team looks at the sticker. If we approve it, everyone who uses Memix can use it in their memes, and nobody sees who sent it. If we don't, we delete it and keep only its name and a fingerprint of the file, so the same one isn't sent again. Don't share a picture with personal details, or of someone who didn't agree.
- **Sending a draft as a file.** This does not come to us. If you tap "Send as a file" on a draft, Memix makes one file of the whole draft, with the full videos, photos and sounds in it, and your phone's share sheet sends it where you choose. Whoever gets the file can open it. If your phone saved the place where a photo or video was taken inside it, that can be in the file too.
- **Searching the community's stickers.** The words you type are sent to our catalog database to run the search, and nowhere else.
- **Searching GIFs.** This one goes to another company, KLIPY: see section 2.3.
- **Posting memes, reacting and commenting.** Where Memix shows memes from other people, you can post a photo or video meme of yours. Only if you confirm that you may share it and tap Post, we receive the picture, drawn new so that it carries no place, camera or date information, the words on it, the picture without the words if you let others make their own version, for a video a small copy of the finished video with its sound, and one picture out of it, a made-up name such as "Sleepy Koala 42" (shown as long as you have no username), the app's language, your phone's country setting and the date. You are signed in for this, so we know which account posted it. Reacting and commenting need no account; when you comment while you are signed in and have a username, the comment carries it. When you react to a meme, we receive which one and which of the four reactions. When you comment, we receive which ready-made reply you picked or the words you wrote, with your username or made-up name, the language, the country setting and the date. When you report a meme, a comment, or somebody's username or photo, we receive which one and the reason. So that you can see and delete what you posted, your phone makes a random number and sends it along; we keep only a scrambled form of it. It is not your name, and it is used for nothing else. Everything you post or write from one phone also carries one public random number, so what you wrote before you signed in can be recognized as coming from the same person as your username. The network address is handled as described for sounds: a scrambled form of it counts how much comes from one place that day, and it is cleared after that day, when the next one of the same kind arrives. We look at every meme and every comment in your own words before others can see it; ready-made replies and reactions show at once. The person who made a meme can also delete comments under it. In My memes you can delete one meme, one comment or everything, at any time. Memes and comments you see from others are asked for with the app's language and your phone's country setting. The year of birth you type before your first reaction, comment, post or template stays on your phone.
- **Reporting a template or a sticker.** We receive its catalog id and the reason you picked. A report about a GIF goes to KLIPY.

Like any web server, the catalog service sees the network (IP) address of each request (unverified: how long the provider keeps request logs depends on its settings; [check the Supabase plan's log retention]).

Downloading sounds, templates and posters only fetches files; nothing of yours is sent with them.

### 2.2 Google services in the app

Memix uses these Google services. Each receives information directly from your phone under Google's own terms and privacy policy (https://policies.google.com/privacy).

| Service | What it is for | When it runs |
| --- | --- | --- |
| Firebase Analytics | Usage statistics: which tools and features are used, so we can improve the app | Only when allowed (see section 3) |
| Firebase Crashlytics | Crash reports, so we can fix bugs | Always |
| Firebase Remote Config | Settings we can change without an app update (for example where catalog files are stored, and how often ads appear) | Always, once per app start |
| Google AdMob | Ads after an export and the optional rewarded ad that removes the watermark | Only after the consent step, where one is required (section 3) |
| Google User Messaging Platform | Google's consent form for ads and usage statistics | Where Google says a consent form is required |
| ML Kit (Google Play services) | Removing the background of a photo | When you use it; the picture is processed on your phone |

**Usage statistics (Firebase Analytics).** When allowed, Memix sends events such as "a project was created", "a tool was used" or "an export finished", with simple values like the editor, the tool, the export resolution, or the catalog id of a sound or template. We never put the text you type, your file names, or your media into these events. We don't set a user id. Firebase adds its own identifiers and device information (unverified: the app instance id and the details Firebase collects by default, per Google's disclosure).

**Crash reports (Firebase Crashlytics).** When Memix crashes or hits an error, Crashlytics sends a report with technical details: the error and where it happened in the code, recent technical log lines from the app, the device model, the Android and app version, and a Firebase installation id (unverified: the full list per Google's Crashlytics disclosure). The app's log lines contain technical names and numbers, not your captions or search text. Crash reports stay on even when usage statistics are off, because we need them to keep the app working.

**App settings (Firebase Remote Config).** At every start the app fetches a few settings from Firebase. This uses a Firebase installation id (unverified, per Google's disclosure). It sends nothing that you made or typed.

**Ads (Google AdMob).** Ads appear only after an export (at most one in every few exports, never after your first one) and when you choose to watch a short ad to remove the watermark. There are no ads inside the editors or while an export runs. To serve and measure ads, Google uses your device's advertising ID, information about your device and the ads you see, and your network address (unverified: per Google's AdMob data disclosure). On Android 13 and newer, the ad SDK can also use Android's privacy-preserving ad features (ad ID, attribution and Topics through Android AdServices). Memix itself doesn't create any advertising identifier.

**Approximate location.** Memix never asks for or reads your device's location. Google's services may estimate your approximate location, such as your country or city, from your network address, for usage statistics and ads (unverified, per Google's disclosures). The region you confirm in Memix is a setting, sent only as described in section 2.1 and with the two region events of our usage statistics.

**Auto captions (your phone's speech recognition, Android).** The sound is processed on your phone and is not sent to Google or anyone else. A language may be downloaded from Google or the maker of your phone the first time you use it.

**Translate (ML Kit translation, Android).** The words are translated on your phone and are not sent to Google. A language is downloaded from Google the first time you use it. ML Kit may send Google technical performance and usage metrics about the feature (unverified: per Google's ML Kit disclosure).

**Photo background removal (ML Kit).** The picture is processed on your phone and is not sent to Google. The first time you use it, Google Play services downloads the model. ML Kit may send Google technical performance and usage metrics about the feature (unverified: per Google's ML Kit disclosure). Removing the background of people in a video uses a model built into the app and works entirely on your phone.

### 2.3 GIF search (KLIPY)

If the Stickers sheet has a GIFs tab, its stickers come from the service KLIPY (https://klipy.com). While you use that tab, your phone asks KLIPY directly and sends the words you type, the app's language and your phone's country setting. When you add a GIF to a meme, KLIPY learns which one it was and the words you found it with; when you report one, it learns which one and why. Like any web server it also sees your network (IP) address. We send no name and no id of you or your phone, and never your photos, videos or memes. KLIPY's own privacy policy applies to what it receives [LINK TO KLIPY'S PRIVACY POLICY]. If you don't open the GIFs tab, nothing is sent to KLIPY.

## 3. Your choices

**In the EEA, the UK and Switzerland.** Before Memix shows ads or collects usage statistics, Google's consent form asks for your choice. Usage statistics are turned on only if you allow the purposes they need (storing information on your device, measuring content performance, and improving services). If you decline, Memix still works, and the ads you see are limited and not personalized (unverified: limited-ads behaviour per Google). Crash reports and app settings (section 2.2) run before and regardless of your answer.

**In US states with privacy laws.** Google's form may show privacy choices for ads, and Memix also shows a "Share usage statistics" switch so you can turn usage statistics off.

**Everywhere else.** Usage statistics are on by default, and you can turn them off at any time with the "Share usage statistics" switch.

**Where to change your choices.** On the Home screen, open About (the "more" button):
- "Privacy choices" reopens Google's consent form, where it applies;
- "Share usage statistics" turns usage statistics on or off.
A change takes effect immediately for new information; it doesn't recall what was already sent.

**On iPhone: the tracking question.** The first time you open Memix on an iPhone, after any consent form and the region choice, iOS asks whether Memix may track you across other companies' apps and websites. Memix asks once, with no screen of its own before it. If you allow it, Google's ad service can use your iPhone's advertising identifier to show ads that fit you better. If you say no, or choose "Ask App Not to Track", Memix works exactly the same: you still see ads, but without that identifier, and nothing else changes. You can change your mind at any time in iOS Settings, Privacy & Security, Tracking, or from "Ad tracking" in About, which opens Memix's settings. Memix doesn't record which answer you gave.

**Advertising ID.** You can reset or delete your advertising ID, or opt out of personalized ads, in your phone's settings (usually Settings, Privacy, Ads). Memix can't change this setting.

## 4. Why we use your information (EEA and UK)

[TO CONFIRM IN THE LEGAL CHECK, owner decision 2]
- Usage statistics and personalized ads: your consent, which you can withdraw at any time (section 3).
- Crash reports and app settings: our legitimate interest in keeping the app working and secure.
- Catalog browsing, sound search, GIF search, reports and sharing a sound, a template or a sticker: to provide the feature you asked for.
- Your account and the record of what it sent: to provide the feature you asked for, and our legitimate interest in stopping misuse; where the law asks us to keep or give out such a record, that duty.

## 5. How long information is kept

- On your phone: until you delete it (section 6) or uninstall the app.
- Sound reports: [RETENTION].
- Sounds you shared: until we decide on them, and after that as long as they are in the library. For a sound we refused we keep its name and the fingerprint of the file.
- Memes you posted: until you delete them in My memes. The picture and the words then go from our database at once, and copies in the network that delivers pictures within hours. Of one we refused we keep the reason, the date and a fingerprint, not the picture or the words. If we stopped someone from posting, their scrambled number stays.
- Templates you shared: the same; for one we refused we keep its name, its words and a fingerprint.
- Your account, with your username and photo: until you delete it. What we refuse is deleted at once, and what you replace is deleted as soon as the new one shows. The record that you sent a meme goes when you delete the meme, and the rest of the record goes with your account. For something that was reported, hidden or refused it stays for 90 days longer, also when you delete your account.
- Usage statistics: kept by Firebase for [THE RETENTION SET IN THE FIREBASE CONSOLE, e.g. 2 or 14 months] (unverified).
- Crash reports: kept by Crashlytics for [THE PERIOD IN GOOGLE'S DISCLOSURE] (unverified).
- Ad data: kept by Google under its own policies.

## 6. Deleting your information

- **Everything on your phone:** uninstall Memix, or go to Android Settings, Apps, Memix, Storage, and clear storage. This also removes your privacy choices and resets the Firebase identifiers on that phone (unverified: Firebase identifiers are reset on uninstall or clear data, per Google).
- **One draft:** delete it in the Drafts tab.
- **Exported videos and pictures:** they are in your gallery; delete them there.
- **Your device backup:** manage it in your Google account settings.
- **Usage statistics and crash reports already sent:** Memix doesn't link them to you by name or account, so we can't find "your" data to delete it. Turning usage statistics off stops new events. If you have a question, write to us (section 9).
- **Sound reports:** they carry no identifier, so we can't find one person's reports. If you wrote personal details in a note by mistake, write to us with the date and the sound, and we will try to find and delete it.
- **Memes you posted:** delete them yourself in Memix: About, then My memes on Memix. Versions other people made of them stay. If you are in a meme someone else posted, report it with "This is me" and nobody sees it while we look at it, or write to us.
- **Your account:** in Memix, open About, then Your account, then Delete account. Or, without the app, write to [support@DOMAIN] from the email address of the account; we delete it within [NUMBER, e.g. 7] days. This deletes the account with its name, email address and picture, your username and photo, the memes it posted, the comments under your username and the templates we haven't decided on. A template that is already in the library stays, with nobody's name on it; write to us if you want it out. Reactions, and comments you wrote while you weren't signed in, aren't part of the account: delete them in My memes. What stays for 90 days is described in section 5. Deleting it here doesn't change your Google account.
- **A sound or a template you shared:** write to us with its name and we will take it out of the library. Copies that people already downloaded or used in a meme stay with them.

## 7. Children

Memix is meant for people aged 16 and older and is not directed at children. We don't knowingly collect information from anyone under 16. Before your first reaction, comment, post or shared template Memix asks for your year of birth. These open in the year you turn 17, and nobody younger is asked to sign in. The year stays on your phone, and we can't check it. If you believe somebody under 16 has used Memix in a way that sent us information, contact us and we will help delete what we can. [LEGAL CHECK, owner decision 2: ads are requested without a child-directed tag.]

## 8. Where information is processed

Google and our catalog provider may process information in countries other than yours, including the United States, under their own safeguards. [CATALOG REGION: the Supabase project's hosting region.]

## 9. Contact and changes

Questions or requests: [support@DOMAIN].
If we change this policy, we will update it on this page and change the effective date. If a change matters, we will also tell you in the app or in the store listing.
