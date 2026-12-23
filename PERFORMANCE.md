# Performance

S13.1's budgets, and what has been measured. **None is shown to hold yet:** no reference device (D11) has been
measured, and the numbers below come from one desktop that was busy with other work (load average about 40 on 32
threads), with the Android emulator on the same machine. Take them as upper bounds.

The sample is 100,000 cards in 40 decks with 826,218 reviews.

| Budget | Android emulator, release build | Linux package |
|---|---|---|
| Cold start to Decks: 1.0 s Android, 1.5 s desktop | 0.59 to 0.96 s, median 0.81 (`am start -W`: the first frame, not yet the counts) | 2.6 to 2.8 s, once 5.8, until the window is there. **Over** |
| Cold start on iOS: 0.8 s | - | - |
| Memory on a phone: 250 MB | 57 MB after scrolling Browse and answering, 65 MB at most while importing it all | 280 to 300 MB |
| Browse's first page: 150 ms | 145 to 210 ms | 59 to 111 ms |
| A search keystroke: 100 ms | 57 to 180 ms | 43 to 132 ms |
| Answer until the next card is there | 15 ms | 3 ms |

The last three are from `spikes/database/RESULTS.md`, through the app's own queries.

Importing the sample's archive (40 MB) takes about 60 s on the emulator and 38 s on the desktop, exporting it 9 s
on the desktop.

Frame times are left out: the emulator draws with this machine's processor, which says nothing about a phone.

## Found

- **The Linux package carries a file of Java's own classes** (`shareClasses` in `apps/desktop/build.gradle.kts`, 13 MB).
  Started in turns with and without it, seven times each: median 2.7 s against 3.1 s.
- A file of Recto's classes as well (50 MB) was tried once and saved too little to be worth its size.
- The same app started from memory instead of the disk took 1.6 to 2 s. So on a busy machine much of the start is
  reading files, and the budget has to be judged on a quiet one.

## To do

- A mid-range phone and an iPhone about four years old, with frame times, and the desktop while it is quiet.
- A baseline profile of Recto's own. The Android build has the ones that Compose brings.
