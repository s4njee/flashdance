# S1.5 Long lists

2026-12-21. **A paged `LazyColumn` is enough; smoothness on a phone is not shown yet.**

A table of 89,935 review cards from the 100,000-card sample, three columns and a sticky header,
drawn off-screen on the desktop at 1200 × 900 with software rendering, scrolling by script. The
machine was heavily loaded by other work (load average about 90 on 32 threads).

| | Median frame | 99th | Worst |
|---|---|---|---|
| Steady scroll, 3 rows a frame | 10.6 ms | 38 ms | 337 ms |
| Fling, 60 rows a frame | 5.3 ms | 242 ms | 344 ms |
| Jumps to anywhere | 2.3 ms | 160 ms | 160 ms |

25 MB of Java heap at the end: the list holds only the pages near the screen. The slowest frames are
too slow, but software drawing and the load make it impossible to say here whether the app would show
them. Measure again on a phone and in a real window, on a quiet machine, in S8.1 and S8.4.

- **Load pages from the visible range, with one loader** (`snapshotFlow` and `collectLatest`). The
  obvious way, each row asking for its page, sent dozens of equal queries per page and stopped
  responding in a fling.
- Rows need a fixed height so that far jumps and the scroll bar are exact.
- `scrollToItem` waits for the first layout; called before it, it never returns.

**Not checked:** keyboard selection in the table (S8.6), a real window, any phone.
