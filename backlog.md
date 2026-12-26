# Beyond Anki — backlog

Status: **proposals, written on 2026-12-26. Nothing here is built, scheduled or approved.** Every story marked ◆ shows
something the design doesn't have, so it needs Sanjee's approval, screens included, before it is built.

`plan.md` says what 1.0 is and `backlog-sync.md` what comes next for sync. Neither changes. This file is about what
Flashdance could become once it is a good flashcard app: why someone would pick it over Anki, not how it catches up.

## 1. The idea

**Anki knows which cards you remember. Flashdance should know what you can understand, and help with the rest.**

A card in a language deck holds a sentence, somebody saying it, a picture and a meaning. Anki asks for it the same way
each time and stores one number, the grade. That leaves four things undone:

1. The same material could be asked in harder ways as you get better, above all by ear alone.
2. A wrong answer has a cause. The app sees only that it was wrong.
3. The words on the cards add up to something: texts and shows you could follow now. Nothing says so.
4. A sentence you meet in real life takes too many steps to become a card.

**Who it is for first: someone learning a language by listening and reading, with Japanese as the first test.** That is
how the owner uses it. What isn't about language (E18, E22) serves every deck.

### What already exists elsewhere

So that we don't call something new that isn't. Looked up on 2026-12-26.

| Idea | Who has it | What is left for Flashdance |
|---|---|---|
| New cards ordered by the words you know | [AnkiMorphs](https://mortii.github.io/anki-morphs), an Anki add-on | The same without setting up an add-on, on a phone too |
| How much of a show or book you'd understand | [Jiten](https://jiten.moe/guides/why-jiten), for its own library of titles | Any text of yours, offline, from your own reviews |
| Cards from subtitles | [mpvacious](https://github.com/Ajatt-Tools/mpvacious) and others, on top of Anki | One step, in the app that then asks the cards |
| Listening with the screen off | [Asked for](https://forums.ankiweb.net/t/add-option-to-listen-with-screen-off-background-playback/57641) in Anki's forum | Room for it. The reply there names a real danger: people would use it while driving (S19.1) |
| Cards written by AI from a PDF | [Many apps](https://www.remnote.com/blog/best-anki-alternatives) | Nothing. We don't compete there (§5) |

The gap is in having these together: offline, on every device, fed by one person's own reviews.

### Rules every story keeps

- **Offline, no account, no Flashdance server** (D3). What needs data ships it or fetches it once.
- **No review is lost, and no practice pretends to be a review.** Only an answer to a due card changes its schedule.
- **The usual session stays as it is.** Each addition can be ignored, and none adds a tap to an ordinary answer.
- **It works on cards people already have.** Nobody should have to rebuild a deck to gain from it.
- **It says what it doesn't know.** An estimate is shown as one.

## 2. What to build first

| Order | Story | Why now | Size |
|---|---|---|---|
| 1 | **S17.1 Listen first** | Uses sounds that are already on imported cards; no new data, no change to sync | M |
| 2 | **S19.1 Listening session** | The same sounds, in time that has no screen | L |
| 3 | **S18.1 Rescue a stubborn card** | The app already counts lapses, and then does nothing but mark the card in Browse | M |
| 4 | **S20.1 Words, tried out** | A spike. It decides whether E20 and most of E21 are possible at all | M |

The first three need no new data format. They can be tried within weeks and dropped without a trace. **Wait with all of
them until M5's two weeks of daily use are over**, or a problem in sync can't be told from one made here.

## 3. Epics and stories

Sizes as in `plan.md`: S up to half a day, M one to two days, L three to five. E16 is sync.

### E17 — One card, asked in more ways

*The bet:* people learn to recognise a card's look, not what it says. A changing question finds that out.
*Evidence:* mixed, and not from flashcards of sentences. Names practised on changing backgrounds were
[harder to recall during practice and remembered better two days later](https://people.tamu.edu/~stevesmith/SmithHandy2014.pdf)
(61 % against 43 %).

- **S17.1 Listen first** ◆ (M). For cards with a sound on the question side: the sound plays and the words stay hidden
  until a tap. At first a setting of the device beside "Play sounds"; an option of the deck would have to sync, and comes
  with S17.2. The tap shows the words, a second one the answer. A picture stays hidden with the words, as it
  often gives the meaning away. *Done when* cards can be studied this way on phone, tablet and desktop; a card without a
  sound, or whose file hasn't arrived, is shown as usual; and Undo and a restart in the middle of a card work.
- **S17.2 It gets harder as you get better** ◆ (M). A deck option that picks the form from the card's interval: words and
  sound while it is new, sound alone from about three weeks. A lapse goes one form back. *Done when* the same card on two
  devices gets the same form, and the grade buttons still show true intervals. *Needs* S17.1, S17.3 and a deck option that syncs.
- **S17.3 The log remembers how it was asked** (M). Each review says which form was shown and whether the words were
  needed. *Done when* older reviews read as "not known", and the simulation passes with a million runs. *This changes the
  sync format:* devices with an older Flashdance stop syncing until updated. **Bundle it with S18.2, so that this happens
  once.**
- **S17.4 The other way round** ◆ (M). For a card you know well, now and then: here is the meaning, say it. The answer
  is the card's front with its sound. It is practice and leaves the schedule alone. *Done when* it can be turned off for a
  deck, and no such question appears in the review log.

*Drop the epic if* after a month cards asked by ear are forgotten no less often later on, and studying feels worse.

### E18 — Why was it wrong?

*The bet:* a small share of cards takes a large share of the time, and repeating them harder isn't the cure. S18.4
measures the first half of that.

- **S18.1 Rescue a stubborn card** ◆ (M). When a card reaches the leech limit, a quiet line under the answer: "Forgotten 8
  times". It opens the card with its history and four ways out: rewrite it, make two of it, rest it for a month, or leave
  it. *Done when* each can be undone and the line comes once per limit, not at every answer. Resting needs a date that
  syncs, so the first version suspends the card and says so.
- **S18.2 "I mixed it up with…"** ◆ (M). After Again, one optional tap opens a short list of cards that look or read alike,
  with a search. The pair is kept and syncs. *Done when* ignoring it costs nothing, and a pair marked on two devices is
  one pair.
- **S18.3 Side by side** ◆ (M). Marked pairs are shown together, with what differs picked out, then asked in turn.
  Practice only. *Done when* a pair answered right three times is left alone.
  *A caution:* a [meta-analysis](https://pubmed.ncbi.nlm.nih.gov/31556629/) found that mixing kinds of material helps with
  pictures and **harms with words** (g = −0.39). So this compares two cards briefly and doesn't shuffle similar words into a
  session.
- **S18.4 Where the time goes** ◆ (S). In Statistics: the 20 cards that cost the most minutes this month, and what share of
  all study time that is. The review log has the time of each answer already. *Done when* the sum agrees with the log.
  **Do this one early if the bet is in doubt:** it shows whether the problem exists.

*Drop the epic if* S18.4 finds that the worst 20 cards take less than a tenth of the time.

### E19 — Learning without looking

*The bet:* a walk or the washing-up holds more minutes than anyone gives to flashcards.

- **S19.1 Listening session** ◆ (L). Plays the sentences of a deck one after another: sentence, a pause to think, the
  sentence again. It chooses cards learned lately and ones due soon. It goes on with the screen locked and is steered from
  the lock screen or headphones. *It is not a review, never asks for a grade and needs no hand or eye.* That is on purpose:
  the objection in Anki's forum was accidents while driving. *Done when* it plays for 30 minutes on a locked real iPhone
  and Android phone, gives way to a call and comes back, and leaves no trace in the schedule. On the desktop it plays while
  the window is hidden. *To find out first:* cards bring no recording of the meaning, so this is listening again, not
  being asked. Is that enough? Two weeks of use will tell.
- **S19.2 Say it after them** ◆ (M). On a card with a sound: record yourself, then hear the original and yourself in turn.
  No score, since a wrong score does harm. *Done when* the recording is gone with the card, never written to the
  collection or synced, and the microphone is asked for only at the first press.
- **S19.3 Heard often, never studied** ◆ (S). Statistics shows minutes listened beside cards reviewed, never added up
  into one number. *Needs* S19.1.

*Drop the epic if* the listening session isn't used in its second week.

### E20 — What you can understand

*The bet:* "you can read 82 % of this" says more than "1,240 mature cards", and tells you what to learn next.

- **S20.1 Words, tried out** (M). A spike in `spikes/words`: split the sentences of a real deck into dictionary words on
  all platforms. Measure how many are right in 200 sentences checked by hand, the speed on a phone, and what the dictionary
  adds to the download. First candidate: [sudachi-kmp](https://central.sonatype.com/artifact/io.github.eoinfogarty/sudachi-kmp),
  Apache 2.0 and for our platforms, but only at version 0.1.0. *Done when* `RESULTS.md` says go or no. Suggested limits:
  95 % right, under 100 MB. Languages with spaces between words need far less; the spike tries one as well.
- **S20.2 Your words** ◆ (L). A list of words with how well each is known, worked out from the cards they are on. It is
  derived, so it doesn't sync. A word can be marked as known without a card, and that does. *Done when* 10,000 cards are
  read in the background without disturbing study, and each word says which cards it rests on.
- **S20.3 Can I read this?** ◆ (M). Paste or share a text: the share of words you know, the unknown ones by how often they
  occur, and "learn these". *Done when* a chapter takes under two seconds on a phone, and the page says that it counts
  words and not grammar.
- **S20.4 The next new card is the one you're ready for** ◆ (M). A deck option for the order of new cards: fewest unknown
  words first. *Done when* the order is the same on every device, a deck built as a course keeps its own order unless asked,
  and the reason can be seen ("1 new word"). AnkiMorphs shows that people want this.
- **S20.5 Tap a word** ◆ (L). On an answered card, a word opens its reading, meaning and your other cards with it. The
  dictionary would be JMdict, which is [CC BY-SA 4.0](https://www.edrdg.org/edrdg/license.html): it has to be credited on
  a screen of its own, and its keepers ask for **regular updates of the data**. So it is a download that is renewed, not
  part of the app. *Done when* it works offline after that.

*Drop the epic if* S20.1 says no. It is the largest here and stands on that spike.

### E21 — From life to a card in one step

*The bet:* the best cards come from what you were just reading or watching, and most are never made.

- **S21.1 An inbox** ◆ (M). Share text or a picture to Flashdance from any app. It lands in an inbox without a question
  asked, and becomes a card later, on whichever device has a keyboard. *Done when* sharing takes under two seconds, works
  offline, and reaches the other devices. Nothing in the inbox is ever asked in a session. *To check:* what sharing needs
  from a free Apple account.
- **S21.2 A picture or recording by hand** (L). Already in `plan.md` §6. It is named here because S21.1 is worth little
  without it.
- **S21.3 An episode becomes a deck** ◆ (L). On the desktop: choose subtitles and the matching audio file, tick the lines
  you want, and get cards with the sentence and its sound. With E20, the lines with exactly one unknown word are ticked
  first. *Done when* a 24-minute episode takes under two minutes of work, and starts and ends can be moved. Only the
  person's own files; nothing is downloaded, and no copy protection is touched.
- **S21.4 Back to where it came from** ◆ (S). A card remembers its source, such as a page, or an episode with its minute,
  and shows it under the answer. *Done when* it is searchable and survives an archive.

*Drop the epic if* after a month more than half of the inbox was never made into cards.

### E22 — A plan that fits real life

*The bet:* people give up on spaced repetition because of the pile after a week off, not because of the algorithm.

- **S22.1 Ten minutes** ◆ (M). "Study all" offers 5, 10 or 20 minutes. The app picks what matters most, using how long your
  answers usually take, and ends at a good point. *Done when* 9 of 10 sessions in the simulation end within a minute of the
  time chosen, and what was left out is said plainly.
- **S22.2 Welcome back** ◆ (M). After days away: not "640 cards to study today" but a choice to spread them over one or two
  weeks, with no new cards until then. *Done when* the days it shows add up, the plan syncs, and no due date is falsified:
  it is a daily limit with an end, not a change to the schedule.
- **S22.3 What if?** ◆ (M). Beside the limit for new cards: "20 a day means about 25 minutes a day in March". *Done when* a
  forecast from the first half of a simulated year lands within a fifth of its second half.
- **S22.4 Ready by a day** ◆ (L). A deck gets a date, such as a trip or an exam. The app says how many new cards a day that
  takes, and says honestly when it can't be done. *Needs* S22.3.

*Drop the epic if* a real break is handled no better than with today's daily limits.

## 4. How we would know

Each bet is tried by the owner for the time it names, on real cards. What is counted stays on the device, as always, so the
measure is one person's use, their own review log and a line in a diary. That is weak evidence. It is enough to drop
something and not enough to claim in the README that it works.

Before each trial, write down the number that would mean "keep it".

## 5. What we leave alone

- **Catching up with Anki.** FSRS, Markdown, furigana, widgets and themes are good and are in `plan.md` §6. Of these,
  furigana and FSRS help the ideas here most. [On a large benchmark](https://expertium.github.io/Benchmark.html) FSRS-6
  predicts better than SM-2 for 99.6 % of people, though its author says that no comparison of the two is entirely fair.
- **Decks written by AI.** Many apps have it, making a card is part of learning it, and it needs a server or a key.
- **An AI tutor.** It could explain a sentence well. It would also send cards elsewhere, which breaks the promise in
  `docs/privacy.md`, unless a model on the device is good enough. Look again when one is on all five systems.
- **Streaks, points, leagues.** They reward opening the app. S22.2 is there because missing a day is normal.
- **A marketplace, shared decks, accounts.** They need a server, moderation and lawyers (D3).
- **Add-ons.** They can't be offered alike on iOS, and would freeze the inside of the app too early.

## 6. Questions for Sanjee

1. **Is "for language learners first" right?** Recommended: yes. It decides the order of everything above. If Flashdance
   should serve any subject equally, E18 and E22 come first and E20 goes.
2. **Is "Listen first" the right start?** Recommended: yes, as the smallest story that Anki users would notice.
3. **May a release stop older versions from syncing, once, for S17.3 and S18.2?** Recommended: yes, while all the
   devices are the owner's own.
4. **How large may the app become for E20?** Recommended: the app stays as it is, and language data is a download of up to
   100 MB.
5. **Who draws the screens?** Recommended: artboards for S17.1 first, since every later form builds on it.

## What this rests on

Read in the code on 2026-12-26: the review log holds the time each answer took; lapses are counted and a leech is only
marked in Browse; sounds and pictures belong to a side of the note; the iOS app may not play in the background yet.

Not tried: any of it. The sizes are guesses, L above all, and S20.1's candidate has not been run.
