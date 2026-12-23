# Privacy

*This is a draft for the owner to check. It has no contact address yet.*

**Recto has no account and no server, and collects nothing about you.** It has no advertising, no analytics and no
crash reports.

## What stays on your device

Your cards, reviews, pictures, sounds and settings, and Recto's backups of them. On Android and iOS other apps
can't read them. Recto keeps them out of Android's cloud backup and out of the backups of an iPhone or iPad.

If you remove Recto from a phone, they go with it. Export an archive first if you want to keep them.

## What leaves it, and only if you ask

- **Sync.** If you set it up, Recto sends your cards, reviews, study settings, pictures and sounds, the name you give the
  device and the kind of system it runs to the WebDAV server you enter. They go to nobody else. The connection is
  encrypted. The files on the server are not encrypted by Recto, so whoever runs that server can read them. To
  delete them, disconnect your devices and delete the Recto folder on the server.
- **Export.** A file goes where you save it. An archive of the whole collection also holds the text of cards you
  have deleted; Recto says so before it writes one.

Your server's password is kept in the system's own safe place for passwords. If a Linux computer has none, it is in a
file that only you can read.

## What Recto asks for

| Permission | Why |
|---|---|
| Network | Sync. Nothing else in Recto uses it. |
| Notifications | The daily reminder, if you turn it on. |
| Start after a restart (Android) | So that the reminder still comes. |

## Decks from others

Pictures and sounds in a deck are only ever read from the file you import. A deck can't make Recto load anything from
the internet.
