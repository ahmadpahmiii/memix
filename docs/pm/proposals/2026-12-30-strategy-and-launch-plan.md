# Strategy review and launch plan

30 December 2026, at the owner's request. **Status: Approved by the owner on 30 December 2026, option A on all seven decisions** (`docs/pm/decision-log.md`). The tickets are scheduled in `docs/TICKETS.md`, and the changes of section 4 are made.

**What changed on the way:** the hub's comments and video memes (L-74, L-75; pull requests 23 and 24) were merged into `main` about ten minutes before the answer. So decision 1A now means: the code stays, the hub stays closed for the first release, no more hub code, and comments are looked at again after the gate of section 7. Indonesia is open on the live project for the owner's phone test; it has to be shut before anyone else gets a build. Sections 1 to 3 below are kept as they were written before the merge. Evidence for the market, the rules and the sounds: `docs/ux/research/2026-12-30-market-and-rules.md`.

**In one line:** Memix has enough features and no proof. Stop adding, run it on a phone, fill it with Indonesian sounds, and put it in front of 15 people who post memes every week.

## 1. Where Memix stands

| What we have | What we know about it |
| --- | --- |
| About 160,000 lines of Kotlin, two editors, 28 CapCut-style tools (L-43 to L-70) built on 29 December | **Compiles.** CI on `main` is green. CI builds the app; it doesn't run it |
| Nearly every ticket since Phase 1 is a "provisional accept" | **No run on a phone or emulator is on file.** The board names a separate QA session for Phases 1 and 2 (10 November), but no result came back to the repo. `docs/qa/bugs.md` is empty because nothing was reported, not because there are no bugs |
| Sound timing, "start with a look", "another like this" (L-24, L-23, L-26) | **Already built.** The research numbers were measured again and are right. No phone check is on file |
| Sounds | **10 of the 500** the PRD wants at launch. **None is Indonesian.** Trending and Local are empty |
| Templates | 37 of our own inside the app (29 photo, 8 video); 0 of 100 in the online catalog. The jokes have not been read by native speakers |
| Community sharing | **Switched on** in the live database for sounds, templates and stickers, before the policy pages and store forms exist. No store has the app, so nobody can reach it yet |
| Meme hub (L-73) | Live on the server, no country open. Free comments and video memes (L-74, L-75) are written in open pull request 23 and are also live on the server, closed |
| Users | None. No interviews, no timings, no numbers |

- **Biggest chance:** the fastest way to a meme whose sound lands on the right moment, in Indonesian taste. The leading meme maker splits photos, clips and sounds over three apps, and its video app's page doesn't mention sounds. The hard part is built.
- **Biggest market risk:** the one thing Memix says about itself, "the perfect sound", isn't there yet: ten sounds, none local. A person who opens the Sounds tab in the first minute sees that.
- **Biggest engineering risk:** about 100 tickets meet a real phone at the same time. One fault in the video engine can mean repairs in many of them, and no automatic check would notice an old draft that no longer opens.
- **Biggest legal and work risk:** one person has to approve everything strangers send, in an app for 13 and older, under Indonesian child-protection rules nobody has answered in writing. Each comment, video or shared sound adds to that every day.

## 2. Recommended strategy

**What Memix says at launch:** keep the PRD's line, "the fastest way to make a meme, photo or video, with the perfect sound". **"Discover, create, and remix memes" is where it goes, not what it is yet:** with ten sounds and no hub there is nothing to discover, and a store text must be true. It becomes the line when the hub has passed its first gate (section 7).

**Who it is for first:** people in Indonesia who post memes several times a week, on a meme page or their own TikTok, Reels or WhatsApp status.

| Group | For | Against |
| --- | --- | --- |
| **Regular meme posters, page admins (recommended)** | Make the same kind of meme again and again, so speed, "another like this" and sounds count; many exports each, which is what ads need; easy to find and ask | We don't know how many there are. A Memix mark on every post may put them off. Some make political spam |
| TikTok and Reels creators in general | Large | CapCut is theirs, and it wins on breadth |
| Group chat jokers | Very large, easy to please | Seldom make a second meme; the strongest free rival has 2,000 templates and no watermark. Good second group |

**What makes it different, in order:** (1) sound that lands by itself; (2) a meme in under a minute and the next one in seconds; (3) sounds and formats from here; (4) no ad before your file is saved. Remixing with a visible line back to the original comes later, with the hub.

| Build | Improve | Freeze | Later | Take out of the first release |
| --- | --- | --- | --- | --- |
| Only what section 5 lists | The path from picking a file to sharing it; sounds; the first minute | Every new editor tool, on both phones; hub code | Hub stage 1, then 2; more countries; iPhone; community sharing | Any tool that hasn't passed on a phone (hidden, not deleted); the picture search until a lawyer clears it; strong swearing in our own sounds |

### Your ideas, checked

| | Idea | Verdict |
| --- | --- | --- |
| A | A meme platform, not a social network or a CapCut copy | Right direction. But the 29 December decision ("all of CapCut's tools") pulled the other way. They are built; now hide what isn't proven |
| B | Indonesia first, page admins first | Yes, as a bet to test with P6-11 |
| C | Smart sound timing | **Already built.** In the code, offsets, peak, playhead and Zoom work together, and moving by hand stays possible. Missing: proof by ear, and a per-sound correction if the rule misses |
| D | Faster creation | Built: two-line photo meme 9 taps to 5, caption bar 7 to 4 (counted on paper). Nobody has been timed. No new shortcuts before that |
| E | Meme hub | Keep closed. Section 7 has the gate |
| F | Content | The weakest part of Memix and the best use of the next weeks |
| G | Ads only | Keep the rules; they are a selling point. But 5,000 daily users bring roughly $120 to $720 a month (arithmetic with weak ad prices), and need about 54,000 installs in 90 days. Exports per person is the number to raise |
| H | Quality | Can't be judged from code. First a phone, then small automatic checks |

## 3. Decisions for the owner

**Answered 30 December 2026: 1A, 2A, 3A, 4A, 5A, 6A, 7A.** The text below is the question as it was asked.

**1. The hub: comments and video, yes or no?**
Problem: today you gave two different answers. As quoted in [pull request 23](https://github.com/ahmadpahmiii/memix/pull/23), you asked for comments and all stages, merged. In this review you wrote "no free-text comments". This morning's decision 2A was "no free text" too.
Considerations: free comments between people from 13 up are the hardest part to moderate and the most likely to make Memix "social media" for the Indonesian rule. Merged but closed, they still add screens to test, and a privacy policy and store forms that must describe them.
- **A (recommended).** Don't merge it now. Put only its test list on `main`. The branch stays as it is. Comments are looked at again only after the hub's first gate. The server side may stay, with no country open.
- B. Merge it with everything closed, and leave comments out of the forms until they open.
- C. Take free comments out for good, keep reactions and ready-made replies.

**2. Stop new features, and hide what isn't proven?**
Problem: 28 tools were built in a day and none has a phone result. Testing them all before launch takes a long time.
Considerations: hiding costs one ticket (P6-14) and nothing is deleted. A tool comes back the day it passes.
- **A (recommended).** No new feature until the closed test has run. The first release shows the core tools, plus every other tool that passed on your phone.
- B. Test and repair everything first, then launch. Later, but complete.
- C. Launch with everything visible. Fast, and the first reviews will find the faults.

**3. Where to launch first?**
Problem: the PRD says anywhere in the world, with five countries for trending lists.
Considerations: one country means one set of sounds, one set of rules, one group of testers. It costs early downloads elsewhere. It is a setting in Play Console and can change any day.
- **A (recommended).** Indonesia first; other countries one by one when crashes and repeat use look good. All five languages stay in the app.
- B. The five countries together.
- C. The whole world, as in the PRD.

**4. How much content at launch?**
Problem: 500 sounds, 100 templates and 20 sticker packs were planned; 10 sounds are there, and each needs a license you approve.
Considerations: 100 good ones, 40 of them Indonesian, beat 500 general effects. Recording our own is the safest license and nobody else has them.
- **A (recommended).** Launch with 100 sounds (at least 40 Indonesian, 20 of them our own recordings) and the 37 built-in templates after a native check, plus 10 Indonesian ones. The 500 becomes a target for month 6.
- B. Keep 500 / 100 / 20 and move the launch until they are there.

**5. Community sharing in the first release?**
Problem: it is on. Google counts shared sounds, templates and stickers as users' content, with duties, even without the hub.
Considerations: off, the store forms are simpler, and you have nothing to approve each day. On, you may get content from users, but there are no users yet. Switching is one line in the database, no app update.
- **A (recommended).** Off before the closed test build; on again when P6-13's list is done.
- B. Leave it on, and finish the policy pages, forms and daily review before the closed test.

**6. A few automatic checks?**
Problem: on 7 October you decided on no automated tests. You now ask for automatic regression checks. Both can't be true.
Considerations: once testers have drafts, one bad change can make them unreadable, and nobody would see it before they do. The check code was already written and thrown away several times.
- **A (recommended).** One narrow exception: two checks in CI (old drafts open; edits and undo keep a draft valid). Everything else stays by hand.
- B. No exception; open old drafts by hand before every release.

**7. Two content risks with Google?**
Problem: Play's policy doesn't allow profanity, and you allowed strong swearing in sounds; and the picture search lets people take pictures from Google into Memix.
- **A (recommended).** No strong swearing in our own sounds, and the picture search hidden, for the first release.
- B. Keep both and answer the content rating honestly ("strong language").
- C. Keep swearing, hide only the picture search.

## 4. What clashes with the plan on file

**Applied on 30 December 2026.** This is the smallest change to each file.

| On file | This plan | Smallest change |
| --- | --- | --- |
| PRD: primary user "anywhere in the world" | Indonesia first | One sentence: "First market: Indonesia" |
| PRD: 5,000 DAU by month 3 is the north star | Keep as the goal, but steer by **people who export two or more memes a week** | One row in Metrics |
| PRD and P3-12b, P4-15b: 500 sounds, 100 templates, 20 packs at launch | 100 sounds, 47 templates | One sentence; the splits in section 5 |
| Decision 29 Dec: all of CapCut's tools | Freeze, hide the unproven | A decision log row |
| Decision 30 Dec: community sharing on | Off for the first release | A decision log row; one line of SQL by the owner |
| Decision 2A of 30 Dec (no free text) against pull request 23 | Overtaken: merged the same day. Hub closed for the first release | A decision log row |
| Decision 7 Oct and `CLAUDE.md`: no automated tests | Two checks | One line in `CLAUDE.md` |
| Dates: 7 Mar and 2 May, "move; new ones once the phone checks have started" | **Not changed here.** See section 6 | None yet |

## 5. The work: seven new tickets, three splits

IDs go on from P6-09. L-74 and L-75 are taken by pull request 23. Rows are in `docs/TICKETS.md` under Phase 6, approved. Existing tickets that only move up: **P6-04b, P6-05b** (needed before the closed test), **P5-08**, **P6-02b**.

### P0 · before the closed test

**P6-01a · First hour on a real phone** · QA · S · split from P6-01
- **Problem:** no phone result is on file, so every plan is a guess. If you did test Phases 1 and 2 on your Mac, put those results in first.
- **Outcome:** a bug list, and an answer to "is the core sound?".
- **Scope:** the 28 checks under "Do these first" in `docs/qa/2026-12-30-full-app-test-list.md`, on today's `main`, with the benchmark build (`installBenchmark`: the shrunk code people would get). **Core (18):** T-002, 019, 026, 050, 068, 079, 081, 084, 106, 134, 167, 184, 229, 232, 237, 241, 335, 342. **Extra (10):** T-097, 100, 123, 129, 140, 153, 189, 212, 223, 329. Not in scope: repairs, the other 410 checks, the hub.
- **Needs:** nothing. The list is on `main`, and so are L-74 and L-75.
- **Done when:** each of the 28 has pass or fail with phone, Android version and build; each fail is in `docs/qa/bugs.md` with a severity; three exported files have been checked with ffprobe (length, sound in time, size). **More than three crashes in the core: stop, repair, start again.** A failed extra goes on the hidden list of P6-14.
- **Owner:** yes, phone and Mac.

**P6-01b · The core works on two phones** · QA and engineering · L · split from P6-01
- **Problem:** Indonesia's phones are often not fast ones; our numbers come from desktops.
- **Outcome:** the core path is proven on a good and a modest phone.
- **Scope:** repair every critical and major bug from P6-01a; then all "Must" checks of the core (photo meme, video with sound, export, share, drafts, offline, app closed in the middle) on the owner's phone and on one with 3 to 4 GB of memory. Not in scope: "Should" and "Nice".
- **Needs:** P6-01a.
- **Done when:** no critical or major bug is open in the core; ten exports in a row work on both phones; leaving the app during an edit and during an export loses nothing on both; the numbers of P6-02b are written down for both. Estimate again after P6-01a.
- **Evidence:** PRD, Platform, performance and quality; the top risk on the status board.
- **Owner:** yes, a second phone (borrowed is fine).

**P6-04b, P6-05b · Domain, policy pages and store forms** · owner · already exist, moved up
- Google asks for the Data safety form on closed tracks too. They must describe the build that is uploaded: hub closed and, with 5A, sharing off. Before buying the domain: the name search for "Memix", still open in the PRD.

**P6-13 · Community sharing: off now, on by a list** · policy and backend · S
- **Problem:** sharing is on without published rules, forms or a written legal answer.
- **Outcome:** the first release has no users' content, and it is clear what turns it on.
- **Scope:** the PM writes `docs/pm/policy/community-gate.md`: the one line of SQL for off and for on, and the list for on (published rules and policy; forms sent again; written legal answer; who reviews and how fast; takedown and repeat-sender steps; Google's block rule against our Hide). The owner runs the line. The switch closes the shelves in the app and the server's intake together (read in the migrations and the live functions); the backend engineer confirms both. The old `upload-starters` function is deleted in the same step, the sharing and hub paragraphs come out of the published privacy policy and support page until they open, and the hub's test country is shut (`hub_posts.py shut ID`) when the owner's test is done. Not in scope: new code; the hub, which has its own gate.
- **Needs:** nothing (decision 5A is made). Off before anyone but the owner gets a build.
- **Done when:** a fresh install shows no Community shelf and no "Share with the community"; the app works normally; the file is in the repo.
- **Evidence:** the live database on 30 Dec (four community categories active); `play-forms.md` F9; Google's rule in the research file, section 2.
- **Owner:** yes. **Outside:** the legal answer, for "on" only.

**P6-12 · Indonesia: one file with the answers** · legal · M
- **Problem:** four rules may apply even with no hub: child protection (PP TUNAS), PSE registration, personal data, and Google's age groups. The board says the lawyer is done; the repo holds no answer.
- **Outcome:** a written yes, no or "do this" for each, before the public release.
- **Scope:** the PM writes `docs/pm/policy/indonesia.md` with the facts of the app (data, ages, what is off) and the questions of the research file, section 2. The owner sends it to a lawyer and brings the answers back; they go in without names or fees. Then: PSE registration, and the PP TUNAS self-check for the app **without** the hub. Not in scope: other countries; the hub (asked again at its gate).
- **Needs:** nothing; start now, because others set the pace.
- **Done when:** each question has an answer, a date and an action; the registration is done or shown not to be needed; the self-check is sent or shown not to be needed; F1 and F2 in `play-forms.md` are closed.
- **Owner:** yes. **Outside:** yes, an Indonesian lawyer. I assume a closed test of 15 people can start before the answers; ask that first. The public release can't.
- **Evidence:** research file, section 2; `play-forms.md` F1, F2, F9.

**P3-12b1 · The first 100 sounds, 40 of them Indonesian** · content · L · split from P3-12b
- **Problem:** ten sounds, none local. Viral sounds such as Vine Boom may not be shipped.
- **Outcome:** a new user in Indonesia finds a sound that feels like home in the first minute.
- **Scope:** at least 20 recorded by us (short spoken reactions, street and kitchen sounds, our own versions of common joke stings), at least 20 more Indonesian ones, and about 50 general effects under CC0 or CC-BY, through the existing intake script and its license rules; `trending` rows for Indonesia, picked by hand, so Trending and Local are not empty. Voices on recordings sign a short release. Not in scope: anything ripped, famous voices, other countries.
- **Needs:** P3-12a (built), `FREESOUND_API_KEY`. First step, decision 7A: `SWEARING_OK` in `scripts/media/intake_sounds.py` goes back to `False`, with its checklist words. Better after the first three P6-11 sessions, which ask for the sounds people miss.
- **Done when:** 100 sounds are live with every license field; the owner approved each batch; Trending and Local show at least 20 each for Indonesia; three Indonesians picked the 20 they like best.
- **Evidence:** the live database on 30 Dec (10 sounds, 0 `trending` rows); `content-intake` skill; Google's copyright rule in the research file.
- **Owner:** yes, recording, approval, key. **P3-12b2** is the rest up to 500, after launch, about 50 to 100 a month, led by what people search and miss.

**P6-14 · Hide a tool without an update** · engineering · M
- **Problem:** Of the features, Remote Config can switch off only read aloud and the interstitial (and GIFs, by leaving out their key). If another tool crashes after launch, the way out is a new release and Google's review.
- **Outcome:** any editor tool can be hidden within hours; the first release shows only what passed.
- **Scope:** one Remote Config text, `tools_off`, with `EditorTool` ids (plus one id for the picture search) separated by commas. Those tools vanish from the bars and groups on both editors. **A draft that already uses the tool still opens, plays and exports.** Unknown ids are ignored; empty or offline means the last known value, then the list built into the release. Both phones. Not in scope: percentages, a settings screen, removing code.
- **Needs:** P6-01a fills the first list. The picture search is on it from the start (decision 7A).
- **Done when:** with three ids set, those tools are gone in both editors after a restart, no group is empty, and a draft using one of them exports as before; with airplane mode the built-in list holds; `docs/runbooks/` says how to use it.
- **Evidence:** `PlatformServices.android.kt` (READ_ALOUD_ENABLED is the pattern), `Analytics.kt` (`EditorTool`), `docs/ux/specs/L-72-tool-bars-meme-first.md`.

**P6-11 · Five people, timed** · research · M
- **Problem:** audience, speed, timing and watermark are all guesses.
- **Outcome:** we know who comes back and where they get stuck.
- **Scope:** five Indonesians who post memes at least three times a week, 45 minutes each, on their own phone, installed through Play internal testing (the owner's first upload, P1-15). (1) They make their usual kind of meme with the app they use now, timed. (2) In Memix: a photo meme with two lines; a clip with a sound on the moment; another like it. Timed, no help. (3) Questions: which sounds they miss, how many memes a week, would they post with the Memix mark, what they pay for now. The designer writes the script; the owner runs it; notes without names go to `docs/ux/research/`. These people are also the first testers of P5-08. Not in scope: the hub, prices, surveys.
- **Needs:** P6-01a passed, so that we test the idea and not the crashes; P1-15's first upload.
- **Done when:** five sheets with times, stops and quotes; one page with what to change; a clear yes or no to each of: photo meme under 30 seconds (median), nobody moves the sound afterwards, at least three of five want to keep it.
- **Evidence:** research file, section 1 ("Not found"); `docs/ux/research/2026-12-27-how-people-make-memes.md`.
- **Owner:** yes, finds and meets them.

### P1 · before the public release

**P6-10 · Does the hit land by ear?** · research and QA · S
- **Problem:** the rule "half of the loudest peak" may be early or late for sounds that grow slowly.
- **Outcome:** keep the rule, or correct single sounds.
- **Scope:** on a phone, put each starter sound on a clear moment (a fall, a clap) without moving it; two people say early, right or late. Then drag it by hand and use Zoom: both must still work. Repeat for the P3-12b1 sounds. If two or more of the ten are off by more than a tenth of a second, the PM adds one S ticket: an optional `hit_ms` in the catalog that wins over the rule. Not in scope: new sound analysis.
- **Needs:** P6-01a (T-167, T-134 passed).
- **Done when:** the table is in `docs/qa/phase-6/`, with a decision.
- **Evidence:** research file, section 3; `AudioPeaks.kt` (`hitUs`), `SoundEdits.kt`, `MemeShortcutEdits.kt`. **Owner:** yes, the phone.

**P6-15 · Two automatic checks in CI** · engineering · M
- **Problem:** the draft format is at version 43. Nothing notices when a change makes an old draft unreadable.
- **Outcome:** testers' and users' drafts survive each update.
- **Scope:** (1) a saved draft for every format version that has reached a tester, starting with the closed test build, plus the full sample of `ProjectRoundTripCheck`: opens, saves and is the same; (2) a few hundred random edits with undo and redo leave a valid draft. They run on a plain JVM in the existing CI job. Not in scope: screens, pictures, engines, coverage goals.
- **Needs:** nothing (decision 6A is made).
- **Done when:** a branch that breaks a migration on purpose turns CI red; the job gets less than two minutes longer; the agent and skill files that say "no automated tests" name the exception, as `CLAUDE.md` does.
- **Evidence:** `ProjectJsonMigrator.kt`, `ProjectRoundTripCheck.kt`; `verifySqlDelightMigration` already does this for the database in CI. **Owner:** no.

**P6-16 · Know how a meme was made** · analytics · S
- **Problem:** `export_complete` doesn't say where the meme started, how long it took or whether it has a sound. These are the three things we bet on.
- **Outcome:** the closed test gives numbers for speed, sound and templates.
- **Scope:** three more values on `export_complete`: `source` (as in `project_create`), `sounds` (0, 1, 2, 3+), `edit_s` (seconds with the draft open, in steps). No new event, nothing personal; the PRD table, the data inventory and the forms are checked. Repeat use and time to the first export come from Firebase as it is. Not in scope: dashboards, tests of two versions.
- **Needs:** nothing. Best before the closed test build.
- **Done when:** DebugView shows the right values for a photo from a template, a clip with one sound, and "another like this".
- **Evidence:** `docs/qa/phase-5/analytics-audit.md`; PRD, Metrics. **Owner:** no.

**P4-15b1 · The built-in templates, checked, and ten from here** · content · M · split from P4-15b
- **Problem:** the jokes of the 37 templates were machine-written in five languages; none is a format people here use.
- **Outcome:** nothing embarrassing, and ten that feel local.
- **Scope:** an Indonesian and an English reader keep, fix or drop each of the 37; ten formats people here use, redrawn with our own characters. Not in scope: film stills, famous people, other people's characters; the other languages (P5-06b, before their country opens).
- **Needs:** nothing (decision 4A is made). **Done when:** each template has a verdict; the ten are in the app with their license fields. **P4-15b2** is the rest, after launch.
- **Evidence:** L-25 in `docs/TICKETS.md`; the live database (0 templates). **Owner:** yes, readers.

**P6-01c** · the remaining "Must" checks and the hidden tools, a group at a time. A tool leaves the hidden list when its checks pass. Runs on after launch; not a launch gate.

### P2 · no ticket
- `docs/pm/STATUS.md` should be one screen and is over 200 KB; that hides what is open. Move the history to `acceptance-log.md` at the next phase gate.

## 6. Order and dates

| When | What | Ends with |
| --- | --- | --- |
| **Before launch, critical** | P6-01a, then P6-01b · P6-12 and P6-04b started at once · P6-13 off · P6-05b · P6-14 · first P6-11 sessions · P3-12b1 · P6-16 | The core has no major bug; pages and forms are true; build to closed test (P5-08) |
| **Launch** | Closed test, 14 days in a row with 12 or more people · P6-10, P6-15, P4-15b1, P6-02b, P6-07b · Google's answer · P6-06 in Indonesia at 10%, 50%, 100% | 99.5% of users without a crash at each step |
| **First 30 days** | Repairs. 50 to 100 sounds. The watermark question with real numbers. **No new tools** | **Day 30: go on, change or stop**, with the numbers of section 8 |
| **Days 31 to 90** | Hidden tools that passed · country two · iPhone if repeat use is there · hub gate prepared (own memes, rules, review time) | Day 90: open the hub in one country, or not |
| **Later** | Hub stage 1, then 2; "made from" as a visible chain; challenges; more countries | Each stage passes its gate |

**Dates at risk.** The launch dates are not changed here; new ones come from the owner once P6-01a is done, as agreed on 29 December.
- 25 January for the closed test holds only if the first hour on a phone is in the first days of January, the core has no deep fault, and domain, pages and forms are ready by about 15 January.
- After that come 14 test days and usually up to 7 days for Google. So 25 January still allows 7 March, with about three weeks of slack for one failure. **Each week P6-01a is late takes a week of it.**
- Doing A on decisions 2, 4 and 5 is what makes this possible. With B on 2 or 4, 7 March isn't realistic.
- iPhone: 2 May needs the same phone checks a second time. I would let it follow the day-30 numbers.

## 7. The hub's gate

It stays closed for everyone but the owner's own test until every row is yes. Costs, stages and go-numbers: `docs/ux/research/2026-12-30-meme-hub.md`.

| Question | Today |
| --- | --- |
| **Law:** written answer on "is a meme feed social media", ages and proof of age, for the country that opens | No. The step is ticked on the board, the answer isn't in the repo |
| **Children:** a better age check than a typed year (store age signals); written steps for abuse material; named contact; published standards | No |
| **Checks before the owner looks:** nudity check on the phone, list of bad words, a rule on political spam | No |
| **People:** daily review with a stand-in for holidays. 1,000 daily users mean about 3 minutes a day, 10,000 about 33, 100,000 about 5.6 hours (estimates) | One person |
| **Report, hide, block, delete** tried on two phones | Built, not tried |
| **Privacy:** policy and forms describe it; pictures really gone after deletion, also on R2 | Drafts only |
| **Not empty:** 200 own memes before opening | 0 |
| **Demand:** Memix has people who make memes every week, about 1,000 a day | 0 |

Community sounds, templates and stickers have the same first, second and sixth rows, plus P6-13.

## 8. How we'll know

First guesses to argue about, **not benchmarks**. The closed test replaces them.

**Can be measured now, by hand**

| Number | How | First guess |
| --- | --- | --- |
| Core checks passed | P6-01a, P6-01b | 18 of 18 |
| Exports that work, out of ten in a row, two phones | P6-01b | 10 of 10 |
| Time from picking a photo to a two-line meme; time to the second one | P6-11 | Under 30 s; under 20 s |
| Sounds nobody had to move | P6-10, P6-11 | 9 of 10 |
| Indonesian sounds live; sounds with all license fields | Database | 40; all |

**Needs real users**

| Number | From | First guess |
| --- | --- | --- |
| **Guide number: people who export two or more memes in a week** | `export_complete` | 25% of the week's users |
| Started well: first export on the first day | `first_open`, `export_complete` | 50% |
| Speed: middle value of `edit_s`, photo and video | P6-16 | 60 s; 180 s |
| Exports that fail | `export_fail` / `export_start` | Under 2% |
| Back after 7 and 30 days | Firebase | 15% (PRD); 8% (what D1 35% and D7 15% would mean) |
| Memes with a sound; searches with no result | P6-16; `sound_search` | 50% of video memes; under 20% |
| Template opened, then exported | `project_create` with `source: template`, then `export_complete` | 30% |
| Watermark removed | `watermark_removed` | 10 to 20% of exports |
| Income per 1,000 exports | AdMob | None until it is measured |

**Only once the hub or sharing is on**

| Number | First guess |
| --- | --- |
| Viewers who start their own version | 5% (hub research) |
| Good posts a week | 70 to go on; under 20 after 8 weeks: stop |
| Time from a report to a decision | Under 24 hours; at once for children or nudity |
| Bad posts that were ever public | 0 |

**Day 30:** if fewer than 10% of the first week's users export again in week four, the answer isn't more features or a hub. Go back to P6-11 and ask why.

## 9. What we don't know

| Question | Why it matters | How to find out | What it decides |
| --- | --- | --- | --- |
| Do Indonesian meme posters feel the pain of timing a sound? | It is the whole bet | P6-11, part 1 | The headline in the store |
| Which sounds do they miss, and will they take ours in place of the viral ones? | We can't ship the viral ones | P6-11, part 3; searches with no result | What to record next |
| Does the Memix mark stop people who post often? | The best free rival has none | P6-11; watermark numbers of the closed test | Keep it, make it free for some, or drop it (owner) |
| Do the 28 tools work, and does anyone want them? | They cost repairs for years | P6-01c; `tool_use` | What stays hidden or goes |
| Are we PSE, and "likely used by children", with no hub? | Can block the app in Indonesia | P6-12 | Release in Indonesia, ages 13 to 15 |
| What do ads really pay in Indonesia? | Ads are the only income | Four weeks of AdMob | Whether ads alone are enough. No other income before that |

## 10. Stop doing

1. New editor tools, until day 30.
2. Comments, video memes, reactions, followers, messages: no more hub code before its gate.
3. Switching live things on before the policy that describes them is public.
4. Calling a ticket done because it compiles. "Provisional accept" is a loan; P6-01 is the bill.
5. Comparing with CapCut's list of tools. Compare with how long a meme takes.
6. Desk research about features. The next answers come from people and phones.
7. Work on iPhone beyond keeping it compiling, until Android has users who come back.
8. Counting content that isn't there. A store text names only what is live.
9. New income ideas (subscriptions, paid AI, creator money) before ads are measured.
10. More languages of polish before their country opens; keep them complete, don't pay for them yet.
