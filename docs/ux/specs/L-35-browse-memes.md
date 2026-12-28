# L-35 · Browse memes on the web, inside Memix

Owner, 28 Dec 2026: "maybe we can add webview screen so user can browsing some meme template then download it to our editor meme app then user can edit the title or the others".

Before (L-28), "Find on Google" opened the phone's browser, and the person had to hold a picture, share or save it, and find the way back. Now the search is a screen in Memix, and one button brings the picture into the photo editor. Pictures: `docs/ux/reviews/L-35/`.

## The way there
- **Templates tab:** a button **Browse memes on Google** between the search box and the Photo/Video switch. It scrolls away with the search box. It opens the search for "meme template".
- **While searching:** the button is gone; **Find on Google** stands after the results, or as the main button when nothing fits, and searches the typed words plus "meme template".

## The screen
| Part | What |
| --- | --- |
| Top bar | "Find a picture" and the back arrow. Back (arrow, system back, swipe) first goes back in the page, then leaves. |
| Page | Google's picture search in the phone's own web view. Its own search box works. |
| Bar | One line of help and the primary button **Use this picture**. The bar hides while the keyboard is open. |

**Use this picture** takes the picture that is open in the page: the big one, not the small ones in the list. It becomes a new photo draft in the picture's own shape, and the photo editor opens with "Start with a look" (L-23), so the words come next. The editor replaces this screen: Back from there goes to Templates.

## What happens when
| State | Shown |
| --- | --- |
| Opening | "Opening Google…" over the page, which would be a white sheet |
| No picture open | "No picture is open yet. Tap one to make it big, then try again." |
| On its way | The button says "Getting the picture…" and takes no taps |
| No connection for the picture | "The picture didn't arrive. Check your connection and try again." |
| The site refuses, or it is no picture (or over 20 MB) | "This picture can't be used. Try another one." |
| Phone full | "Your phone is full. Free up some space and try again." |
| Page doesn't open, or the system stopped it | "Couldn't open Google" with **Try again**, which opens the page the person was on |
| The phone has no web view | The phone's browser opens instead, as before |

Messages stand in the place of the help line and are spoken by TalkBack and VoiceOver.

## Where the page may go
- **Only Google's search pages stay in Memix**: the search, its start page, the page of one picture and the cookie question. Any other page, Google's maps and mail included, opens in the phone's browser. Two reasons: the stores rate an app with a free web browser for adults, and a site full of ads or tricks never stands under our button. From the browser, a picture can still be shared to Memix (L-13).
- **SafeSearch on every search:** when the address of a search comes without it, Memix opens it again with it, in place of the first one; if Google keeps dropping it, the search opens in the phone's browser instead. (One gap: on an iPhone Memix doesn't see an address the page changes by itself without loading a new page.)
- Links to other apps do nothing. No downloads, no new windows, no access to files, camera, microphone or place, so Google's own camera and microphone buttons do nothing here. The page can't talk to the app: Memix asks it one question (which picture is open?) when the button is tapped.
- **No ads of ours** on this screen.
- **Pictures only, no videos.** Apple (rule 5.2.3) and Google Play don't allow an app that saves videos or music from other services. For a video, "Share to Memix" from the gallery stays the way.

## Whose picture it is
The line under the page says it: "It belongs to its maker, so check you may use it." Memix ships none of these pictures, lists none, and sends none anywhere: it is the person's own choice, like a picture from their gallery. A template shared with the community still needs the sharing statement and the owner's look (L-27).

## Analytics
`template_web_search {results}` when the screen opens (0 without words); `project_create` with source `web` when a picture became a draft. Never the words or an address. The share of `web` among photo projects says whether this is how people start.

## Phone check
**First of all, on Android and on an iPhone, the real Google page** (nobody has seen it in Memix: Google doesn't answer the computer this was built on):
1. Browse memes on Google → the pictures show. Tap one, tap **Use this picture**: the editor opens with that picture, sharp, not the small copy. Try five pictures from different sites, one tall and one very wide.
2. Tap the button with only the list open: "No picture is open yet."
3. Type another search in Google's own box; the bar hides with the keyboard and comes back.
4. Back closes the big picture, then leaves. Turn the phone: the same page is there again.
5. "Visit" on a picture opens the phone's browser.
6. Airplane mode: "Couldn't open Google", then Try again with a connection.
7. TalkBack reads the page, the help line and the button.
