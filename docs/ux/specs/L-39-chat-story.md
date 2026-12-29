# L-39 · Chat story

Owner, 28 Dec 2026: decision B of `docs/ux/research/2026-12-28-video-meme-features.md`. Copy is in the string resources, in all five languages. Screenshots: `docs/ux/reviews/L-39/`.

**Job:** "tell the joke as a chat", without placing and timing every bubble by hand.

**Done when:** six lines typed become a playing chat without placing one bubble by hand.

## Two ways in
- **Create → Tell a chat story:** a new video with our own backdrop (the dog and the cat who talk, looking up at the empty wall above them). The sheet opens at once. The backdrop is an ordinary photo clip: Replace puts a picture of your own there.
- **Chat** on the main bar, after Talk: the chat goes over the video, from the playhead.

## The sheet
- One field is one message and looks like the bubble it becomes: white on the left ("They say"), orange on the right ("You say").
- **Enter** starts the next message, on the other side. **A whole chat pasted** into a field becomes one message per line. **Add a message** does the same as Enter.
- The button beside a bubble sends it to the other side, for two messages in a row from the same person.
- An empty field is left out, so clearing a message removes it. At most 20 messages of 250 characters.
- **Pop sound with every message** is on.
- **Add chat** stays in sight above the keyboard. With nothing typed it puts you back in the field.

## What lands
1. Each message pops up under the one before and stays. When the screen is full (six messages, or no room), it empties and goes on at the top.
2. A message is alone as the newest for 0.7 s plus 0.05 s per letter, between 1.1 and 3.5 s. The last one stays 1.5 s longer.
3. It is one step: **Undo: Chat story**. The whole chat plays once, then the playhead is back at its start.

Everything is ordinary: captions with a box, and short sound clips. Tap a bubble to change its words, color, place or time.

**Change it afterwards:** the words stay in the sheet until you leave the editor. Opening Chat again shows **Update chat**, which makes the same chat again in its place (places changed by hand are lost). After leaving the editor the sheet starts empty; the bubbles are still captions.

## Rules
- A photo at the end of the video (and our backdrop) becomes as long as the chat.
- A video keeps its length. If the chat doesn't fit after the playhead, it starts earlier; in a video shorter than the chat it goes faster, and a line says so. If messages would come faster than 0.3 s, nothing lands and a line says why.
- Bubbles fill the part from 10% to 75% of the height, clear of what TikTok and Reels draw. A very long message is made smaller instead of cut.
- **Never a real messenger:** white and orange, no ticks, no clock, no name bar, no phone number. Nobody can take it for a real chat.

## Not in it
- Names or profile pictures, "typing…", pictures inside a bubble, a third person.
- Moving the whole chat at once.
- The photo editor.

## Accessibility
Each field says "Message 2, You say". The swap button says which message it moves. The landing is spoken: "Chat with 6 messages added at 0:03".

## Analytics
`tool_use` with tool `chat`, value = how many messages. `project_create` with source `chat` for the first way in. Never the words.

## Phone checks (nobody ran it on a phone)
1. Type six lines with Enter only: does the keyboard stay open and the new field scroll into view?
2. Paste a chat copied from a notes app.
3. Do the pops come exactly with the bubbles, in the preview and in the exported file?
4. Six bubbles at once: no stutter in the preview.
