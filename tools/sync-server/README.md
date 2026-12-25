# The sync server

A small file server on a Linux box at home, through which Flashdance's devices share one collection. Why it looks
like this is in [`backlog-sync.md`](../../backlog-sync.md). **It has not run on a real box yet:** what has been tried
is at the end.

- `flashdance-sync` sets it up, looks after it and takes it away again.
- `httpd.conf` is the configuration of the server, Apache with WebDAV, which runs in a container.

## What the box needs

- A Linux with **systemd**. The script says what is missing and how Arch, Debian, Ubuntu and Fedora and their relatives
  install it, and installs nothing by itself. On others, install the same things their way.
- **Docker** or **Podman** (Docker is taken when both are there), `curl` and `mkfs.ext4`.
- 5 GB of room, taken as it fills up, and 128 MB of memory at most.

## Setting it up

Copy this folder to the box, for example by cloning the repository, and go into it.

1. See what would happen. This changes nothing, and needs no root:

   ```bash
   ./flashdance-sync plan
   ```

2. Do it:

   ```bash
   sudo ./flashdance-sync install --yes
   ```

3. Give the box its `https` address, reachable only from your own devices. With Tailscale installed and signed in, with
   a neutral machine name (it ends up in a public list of certificates) and HTTPS certificates turned on in its admin
   console:

   ```bash
   sudo tailscale serve --bg 8420
   ```

   `tailscale serve status` shows the address and must say "tailnet only". Never use `tailscale funnel` here: that is
   the public variant.

4. Make a login for each device. The password is shown once:

   ```bash
   sudo ./flashdance-sync add iphone
   ```

5. On the device, in Flashdance: Settings, **Set up sync…**, with the address, `iphone` and the password. Begin with
   the device that has your cards.

## Looking after it

| | |
|---|---|
| Is it well? | `sudo ./flashdance-sync status <name>.ts.net`: running, room left, each device's last visit, wrong logins, until when the certificate is valid. It ends with an error if something is wrong |
| A device is lost | `sudo ./flashdance-sync remove iphone`, take it out of Tailscale, and remove it in Flashdance's settings on another device |
| What does it say? | `journalctl -u flashdance-sync`: who asked for which file. No addresses, no passwords |
| A new version | Change `IMAGE` in the script, run the tests below, then change the same line in `/etc/systemd/system/flashdance-sync.service`; `sudo systemctl daemon-reload && sudo systemctl restart flashdance-sync` |
| The synced folder is lost or old | Don't put a copy back. See "If the synced copy is lost" in the [user guide](../../docs/user-guide.md) |

## Taking it away

`./flashdance-sync undo` says what it would do, and `sudo ./flashdance-sync undo --yes` does it. Service and mount go.
The disk with the synced files, the logins and the configuration are moved to `/var/lib/flashdance-sync-kept-<date>`,
and you delete them when you are sure. For Tailscale: `sudo tailscale serve reset`, which ends everything it serves.
Devices keep all their cards and say that they can't reach the synced copy.

## Settings

Set before `install`, for example `sudo FLASHDANCE_SYNC_SIZE=10G ./flashdance-sync install --yes`:
`FLASHDANCE_SYNC_SIZE` (5G), `FLASHDANCE_SYNC_MEMORY` (128m), `FLASHDANCE_SYNC_PORT` (8420).
`FLASHDANCE_SYNC_ROOT` (`/var/lib/flashdance-sync`), `FLASHDANCE_SYNC_UNITS` and the port must then be given to every
later command too.

## Why some things are as they are

- **Not the `alpine` image.** In httpd 2.4.72's, the server process crashes whenever a single file is deleted, which
  Flashdance does at set-up and when tidying. The larger image, on Debian, doesn't.
- **A disk in a file.** Neither Docker nor Podman limits the size of a folder. Without its disk the server doesn't
  start: an empty folder would look to the devices as if someone had deleted the synced copy.
- **`DavLockDB`** is there although nothing can be locked: without it, Apache 2.4.72 refuses every upload.
- **A light bcrypt.** The server checks the password with every request. The passwords are random and 20 characters
  long, so slowness adds nothing.

## Testing it

`test/serve.go` stands in for `tailscale serve`: `https` with HTTP/2 in front, and a certificate authority made for the
occasion. The CI job `sync-server` shows every step, from `install` to `undo`. With a server at hand:

```bash
./gradlew :shared:sync:jvmTest --tests "*WebDavServersTest*" --tests "*LostServerTest*" \
  -Pwebdav=<address>,<user>,<password> -Ptrust=<key store with the test's authority> [-Pmedia=<MB of sounds>]
```
