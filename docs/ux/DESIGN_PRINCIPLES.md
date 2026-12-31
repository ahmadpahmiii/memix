# Design principles

31 Dec 2026 · **proposed, waiting for the owner** · comes from [UX_AUDIT.md](UX_AUDIT.md) and [COMPETITOR_BENCHMARK.md](COMPETITOR_BENCHMARK.md)

`docs/PRD.md` (product principles) and `docs/DESIGN_SYSTEM.md` (look) stay in charge. This file adds how the app should **behave**. Where it seems to disagree with them, they win and the difference goes to the owner.

## Product

1. **Meme first, everyday ready.** The meme path gets the best place and the fewest taps. An everyday edit must work without the user stepping around a meme habit.
2. **The saved file is the product.** Judge a feature by the file, not by the screen. What the user saw is what is saved: same shape, same picture, no surprise borders.
3. **Improve the tool that exists.** Before a new tool, ask whether a better default, a clearer word or a better place would do.
4. **Faster beats fuller.** Compare with how long a job takes, not with another app's list of tools.

## Navigation

5. **Show people their own work first.** Anyone with a draft sees it where they land.
6. **Fixed places.** The bottom bar keeps its five items. A switch or a country never swaps one for another.
7. **One action, one meaning.** The same symbol does the same thing everywhere. If it can't, add a word.
8. **Every way in ends in an editor, every way out keeps the work.**

## Components and words

9. **One job, one name,** in both editors and in messages. A message uses only words the user can see on that screen.
10. **Name tools by what people want to do** (Trim, Crop, Color), not by how the app is built (Canvas, Edit).
11. **A label has to work for the eye and for the ear.** An icon whose spoken name says more than its picture needs a word.
12. **One blue action per screen.** The step most people take next is the first thing under the result.
13. **No insider words:** license codes, codecs and file formats go into details, except a credit the license demands.

## Editing

14. **The first five tools carry the job.** At 360 dp only five show. A tool gets a place there because many people use it, and something else gives way.
15. **Defaults follow the material.** One photo or one clip on its own keeps its own shape and quality. Meme formats bring theirs when chosen.
16. **The preview tells the truth.** A tool that can freeze or falsify it stays hidden until it is repaired.
17. **Undo names what it undid; one gesture is one step.**
18. **Never a dead button.** Explain why it can't work and what to do.
19. **Dragging always has a button beside it.**
20. **Old drafts open and look the same.** A new default applies to new edits only.

## For the next feature

Answer these in the ticket before the spec:

- [ ] Which Memix job does it help, and who was seen struggling with it?
- [ ] Could a default, a word or an order fix it instead?
- [ ] How many taps from Home to the saved file, before and after?
- [ ] What leaves the first five tools if it goes in?
- [ ] Does the name match the other editor and all five languages?
- [ ] What does it do to a photo or clip with nothing else in the project?
- [ ] What happens to an old draft?
- [ ] Was the saved file opened and looked at?
- [ ] Does it work at 200% text and with a screen reader, by use and not by reading code?
- [ ] Which answer from the closed test would make us remove it?
