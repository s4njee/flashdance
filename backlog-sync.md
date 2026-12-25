# Syncing with the Linux box — design and backlog

Status: **the owner approved this design on 2026-12-25, with Tailscale. S16.1 and S16.5 are built and tested on a
development machine (§6). Nothing is installed or switched on at home; that is asked for again first.**
It adds to `plan.md`: §3.7 says how sync works, §3.8 how pictures and sounds travel, and §4.6 what has been tested.

**In short:** the app needs no change to begin. A standard file server, Apache with WebDAV, runs in a small
container on the Linux box. Tailscale, a private network, gives it an `https` address that works at home and away,
with no port open to the internet. Six stories lead to two weeks of daily use. Everything after them is improvement.

## 1. Goal and situation

One person studies on an iPhone, a Mac and a Linux box at home. Cards, reviews, pictures and sounds should be the
same everywhere without anyone thinking about it.

What shapes the design:

- The Linux box also does heavy work and is sometimes off. Sync must take little from it and may never be needed
  for studying.
- The iPhone app is signed with a free Apple account. Its signature lasts seven days, then it has to be installed
  again. A synced copy means that a week's reviews don't live on the phone alone.
- The repository is public. No name, address or password of the real set-up may ever be written in it.

**What is there already.** Sync over WebDAV, on every platform (E11): changes are merged and no review is dropped;
each device holds the whole collection and works offline; pictures and sounds follow the words. It has been tested
against Apache 2.4 and Nextcloud 32, with a simulated fortnight and a million simulated runs. The password is in the
iPhone's Keychain.

**What is missing.**

- A server, and an address the iPhone accepts from anywhere.
- Any test on a real iPhone, above all of what iOS allows in the background.
- Two weeks of daily use, on which M5's exit waits.
- Messages that help when the private network is off. Today that only says "Can't reach the synced copy".

## 2. Which server

| | (a) Small WebDAV server | (b) Nextcloud | (c) A Flashdance sync server |
|---|---|---|---|
| Change to the app | None | None | A new protocol, on every platform |
| To run | One container, plain files | Web app, database, scheduled jobs, upgrades in order | One container, and our own code to keep safe |
| Memory | Small: about 10 MB, and what it keeps of files (S16.1) | The largest of the three | Small |
| What it adds | Nothing beyond sync | Files, calendar, a web interface | Instant updates; checks on the server |
| Tested with Flashdance | Apache: yes | Yes | Does not exist |

**Recommendation: (a), with Apache's `mod_dav`.** I looked for a reason in the code to choose (c) and found the
opposite:

- Sync asks four things of a storage: list, get, put without overwriting, and delete. All merging happens on the
  devices, so a server of our own would have nothing to decide.
- Files are never modified, and each name holds the id of the device that wrote it. Two devices can't damage each
  other's files.
- Decision D3 says that there is no Flashdance server.

(c) becomes worth a look only if other people are to share a server, or if changes must arrive within seconds.
(b) makes sense only if Nextcloud is wanted for other things; Flashdance can then move there.

**Why Apache and not a smaller server.** Flashdance tests at set-up that a server refuses to replace a file. It also
matters that a broken upload never looks finished. This is what the servers' current code does:

| Server | Refuses to replace a file | An upload appears only when whole |
|---|---|---|
| [Apache `mod_dav`](https://httpd.apache.org/docs/2.4/mod/mod_dav.html) 2.4.72 | Yes | [Yes](https://github.com/apache/httpd/blob/2.4.x/modules/dav/fs/repos.c): temporary file, then rename |
| [hacdias/webdav](https://github.com/hacdias/webdav) 6.0.0 | Yes, new this month | Not in that release |
| [dufs](https://github.com/sigoden/dufs/blob/main/CHANGELOG.md) 0.49.0 | Yes, new this month | No |
| [rclone](https://rclone.org/commands/rclone_serve_webdav/), [SFTPGo](https://github.com/drakkan/sftpgo), [Caddy's plugin](https://github.com/mholt/caddy-webdav) | No: they build on a [Go library](https://github.com/golang/net/blob/master/webdav/webdav.go) that ignores the condition | No, or only with an extra setting |

Flashdance would reject the last group at set-up. Apache is also the one it has been tested with. If two requests
arrive at the same instant Apache can accept both; that is known, and the file names make it harmless (§3.7).

## 3. Reaching it over https

The app takes only `https` addresses, follows no redirects and never skips a certificate check. iOS asks for a
certificate it trusts, too. That stays.

| | Tailscale | Own certificate authority | Public domain |
|---|---|---|---|
| At home / away | Yes / yes | Yes / only with a VPN as well | Yes / yes |
| Port open to the internet | None | None | Yes, or a tunnel through another company |
| On the iPhone | App, sign-in, VPN profile | Install a root certificate and turn on full trust | Nothing |
| Change to Flashdance | None | Yes | None |
| Certificate renewal | By itself | By itself or by hand, depending on the tool | By itself |
| Cost | Free for personal use | Free | A domain |

**Recommendation: Tailscale, with `tailscale serve`.**

- It gives the box a name ending in `.ts.net` and a
  [Let's Encrypt certificate](https://tailscale.com/docs/how-to/set-up-https-certificates). iOS already
  [trusts the issuer](https://support.apple.com/en-us/149945), and so do the Mac, Linux and Android apps.
- [Serve](https://tailscale.com/docs/features/tailscale-serve) is visible only inside the private network.
  *Funnel* is the public variant and stays off.
- Its [renewal](https://github.com/tailscale/tailscale/blob/main/feature/acme/refresh.go) runs hourly and again when
  a box comes back online, which suits one that is sometimes off. That matters more as certificates get
  [shorter lives](https://letsencrypt.org/2026/10/07/64-day-certs).
- [Free](https://tailscale.com/pricing) for personal use, with no limit on one's own devices.
- iOS can [connect it on demand](https://tailscale.com/docs/features/client/ios-vpn-on-demand).

Its drawbacks:

- It needs an account with an outside company. That company connects the devices; the traffic is encrypted between
  them.
- The box's name on that network goes into a **public certificate log**. It should be a neutral name, chosen before
  https is turned on.
- iOS runs [one VPN at a time](https://tailscale.com/docs/reference/faq/other-vpns). While another is on, sync
  waits.

**Why not an own certificate authority.** iOS allows it, once the root is
[fully trusted by hand](https://support.apple.com/en-us/102390). But the Mac and Linux apps use the list of
authorities that comes with their Java and not the system's, and Android apps ignore authorities added by the user
unless they opt in. All three would need changes, and a leaked root key could impersonate any site to the phone. It
would still work only at home.

**Why not a public domain.** With open ports, anyone can try the server's door.
[Let's Encrypt's DNS check](https://letsencrypt.org/docs/challenge-types/) avoids open ports, but then being away
needs a VPN again. A [Cloudflare
Tunnel](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/) opens no port, but
the traffic is decrypted at Cloudflare, cards and password included.

The way of a request, with Tailscale:

```
iPhone, Mac ──private network, https──▶ Tailscale on the Linux box ──this machine only──▶ Apache in a container ──▶ one folder
```

Flashdance on the Linux box uses the same `https` address, so that all devices are set up alike.

## 4. Running it

**Who gets in.**

- Two locks: only the owner's devices reach the port, by Tailscale's
  [access rules](https://tailscale.com/docs/features/access-control/grants), and Apache asks for a login.
  The rule that a new network starts with is checked, and replaced if it allows everything.
- **One login per device**, all for the same folder, each with a long random password. A lost phone is locked out by
  deleting its login and its Tailscale entry; the others go on. The app needs no change for this.
- Passwords are stored on the box only as bcrypt hashes, outside the repository.
- Apache doesn't limit wrong passwords. Behind the private network, with random passwords, that is acceptable; they
  are counted in the log. **It would not be acceptable on a public address.**

**What the container may do.** An ordinary user without extra rights; its own files read-only; one writable folder;
reachable only from the box itself. Only the modules WebDAV needs, and not HTTP/2, which had
[serious holes in 2026](https://httpd.apache.org/security/vulnerabilities_24.html). First limits: 128 MB of memory
and no swap, a low share of the processor, a cap on the size of one upload and on the log. They fit (S16.1).

**Storage.**

- Pictures and sounds are most of it: the Tae Kim deck brings 110 MB. A snapshot of 100,000 cards with a year of
  reviews should be somewhere near the 63 MB of a compressed backup.
- It doesn't grow without end. After 100 batches a snapshot is written, and batches that every device has are
  deleted. Pictures and sounds nobody uses go after 30 days.
- A device that never comes back holds up the tidying for 90 days, so it should be removed in Settings.
- To begin with: 5 GB, in a place where a full folder can't fill the system's disk.

**When something goes wrong.**

| What | What happens |
|---|---|
| The box is off or busy | Studying goes on. The app tries again after 30 seconds, then ever less often, up to an hour, and when it is opened |
| The box comes back | The container and Tailscale start by themselves; each device catches up |
| The folder is full | Apache says so and the app shows "There is no room left where you sync". Nothing is lost on the devices |
| Power goes during an upload | The half file never gets its real name; the device sends it again |
| The disk dies | Every device still has all its cards. Begin a new synced copy from them |

**Backup and restore.** Every device has the whole collection, so the folder on the server is not the original.

- What to keep is an **archive exported from the app**, once a week, on another machine than the box. The app's own
  backups name pictures and sounds but don't contain them; an archive does.
- **Don't put an old copy of the server's folder back.** A device doesn't send again what it has already sent, so another
  device can miss reviews; S16.5 showed it. Instead: empty the folder, connect the device with the latest cards, then
  connect the others and choose to merge. A device that connects sends everything it has. That also repairs a folder
  that was put back. The steps are in the user guide.

**Moving to another server.** Pause sync, copy the folder, then disconnect and connect each device with the new
address and merge. The app can't change an address in place. Nothing depends on this server's software.

**Updates.** Apache's version is pinned; a new one is tested with the sync tests, then exchanged. Security fixes
within a week. Tailscale is updated with the system.

**Watching it.** One command on the box says: is it running, when did each device last write, how large is the
folder, how much room is left, how long is the certificate valid, how many wrong passwords. No outside service.

## 5. Changes to the app

None is needed to begin. **Everything marked ◆ is visible, isn't in the design, and needs Sanjee's approval first.**

- ◆ **Messages that help.** Tell apart: the name isn't found ("Is Tailscale on?"), the server doesn't answer, wrong
  password, certificate expired, no WebDAV there, no room.
- ◆ **Set-up by QR code or link.** The Mac shows a code; the iPhone's camera opens Flashdance with address and user
  name filled in. The password is not in it, since a photo of the code would then be a key.
- ◆ **"Test connection"** in Settings, one line per step.
- **Certificates.** No change with Tailscale. No "trust anyway" button, ever.
- **Sync at a useful moment on the iPhone.** It syncs on opening, five seconds after a change, and on leaving, for
  which iOS gives about half a minute; after that iOS may start it once more when it likes. This is written, but has
  never run on a real iPhone. Whether it is enough is for the two weeks to show.
- **Mobile data.** Pictures and sounds wait for Wi-Fi. Whether iOS still reports mobile data as such when a VPN lies
  over it has to be tested on the phone.
- **After an old copy was restored:** the app could notice that its own files are missing and send them again.

## 6. Stories

Sizes as in `plan.md`: S up to half a day, M one to two days, L three to five.

### First: what two weeks of daily use need

- **S16.1 The server, tried out in private** (M). Configuration for the container under `tools/sync-server/`, with
  made-up names; a script that adds and removes a device's login; the status command of §4.
  *Done when* the WebDAV tests and the simulated fortnight pass against it; it stays within its memory limit while a
  collection with 110 MB of pictures and sounds goes up and comes down; and a full folder, a killed container and a
  wrong password give the messages of §4. *Tested* on a development machine, through a stand-in for `tailscale
  serve`. *Sanjee:* nothing.
  **Built on 2026-12-25**, in [`tools/sync-server/`](tools/sync-server/README.md), with an installer that says first
  what it will do, and an undo. Through `https` with HTTP/2 before it: the WebDAV tests pass, and so does the simulated
  fortnight, with 14 devices killed between steps and the server killed once as well. With 110 MB of made-up sounds up
  to it and down to two devices it took 124 MB of its 128 at most, nearly all of it files that Linux keeps in memory
  while there is room; Apache itself had 9. It never came to the limit. A full folder answers 507 and too large a file
  413, for both of which the app says that there is no room; a wrong password 401. *Found:* the small `alpine` image of
  httpd 2.4.72 crashes when a file is deleted, so the larger one is used.
  The first run of the CI job `sync-server`, on a real Linux, set the server up but made no login and hid why:
  `htpasswd` needs a place for a temporary file. Mended, and what goes wrong there is shown now. All steps of the job
  then passed in an Ubuntu 24.04 with its own systemd and Docker, in a container on the Mac.
  **Open:** the same in CI, on a real Linux.
- **S16.2 The private network** (S). A neutral name for the box, names and https on, Funnel off, access rules,
  connection on demand on the iPhone.
  *Done when* the iPhone opens a test page on the box over `https` without a warning, on Wi-Fi and on mobile data,
  and a check from outside finds no new open port. *Tested* by hand.
  *Sanjee:* creates the account, signs in on each device, allows the VPN on the iPhone. Needs a yes for installing
  it.
- **S16.3 The server on the Linux box** (S). S16.1's container, with one login per device.
  *Done when* it comes back by itself after a restart, only the private network reaches it, and the box's other work
  is not noticeably slower. *Tested* by hand and with the status command. *Sanjee:* a yes for installing it, and for
  the restart.
- **S16.4 The devices connected** (S). An archive first; then the device with the real cards, then the others.
  *Done when* cards, reviews, a picture and a sound have gone each way between iPhone, Mac and Linux box; a review
  given on the iPhone, which is then locked at once, reaches the Mac, on Wi-Fi and on mobile data (S11.10); and
  pictures wait for Wi-Fi with the VPN on. *Tested* by hand. *Sanjee:* types address and password on the iPhone and
  does its half of the test.
- **S16.5 Losing the server, on purpose** (S). With made-up cards: delete the folder and start again; put an old
  folder back and see what is missing; read an archive into an empty install.
  *Done when* each ends with every review on every device, and the steps are in the user guide. *Tested* with
  three desktop copies, automatically where possible. *Sanjee:* nothing.
  **Done on 2026-12-25**, as `LostServerTest`: three devices with real files and databases, which do what a person can do
  in Settings, in every `check` over a storage in memory and also against the server of S16.1. A deleted folder: each
  device says that the copy is gone, and after connecting again all have every review and sound. An old folder put back:
  a review was indeed missing on one device, and connecting again brought it. An archive read into an empty install was
  tested already (`ArchiveTest`, S12.1). **Not done:** the same by hand in the packaged app.
- **S16.6 Two weeks of daily use** (S of work, 14 days). The iPhone every day, the Mac or Linux box on some, at
  least one day with the box off, and two reinstalls of the iPhone app. A line a day: what was late, wrong or
  puzzling. *Done when* 14 days have passed, every device shows the same number of reviews and no review is missing.
  This closes that point of M5's exit. *Sanjee:* studies.

Order: S16.1, S16.5, S16.2, S16.3, S16.4, S16.6.

### Later, in this order

- **S16.7 Messages that help** ◆ (M). *Done when* each cause in §5 gives its own title and advice on every platform.
  *Tested* with a server that fails in each way, and by turning Tailscale off on an iPhone. *Sanjee:* approves the
  words.
- **S16.8 A restored server mends itself** (M). *Done when* the simulation, with old copies put back at random,
  still ends with every review on every device. *Tested* automatically. *Sanjee:* nothing.
- **S16.9 Better timing on the iPhone** (M). Only what the diary of S16.6 asks for. *Done when* the delays noted
  there are gone, on the real phone. *Tested* by hand. *Sanjee:* tries it for some days.
- **S16.10 Set-up by QR code or link** ◆ (M). *Done when* a new iPhone is connected by a scan and one pasted
  password, and a made-up or hostile link does nothing without being confirmed. *Tested* automatically for the
  links, by hand for the camera. *Sanjee:* approves the screens, scans once.
- **S16.11 "Test connection"** ◆ (S). *Done when* it names the first step that fails. *Tested* like S16.7.
  *Sanjee:* approves the screen.
- **S16.12 Changing the address in place** ◆ (S). *Done when* a move to another server needs no new merge.
  *Tested* automatically with two servers. *Sanjee:* approves the screen.

Not planned: a server of our own, a public address, and encryption of the stored files. The last (D13) is worth
taking up again if the server ever leaves the house.

## 7. Questions for Sanjee

1. ~~Is an account with Tailscale all right?~~ Yes, on 2026-12-25.
2. **May the server be installed on the Linux box** once S16.1 and S16.5 have passed: one container, 128 MB of
memory, 5 GB of disk? Recommended: yes, asked again on the day.
3. **Which devices take part?** Recommended: the iPhone, the Mac and the Linux box itself. The more that hold
everything, the safer.
4. **Where should the weekly archive go?** Recommended: on the Mac, with the last four kept.
5. **Which visible change first?** Recommended: the better messages (S16.7); the QR code saves typing only once per
device.
6. **Can Google Drive wait** until these two weeks are over? It is the other half of M5 and needs a Google project.
   Recommended: yes.

## What this rests on

Read in the code on 2026-12-25: what sync asks of a server, how the app checks addresses and certificates, tidying,
and what a device sends when it connects. Links were read the same day.

Not tried yet: anything on a real iPhone, and Tailscale with Flashdance.
Two smaller doubts, both for S16.4: whether iOS asks for access to the local network (it
[shouldn't for a
VPN](https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy)), and
background refresh with a free account (Apple's
[table](https://developer.apple.com/help/account/reference/supported-capabilities-ios/) allows background modes).
