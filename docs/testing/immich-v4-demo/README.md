# Immich v4 test run against demo.immich.app (2026-12-19)

Build tested: commit 67111c3 ("Support Immich v4: cursor search paging, on-this-day memories only"), debug APK.
Server: https://demo.immich.app, version 4.0.0.

## Local build

`./gradlew assembleDebug testDebugUnitTest`: build successful, 37 unit tests passed, 0 failed.

## API requests replayed with curl

| Request | Result |
|---|---|
| `POST /api/search/metadata` timeline, size 1000 | 200, 1000 items, `nextCursor` returned; page 2 with cursor: 200, 1000 items, no overlap |
| Same, `personIds` filter (size 50) | 200, 50 items + cursor; page 2: 30 items, no overlap, no further cursor |
| Same, `city` filter (Amsterdam) | 200, 2 items, single page |
| `POST /api/search/smart` "beach", size 100 | 200, 100 items |
| `GET /api/memories?for=<today>&type=on_this_day` | 200, 0 memories (all demo memories are dated 2026-01-25; that date returns 5) |
| Deprecated `visibility` mixed with `cursor` | 400 "Deprecated field visibility cannot be combined with cursor" (expected) |

## App on the Android TV emulator (API 34)

All 877 HTTP requests the app made returned 200/206; no crashes.

| Screen | Result | Screenshot |
|---|---|---|
| Setup / connect | Connected with an API key | 00-setup.jpg |
| Home | Recent, Albums, People, Places, Videos rows load; no Memories row (no memories today on the demo) | 01–05 |
| Video playback | Plays | 06-video-playing.jpg |
| Album with an empty name | Loads; title reads only "· 2 items" (cosmetic) | 07-album-unnamed.jpg |
| Person "The 11x Developer" | All 80 photos, scrolls to the end | 08, 09 |
| Place "Amsterdam" | 2 items | 10-place-amsterdam.jpg |
| Album "2002'01 - January's Pictures" | All 376 items, scrolls to the end | 11, 12 |
| Timeline | Loads; year scrubber works | 13, 14 |
| Search "beach" | 100 results | 15-search-beach.jpg |

The temporary demo API key used for this run was deleted afterwards.
