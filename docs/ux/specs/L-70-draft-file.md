# L-70 · Draft as one file

Owner, 29 Dec 2026: every CapCut tool; CapCut keeps drafts in its cloud. Memix has no accounts and no server for them, so a draft becomes one file the user keeps wherever they like (`docs/pm/proposals/2026-12-29-paid-ai-tools.md`, option A). Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-70/`. The Drafts tab itself: `docs/ux/specs/P1-14-drafts.md`.

**Jobs:** "I get a new phone, my drafts must come along." "I started it, my friend finishes it." "My phone is full, but I want to keep this one."

**Done when:** a draft sent as a file opens on another phone with every clip, sound, word and look in its place, also from Android to iPhone.

## Sending
**Send as a file**, in a draft's menu, right before Delete.

1. Memix puts the draft and everything it uses into one file, "{name}.memix". When that takes more than 300 ms, a sheet says "Making the file", with a bar and Cancel.
2. The phone's own share sheet comes up. The user picks: Drive, Files, WhatsApp, Quick Share, AirDrop. Memix uploads nothing.

A draft without a name is called "Untitled video meme" or "Untitled photo meme" in the user's language. A clip whose video is gone stays gone: it says so on the other phone too.

## Opening
**Open file**, at the top of the Drafts tab, beside the title (with large text: under it). It is there with no drafts too, for the new phone.

1. The phone's file picker comes up.
2. "Opening the draft", with a bar and Cancel, when it takes more than 300 ms.
3. The draft opens in its editor, and it is in the list as a new draft of its own. Opening the file twice gives two drafts.

| State | What is said |
| --- | --- |
| Another kind of file, or one that arrived cut short | "This isn't a Memix draft, or a part of the file is missing." |
| From a newer Memix | "This draft was made with a newer Memix. Update Memix, then open the file again." |
| No space | The "Not enough space" sheet of Duplicate, which goes on by itself once there is room |
| Something else went wrong | "The file couldn't be made. Try again." or "The draft couldn't be opened. Try again." |
| No app to pick files with | "No app on this phone can pick files." |

## What is in the file
- The clips, photos, sounds and stickers as Memix keeps them (the whole imported video, not only the part that is shown), the project, the small picture for the list, and the color looks (.cube) the draft uses.
- **It is not locked.** Whoever has the file can open it and sees everything in it, also what was cut out of the video. Send it only to people you would send the video to. A photo or video can also hold the place where it was taken, as when it is sent on its own; Memix neither adds nor removes that. The address a clip had in the phone's gallery, which can hold a file name, is left out.
- The other phone's list of looks isn't changed: the draft has its colors, the look isn't offered for others.

## A file from a stranger
Anybody can make a file that ends in .memix, so nothing in it is trusted. It must be exactly as long as it says. Its files go only into the new draft's own folder, under plain names. A clip may only play a file that came along, never an address on the phone or on the web. Sizes and times no editor writes are refused. When anything is wrong, nothing stays on the phone.

## Known limits
- **Tapping a .memix file** in WhatsApp or Files doesn't open Memix. Save the file, then Open file. (Small follow-up if people try it.)
- Opening needs the file's size twice for a moment.
- Chats and mail limit how big a file may be; a draft with long videos is better sent through Drive or Quick Share.
- It is a copy, not a sync: changes on one phone don't reach the other.

## Accessibility
Send as a file is also a row action for screen readers, like the rest of the menu. The sheets and messages are the ones of Duplicate.

## Analytics
None, as for Duplicate. Never the name, size or place of a file.

## Phone checks (nobody ran it on a phone)
1. Send a video draft with a meme sound, a sticker and an imported look through WhatsApp or Drive to another phone, and open it there. Is everything in its place?
2. The same from Android to iPhone, and back.
3. A draft of about 1 GB: the bar moves, Cancel works, the phone stays usable.
4. On Android, does the share sheet offer Drive and "Save to device"? Which apps refuse the file?
5. Open a photo, and a .memix file whose download was stopped halfway: the message comes, nothing crashes.
