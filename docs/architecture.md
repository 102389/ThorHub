# ThorHub • Dual screen launcher architecture

Design proposal 01 · Independent Android app · December 2026

## The first minute

Open the launcher as an ordinary app. Pick a games folder. Use the D-pad to move through covers on the lower screen. Watch the upper screen follow the selection. Press A to launch a game. Return Home and find the cursor where you left it. Turn off either screen and keep navigating on the available one when Android permits it.

That complete loop is the first milestone. Build it from an empty Android Studio project. No fork, emulator dependency, custom firmware, permanent service, account or network connection is required for browsing. An installed emulator is required to run an emulated game.

## Decisions and assumptions

AYN lists Android 13 and two AMOLED touch displays. Use API 33 as the initial minimum for this Thor-specific build and the current stable Android SDK for compilation and targeting. Revisit the minimum before adding other devices. Read display modes at runtime. Physical screen order, Home routing and controller focus need verification on the target firmware. [1–5]

| Decision | Why it earns its place | When to reconsider |
|---|---|---|
| Kotlin, Compose, one process | Direct Android access, shared state and one artwork cache | Isolate a component if traces or reliability failures justify the added memory |
| Room over SQLite, local files for art | Home works with no network and never waits on folder traversal | Add full text search if indexed prefix search misses real needs |
| Two windows with one navigation owner | Selection and input remain consistent across displays | Use a separate companion activity only if in-game visibility is needed and verified |
| Platform UI renderer | Android handles frame scheduling and input | Try custom shaders only for a measured visual need |
| Kotlin first, optional Rust library | No native toolchain, bridge or ABI packaging in the first release | A CPU-bound operation must pass the benchmark in section 6 |

## 1. Code ownership

Start with one Gradle app module, one benchmark module and these packages. Use constructor injection and one application-owned container. Keep Android objects out of the state transition functions. Extract Gradle libraries when the interfaces stabilize.

| Package | Owns | Does not own |
|---|---|---|
| app | Home activity, setup, Android role request, Settings escape route | Scanning |
| displays | Display discovery, role preferences, window attachment, single-screen fallback | Selection |
| navigation | Input actions, focus, selected game ID, scroll anchor, launch token | Bitmaps or Android views |
| ui | Grid, details, dialogs, accessibility and visual effects | Disk access |
| library | Room tables, projections, paging, search, favorites | Storage traversal |
| storage | Folder permissions, enumeration, scan staging and reconciliation | Launch policy |
| players | Typed launch profiles, package checks, URI grants and dispatch | Emulator internals |
| art | Thumbnails, cache limits, cancellation and optional downloads | Game identity |
| metrics | Trace markers, benchmark fixtures and aggregate counters | Personal file paths |

Keep the app shell responsible for wiring. UI sends actions to a pure Kotlin reducer that turns current state plus action into new state and optional one-time work. Repositories return data streams. Only the app shell performs platform effects. Never put a launch command in replayed state.

## 2. One selection, two windows

Use a HomeActivity on the default display. Register DisplayManager.DisplayListener while active. Enumerate displays again after resume and every topology change. Let the user identify the physical top and bottom once and swap their roles. Persist preferences, never a numeric display ID as permanent identity. If an external display appears, ask before assigning private library art to it. [2–5]

1. With a suitable second display, attach a Presentation using its display context. Provide Compose lifecycle and saved-state owners for the window. Bind the same activity-scoped ViewModel to both surfaces. Test touch focus and D-pad dispatch immediately.
2. If the presentation cannot host reliable interactive input, keep it read-only and put controls on the activity. Prototype an explicit, non-exported secondary activity if interactive controls must be on the other screen. Share process state across activities, with one active input owner.
3. On removal, invalid display or denied placement, dispose the old window and cancel its image jobs. Keep the selected ID. Rebuild a single layout containing the grid and details. Handle a disconnect between lookup and window creation.
4. During gameplay, release both launcher surfaces by default. A Presentation is tied to its host. A persistent in-game dashboard is a separate experiment requiring a visible companion activity and device testing. Do not assume an app can force another app onto a chosen screen.

| Event | Immediate work | Deferred work |
|---|---|---|
| Direction input | Move selection and highlight | Cancel old preview and request latest cover |
| Touch on a tile | Update the same selection | Load details only if still selected |
| Confirm | Capture game ID and set one launch token | Resolve and dispatch once |
| Display removed | Reset input owner and preserve selection | Attach surviving layout |
| Home returns | Clear launch token and restore anchor | Recheck stale grants and packages |
| Process recreated | Restore stable IDs and read local rows | Rebuild windows and never repeat the launch |

Normalize D-pad keys, joystick hats, analog axes and touch into common actions. Suppress duplicate hat and key navigation from one device. Use a dead zone with hysteresis and time-based repeat. Stop repeating on focus loss. Only the focused input owner accepts controller events. A held A button must never launch twice. Keep Start, Back and confirm mappings configurable. [6]

## 3. Library and storage

Request a folder with ACTION_OPEN_DOCUMENT_TREE. Persist only the granted read permission. Allow multiple roots on internal storage and removable cards. Display cached rows as unavailable if a grant expires. Offer reconnect and explicit forget separately. Never delete game files. [7–8]

- Home reads a small projection of game ID, display name, platform and thumbnail key. Keep descriptions, session history and raw artwork out of grid rows. Read preferences from DataStore. Keep favorites, custom titles and player overrides keyed by stable local IDs.
- Use DocumentsContract through ContentResolver on an I/O dispatcher. Request child ID, display name, MIME type, size and modified time in one query per directory. Close cursors promptly. Avoid per-file metadata calls. Treat document IDs as opaque and timestamps as optional.
- Serialize scans initially. Walk directories iteratively with a visited set. Batch writes into staging. Pass cancellation to provider queries. Exclude unrelated extensions before opening files. For playlists and disc sets, preserve the original entry point. Never read entire ROMs on startup.
- A partial, loading, failed, canceled or disconnected enumeration cannot mark old entries missing. Publish a complete scan in one transaction. Guard publication with a generation token so superseded scans cannot commit. Verify suspicious empty results before publishing. Clear abandoned staging on restart.
- Match by root plus document ID. Reuse the existing row on reappearance. If a move changes the ID, offer relinking. File size alone is insufficient evidence for merging. Reuse unchanged thumbnails. An incremental update may still require listing the whole tree.
- Use Room and Paging for large grids. Start at 48 rows per page, prefetch one visible row, then tune. Use stable keys and deterministic tie breaking. Keep scan progress outside the observed game table. Support reverse paging and re-anchor by game ID when sorting changes. [9]

### Tested SQLite prototype

This is a reduced SQL model for testing identity and paging. Production adds scan generation, root state, display names and art references. The prototype assumes exactly one writer and clears staging before each scan. Use a separate first-page query without a cursor. Bind each root parameter to the same current root during publication.

```sql
CREATE TABLE game(
 id INTEGER PRIMARY KEY, root INTEGER NOT NULL, doc TEXT NOT NULL,
 platform TEXT NOT NULL, sort_key TEXT NOT NULL, missing INTEGER NOT NULL DEFAULT 0,
 UNIQUE(root,doc)
);
CREATE INDEX browse ON game(platform,missing,sort_key,id);
CREATE TABLE stage(root INTEGER,doc TEXT,platform TEXT,sort_key TEXT,PRIMARY KEY(root,doc));
CREATE TABLE favorite(game_id INTEGER PRIMARY KEY REFERENCES game(id));

-- Browse after a cursor
SELECT id,sort_key FROM game WHERE platform=? AND missing=0
 AND (sort_key,id) > (?,?) ORDER BY sort_key,id LIMIT 48;

-- Publish together after successful enumeration
INSERT INTO game(root,doc,platform,sort_key)
 SELECT root,doc,platform,sort_key FROM stage WHERE root=?
 ON CONFLICT(root,doc) DO UPDATE SET platform=excluded.platform,
 sort_key=excluded.sort_key,missing=0
 WHERE game.missing<>0 OR game.platform<>excluded.platform OR game.sort_key<>excluded.sort_key;
UPDATE game SET missing=1 WHERE root=? AND missing=0
 AND NOT EXISTS(SELECT 1 FROM stage s WHERE s.root=game.root AND s.doc=game.doc);
```

Host verification used SQLite 3.55.0 in memory with 10,000 synthetic entries and five identical sort keys per group. A canceled scan staged 500 rows without publication. Forward paging returned 10,000 unique IDs. Removing a favorited document from a completed scan marked it missing. Reintroducing it restored the same favorite. EXPLAIN QUERY PLAN reported a covering index search for the page query. This checks SQL semantics only. Verify the query plan, migrations and transaction duration again on Android.

## 4. Launching other apps

Offer Android Home as an opt-in role after the ordinary app passes return and recovery tests. Declare MAIN, HOME and DEFAULT for the Home entry. Keep a normal app entry and a route to Android Home settings. A broken theme must fall back to built-in visuals. [10–12]

Each supported player gets a versioned profile containing a package, optional exported activity, action, file URI convention, qualified extra types, supported file types and display policy. Profiles are data, with a fixed allowlist of operations. No shell commands, downloaded code or arbitrary intent forwarding.

1. Resolve the game override, then platform default, then a chooser. Query supported apps with scoped manifest visibility declarations.
2. Verify that the game is accessible and that the target accepts its documented launch format. Use a content URI and temporary read access where supported. Some players require separate folder setup. Never assume a filesystem path can be derived from a document URI.
3. Check the requested display with isActivityStartAllowedOnDisplay where applicable. Use ActivityOptions.setLaunchDisplayId only for eligible launches. Offer the default display if placement fails. Test existing tasks separately from cold launches.
4. Catch missing activities and permission errors, restore focus and show a specific fix. Record a dispatch as an attempt. Accurate gameplay duration requires separate evidence. Multi-window apps can remain resumed simultaneously. [13]

## 5. Smooth scrolling and battery use

Share one Coil ImageLoader across windows. Start with a decoded-image budget of the smaller of 32 MiB or one eighth of the app heap. Measure actual process memory including graphics. A 1920 × 1080 ARGB image occupies about 7.9 MiB before overhead. A 240 × 240 tile occupies about 225 KiB. Decode to actual target size. Cache small thumbnails separately from detail art. [14–15]

- Show the selected title immediately. During fast scrolling, delay high-resolution art by an initial 100 ms. Cancel superseded work and check the selection ID before publishing. Never delay the cursor.
- Isolate highlight animation from grid layout. Use stable keys and content types. Animate scale and alpha in the drawing layer. Avoid live full-screen blur, continuous wallpaper loops and duplicate rendering of the same grid.
- Limit background decoding to two concurrent jobs initially. Pause optional indexing and downloads during gameplay. Use unique WorkManager jobs only for durable optional sync, with network and battery constraints. No periodic wakeups for an offline library. [16]
- On memory pressure discard speculative art first. When hidden, stop animation clocks, preview playback and polling. Restore from small saved state after process death.

## 6. When Rust pays for itself

Keep a narrow optional interface for parsing a batch of metadata records from already accessible bytes. Kotlin owns storage grants, file access, cancellation and database writes. Implement the first parser in Kotlin. Rust can later provide a native library behind the same interface using the Android NDK and JNI. Never cross JNI per frame or per grid tile. [17–18]

Decision rule for this project: measure release builds with identical inputs. Prototype Rust only if CPU work accounts for at least 20% of the slow user operation. Require at least 15% improvement in total elapsed time across repeated runs, matching results and no material regression in peak memory, battery or startup. Include data copying and native library loading. If parsing accounts for 10% of a scan, even eliminating it saves at most 10%. Optimize storage calls first in that case.

## 7. Release gates

These are provisional engineering targets. No Thor timing, battery or RAM measurements have been collected.

| Scenario | Initial acceptance test |
|---|---|
| Cold opening with 10,000 cached games | Over 30 starts, p95 time to usable grid below 1.5 seconds. No folder enumeration on the critical path |
| Rapid navigation for 60 seconds | At least 95% of measured frames meet their deadline on each active surface. Inspect both layers individually in Perfetto |
| Dual display | At 120 Hz a refresh takes 8.33 ms and at 60 Hz it takes 16.67 ms. Use actual display timing, never a fixed game loop |
| Static Home | After settling, no recurring launcher animation or scan work in a 60 second trace. Compare power over three matched 30 minute runs |
| Memory | Repeat 20 browse, launch and return cycles. Check retained windows, bitmap growth and process PSS after settling |
| Recovery | Revoke access, eject a card mid-scan, rotate, close and reopen the lid, kill the process and attach an external screen. Preserve favorites and prevent duplicate dispatch |
| Compatibility | Validate each player with a cold start, existing task, missing file, revoked URI, unsupported display and return Home |

Benchmark a profileable release build on real hardware with fixed brightness, power mode, firmware and temperature range. Separate internal storage from microSD and cold art from warm art. Record p50 and p95, dropped frames, peak memory and failures. Use Macrobenchmark, Perfetto and Android Studio Memory Profiler. Generate a Baseline Profile for startup and navigation once the flows stabilize and compare before and after. [19–20]

## 8. Build order

1. Build an ordinary app with 100 generated tiles. Prove both screens, input ownership, role swapping, disconnect recovery and one-screen fallback on hardware.
2. Add persisted folder access, Room, paging and one real player profile. Prove the launch and return loop offline. Test interrupted scans and removable storage.
3. Add Home registration, a recovery path, app discovery, artwork, favorites and visual themes. Test process recreation before making it the default Home app.
4. Run the benchmark matrix. Optimize the largest measured delay. Add optional network metadata, companion mode or Rust only after their individual tests justify them.

## Research references

1. [AYN Thor specifications](https://www.ayntec.com/products/ayn-thor)
2. [Android connected display guidance](https://developer.android.com/develop/adaptive-apps/guides/support-connected-displays)
3. [Presentation lifecycle](https://developer.android.com/reference/android/app/Presentation)
4. [ActivityManager display checks](https://developer.android.com/reference/android/app/ActivityManager)
5. [ActivityOptions placement](https://developer.android.com/reference/android/app/ActivityOptions)
6. [Android controller input](https://developer.android.com/games/sdk/game-controller/controller-input)
7. [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
8. [DocumentFile overhead and DocumentsContract](https://developer.android.com/reference/androidx/documentfile/provider/DocumentFile)
9. [Paging with a local database](https://developer.android.com/topic/libraries/architecture/paging/v3-network-db)
10. [Android Home role](https://developer.android.com/reference/android/app/role/RoleManager)
11. [Package visibility](https://developer.android.com/guide/topics/manifest/queries-element)
12. [Thor Home routing examples from Mjolnir](https://github.com/blacksheepmvp/mjolnir)
13. [Multi-window lifecycle](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode)
14. [Coil image loaders](https://coil-kt.github.io/coil/image_loaders/)
15. [Compose performance](https://developer.android.com/develop/ui/compose/performance)
16. [Managing persistent work](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/manage-work)
17. [Rust Android targets](https://doc.rust-lang.org/rustc/platform-support/android.html)
18. [Android JNI performance guidance](https://developer.android.com/ndk/guides/jni-tips)
19. [FrameTimingMetric](https://developer.android.com/reference/androidx/benchmark/macro/FrameTimingMetric)
20. [Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview)
