# Using Flashdance

Flashdance shows you a card, you try to remember what is on its back, and you say how well it went. Cards you know
come back after days, then weeks, then months. Cards you forget come back in minutes.

It runs on Android phones and tablets, iPhones and iPads, Linux, macOS and Windows. It looks a little
different on each, and works the same.

| Phone | Desktop |
|---|---|
| ![Decks on a phone](../shared/ui/src/jvmTest/screenshots/phone/decks.png) | ![Decks on the desktop](../shared/ui/src/jvmTest/screenshots/desktop/decks.png) |

## Starting

With no decks yet, Decks offers three ways in:

- **New deck…** to write your own cards.
- **Import…** for an Anki deck (`.apkg`), a table (`.csv`, `.tsv`) or a Flashdance archive (`.flashdance`, or
  `.recto` from when the app was called Recto).
- **Sync with another device…** if you use Flashdance elsewhere.

## Studying

Press a deck, or **Study all**. Think of the answer, then press **Show answer** and one of four buttons. Each
says when the card will come back.

| Button | When |
|---|---|
| **Again** | You didn't know it. |
| **Hard** | You knew it, with trouble. |
| **Good** | You knew it. This is the usual one. |
| **Easy** | It was too easy to ask again soon. |

![A card with its answer](../shared/ui/src/jvmTest/screenshots/phone/answer.png)

**Undo** takes back the last answer, and most other things you do in Flashdance. **Suspend** puts a card away until
you unsuspend it in Browse. When only cards that you are still learning are left, Flashdance waits for them, or shows
them a little early.

Cards that came with pictures and sounds show and play them. Settings has "Play sounds" if you would rather
press the button yourself. On a muted phone, sounds play only when you press it.

### How the next day is chosen

- A **new** card is asked again after 1 minute and after 10 minutes. Then it comes back the next day.
- After that, **Good** multiplies the time between reviews by the card's *ease*. That starts at 250%, so a card
  comes back after about 1, 3, 8, 20 and 50 days.
- **Hard** lets the time grow only a little and lowers the ease. **Easy** makes both larger.
- **Again** in a review starts the card over in 10 minutes, with a fifth of the time it had, and lowers the ease.
- From 10 days on, Flashdance moves the day by up to 5%, so that cards learned together don't all return together.

Flashdance shows up to 20 new cards and 200 reviews a day. Change that in Settings, or for one deck with **Deck
options…**. A new day begins at 4 in the morning, so a late evening still counts as the same day.

## Adding cards

| Type | What you get |
|---|---|
| **Basic** | One card, front to back. |
| **Reversed** | Two cards, one in each direction. |
| **Cloze** | A sentence with gaps, one card for each. Write `[[` and `]]` around the words to hide. |

![Adding a card](../shared/ui/src/jvmTest/screenshots/phone/add-cloze.png)

The note is shown in grey under the answer. Tags are words, with spaces between them, to find cards by.

## Browse

Search looks in both sides, the note, the tags and the name of the deck. On the desktop, press a column's name to
sort by it; elsewhere, use the button beside the filters. To change several cards at once, hold one down and then
tap others, or use Shift and Ctrl with the mouse.

![Browse on the desktop](../shared/ui/src/jvmTest/screenshots/desktop/browse.png)

## Statistics

How much is due today and in the coming days, how many cards you know well, and the cards you forget most. Those are
often worth rewriting: say less on one card, or make two of it.

## Bringing cards from Anki

In Anki, choose File, Export, and an Anki deck package (`.apkg`). To bring your schedule, include the scheduling
information. In Flashdance, choose **Import…**. You see what the file has before anything is added.

- Words, pictures, sounds, tags and decks come along; so does the schedule, unless you choose "Start new".
- Layouts, colours and formulas don't. Neither do decks deeper than two levels, which become one name.
- If a deck has cards with the same words on both sides, Flashdance asks which field to show as the question.
- Importing the same deck again adds what is new, and doesn't make cards twice.

## Several devices

Flashdance syncs through a folder on a server of yours that speaks WebDAV, such as Nextcloud. There is no Flashdance account.

1. On the first device, open Settings, **Set up sync…**, and enter the address, your user name and a password. For
   Nextcloud the address looks like `https://your.server/remote.php/dav/files/your-name`. Make an *app password*
   in Nextcloud's security settings for this, so that you can take it back at any time.
2. Do the same on the next device. If both have cards, Flashdance asks what to do with them, and makes a backup first.

Flashdance syncs when you open it, now and then while it is open, and when you leave it. You can study without a
connection. If two devices changed the same card, the later change stays. No review is ever dropped.

On phones, pictures and sounds wait for Wi-Fi unless you turn on "Pictures and sounds on mobile data".

### If the synced copy is lost

Every device has all your cards and reviews, so nothing of yours is gone when the server breaks or its folder is
deleted. Flashdance then says that the synced copy is gone. To make a new one:

1. Leave the folder on the server empty. **Don't put an old copy of it back.** Devices don't send again what they
   have already sent, and reviews could be missing on some of them.
2. On every device, open Settings and choose **Disconnect**.
3. On the device you used last, choose **Set up sync…** and connect.
4. Connect the other devices, one after the other, and choose **Merge both** when asked.
5. Open Flashdance on each once more. All devices now show the same.

If an old copy was put back already, the same steps repair it, as long as the devices still have their cards.

An archive (**Export…**) holds all your cards, reviews, pictures and sounds. Keep one now and then on a machine other than
the server. Imported into an empty Flashdance, it gives you everything back.

## Backups, and moving to another device

Flashdance makes a backup on every day you use it, and before anything big. Settings, **Backups…** lists them and
restores one. They hold your cards and reviews, but not the pictures and sounds, which stay beside them.

Backups are on the same device. For a copy elsewhere, choose **Export…** and an archive. It holds everything, with
pictures and sounds if you like, and another Flashdance can import it.

On the desktop your cards are here:

| System | Folder |
|---|---|
| Linux | `~/.local/share/flashdance` |
| macOS | `~/Library/Application Support/Flashdance` |
| Windows | `%APPDATA%\Flashdance` |

## If you used Recto

Flashdance was called Recto until 2026-12-23.

**On Linux, macOS and Windows** your cards come along by themselves. Close Recto, then start Flashdance. The first
time, it copies your cards, pictures, sounds, backups, settings and the password for sync to its own folder, and
checks each copy. If something stops it, start it again and it goes on.

- Recto's folder stays as it was, in case you need it: `~/.local/share/recto` on Linux,
  `~/Library/Application Support/Recto` on macOS, `%APPDATA%\Recto` on Windows. The two take twice the room. Once
  you have seen that all your cards are in Flashdance, you can delete Recto and that folder yourself.
- This happens once. Cards you add in Recto afterwards stay there, unless both sync.
- If Flashdance already has cards of its own, it leaves both as they are. To bring Recto's cards as well, export an
  archive in Recto and import it in Flashdance.

**On Android, iPhone and iPad** Flashdance is a new app beside Recto, and the system lets neither see the other's
cards. Don't remove Recto yet: its cards go with it. Move them in one of two ways, look at them in Flashdance, and only
then remove Recto.

- *With a file:* in Recto, open Settings, choose **Export…** and an archive with pictures and sounds, and save it. In
  Flashdance choose **Import…** and that file. Your schedule and reviews come along. Set the daily reminder and sync again.
- *With sync:* if Recto syncs, wait until it says that it is up to date. Then set up sync in Flashdance with the same address.

Both can go on syncing with each other through the same folder. On the server that folder is still called `recto`,
so that they find it.

## Keys

On a Mac, use Command in place of Ctrl. Closing the window (Command+W) leaves Flashdance in the Dock, with a card you
haven't finished; Quit (Command+Q) ends it. Control+Command+F is the full screen.

| Where | Key | What it does |
|---|---|---|
| Everywhere | Ctrl+1, 2, 3, 4 | Decks, Browse, Statistics, Add card |
| | Ctrl+N | Add card |
| | Ctrl+F | Search |
| | Ctrl+Z | Undo |
| | Ctrl+comma | Settings |
| | Ctrl+plus, minus, 0 | Larger, smaller, usual size (desktop) |
| | Escape | Back |
| | Shift+F10, or the Menu key | The menu of a deck |
| Studying | Space or Enter | Show the answer, then Good |
| | 1, 2, 3, 4 | Again, Hard, Good, Easy |
| | R | Play the sound again |
| | E, S | Edit, suspend |
| Browse | Arrows, Page up and down, Home, End | Choose a card; with Shift, several |
| | Ctrl+A | Choose all |
| | Enter or E, S, Delete | Edit, suspend, delete |
| Adding and editing | Ctrl+Enter | Add or save |
| | Ctrl+Shift+C | Hide the chosen words |

## Installing on Linux

Unpack `flashdance-<version>-linux-x64.tar.gz` and run `./install.sh` in it. That installs Flashdance for you alone, in
`~/.local`; `sudo ./install.sh /usr/local` installs it for everybody. `./install.sh --remove` takes it away and leaves
your cards. For Debian, Ubuntu, Fedora and Arch there are packages. The
[README](../README.md#installing-it-on-a-desktop) says where to get everything.

## Installing on Windows

Open the `.msi`. It installs Flashdance for you alone. Or unpack the `.zip` anywhere and open `Flashdance.exe`; your cards
are not in that folder but in `%APPDATA%\Flashdance`, the same place for both. Removing Flashdance leaves your cards.
